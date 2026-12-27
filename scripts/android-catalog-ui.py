#!/usr/bin/env python3
"""Installed catalog stress and live package lifecycle on an owned emulator."""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess

p = argparse.ArgumentParser()
p.add_argument('--serial', required=True)
p.add_argument('--adb-port', required=True)
p.add_argument('--out', type=pathlib.Path, required=True)
p.add_argument('--apk', type=pathlib.Path, required=True)
p.add_argument('--tests', type=pathlib.Path, required=True)
p.add_argument('--case', choices=['large','changes'], required=True)
a = p.parse_args()
def require(value, message):
    if not value:
        raise RuntimeError(message)
require(re.fullmatch(r'emulator-\d+', a.serial), 'Select an owned emulator')
a.out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]
def run(*words, binary=False, timeout=60):
    value = subprocess.check_output(adb + list(words), timeout=timeout)
    return value if binary else value.decode().strip()
def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()
def installed_hash(package):
    installed = run('shell','pm','path',package)
    require(re.fullmatch(r'package:/data/app/[A-Za-z0-9_./=+~\-]+/base.apk',installed), 'Expected one installed APK')
    return hashlib.sha256(run('exec-out','cat',installed.removeprefix('package:'),binary=True)).hexdigest()
def remove(package):
    if run('shell','pm','list','packages',package) == 'package:'+package:
        require('Success' in run('uninstall',package), 'Fixture uninstall failed')
require(run('shell','getprop','ro.kernel.qemu')=='1', 'Target must be an emulator')
for package, apk in [('dev.inkthrum',a.apk),('dev.inkthrum.tests',a.tests)]:
    run('install','--no-incremental','-r',str(apk))
    require(installed_hash(package)==digest(apk), 'Installed APK differs')
record={'completed':False,'case':a.case,'api':run('shell','getprop','ro.build.version.sdk'),
        'fingerprint':run('shell','getprop','ro.build.fingerprint'),'size':run('shell','wm','size'),'density':run('shell','wm','density'),
        'apk_sha256':digest(a.apk),'tests_apk_sha256':digest(a.tests),'apk_bytes':a.apk.stat().st_size,
        'source_base':subprocess.check_output(['git','rev-parse','HEAD']).decode().strip(),
        'source_sha256':{str(f):digest(f) for pattern in ('core/src/*.rs','bridge/src/*.rs','android/src/dev/inkthrum/*.java','android/tests/dev/inkthrum/tests/*.java','android/tests/AndroidManifest.xml','scripts/android-catalog-ui.py','scripts/build-catalog-fixtures.py') for f in pathlib.Path('.').glob(pattern)},
        'source_identity_note':'Checkout source digests recorded at suite start; installed APK digests verify tested binaries, not a source-to-binary derivation proof.',
        'fixtures':{name:digest(pathlib.Path('build/catalog-fixtures')/(name+'.apk')) for name in ('large','change-old','change-new')},
        'checks':[], 'limitations':'API30 phone emulator only. 800 actual installed launchable activity aliases in one isolated fixture package, not 800 separately installed packages. All rows are scrolled onscreen programmatically and checked for visible accessibility nodes and click actions; native swipe and three exact-component drawer launches are also tested. Package lifecycle uses separate signed fixture versions. Captured stale rows call the actual launch handler directly. No TalkBack or real-phone performance claim.'}
require(record['api']=='30' and record['size'].endswith('720x1280') and record['density'].endswith('320'), 'This suite requires the documented API30 phone profile')
expected = {
    'large': {
        'Q01 empty results show useful guidance',
        'Q01 all 800 installed launcher components enter the native drawer',
        'Q01 every one of 800 rows can be brought onscreen with its accessible launch label',
        'Q01 a native drawer swipe scrolls the large installed catalog',
        'Q01 empty search remains usable after large-catalog launches',
        'Q01 drawer recovery retains the complete installed catalog',
        *('Q01 exact search ranks installed entry '+str(n) for n in (0,399,799)),
        *('Q01 selected drawer entry launches exact component '+str(n) for n in (0,399,799)),
    },
    'changes': {
        'Q02 absent app initially has no result',
        'Q02 fixture installs while Home remains open',
        'Q02 package-added callback updates visible search',
        'Q02 disabling app removes its visible result',
        'Q02 disabled stale selection fails gracefully without training',
        'Q02 enabling app restores its result live',
        'Q02 signed replacement installs while Home remains open',
        'Q02 replacement updates the installed label without stale duplicate',
        'Q02 removal succeeds while Home remains open',
        'Q02 package removal clears visible results',
        'Q02 removed stale selection fails gracefully without training',
        'Q02 unrelated app still launches',
    },
}[a.case]
try:
    remove('dev.inkthrum.changefixture')
    if a.case=='large':
        run('install','--no-incremental','-r','build/catalog-fixtures/large.apk')
        require(installed_hash('dev.inkthrum.catalogfixture')==record['fixtures']['large'],'Installed large fixture differs')
    else:
        remove('dev.inkthrum.catalogfixture')
        for name in ('old','new'):
            run('push','build/catalog-fixtures/change-'+name+'.apk','/data/local/tmp/inkthrum-change-'+name+'.apk')
            require(hashlib.sha256(run('exec-out','cat','/data/local/tmp/inkthrum-change-'+name+'.apk',binary=True)).hexdigest()==record['fixtures']['change-'+name],'Pushed fixture differs')
    run('shell','settings','put','system','accelerometer_rotation','0')
    run('shell','settings','put','system','user_rotation','0')
    run('shell','cmd','uimode','night','no')
    run('shell','cmd','package','set-home-activity','dev.inkthrum/.HomeActivity')
    run('shell','pm','clear','dev.inkthrum')
    raw=run('shell','am','instrument','-w','-e','changes',str(a.case=='changes').lower(),'dev.inkthrum.tests/.CatalogTests',timeout=1000)
    (a.out/'instrumentation.txt').write_text(raw)
    match=re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',raw)
    if match:
        record['checks']=json.loads(match[1])
    require('INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw,raw)
    require(len(record['checks'])==12 and all(c.get('passed') is True for c in record['checks']),'Missing or failed checks')
    require({c['case'] for c in record['checks']}==expected,'Wrong suite or missing expected checks')
    record['completed']=True
finally:
    (a.out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps({'completed':record['completed'],'case':a.case,'checks':len(record['checks'])}))
