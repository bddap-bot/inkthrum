#!/usr/bin/env python3
"""Permission denial and external revocation on an owned API30 phone emulator."""
import argparse, hashlib, json, pathlib, re, subprocess
p=argparse.ArgumentParser()
for name in ('serial','adb-port','out','apk','tests'):p.add_argument('--'+name,required=True)
a=p.parse_args();out=pathlib.Path(a.out);out.mkdir(parents=True,exist_ok=True)
def require(value,message):
    if not value:raise RuntimeError(message)
require(re.fullmatch(r'emulator-\d+',a.serial),'Select an owned emulator')
adb=['adb','-P',a.adb_port,'-s',a.serial]
def run(*words,binary=False,timeout=60):
    value=subprocess.check_output(adb+list(words),timeout=timeout)
    return value if binary else value.decode().strip()
def digest(path):return hashlib.sha256(pathlib.Path(path).read_bytes()).hexdigest()
require(run('shell','getprop','ro.kernel.qemu')=='1' and run('shell','getprop','ro.build.version.sdk')=='30','API30 emulator required')
for package,apk in [('dev.inkthrum',a.apk),('dev.inkthrum.tests',a.tests)]:
    run('install','--no-incremental','-r',apk);installed=run('shell','pm','path',package)
    require(re.fullmatch(r'package:/data/app/[A-Za-z0-9_./=+~\-]+/base.apk',installed),'Expected one APK')
    require(hashlib.sha256(run('exec-out','cat',installed.removeprefix('package:'),binary=True)).hexdigest()==digest(apk),'Installed APK differs')
record={'completed':False,'api':'30','fingerprint':run('shell','getprop','ro.build.fingerprint'),'size':run('shell','wm','size'),'density':run('shell','wm','density'),'apk_sha256':digest(a.apk),'tests_apk_sha256':digest(a.tests),
        'source_base':subprocess.check_output(['git','rev-parse','HEAD']).decode().strip(),
        'source_sha256':{str(f):digest(f) for pattern in ('core/src/*.rs','bridge/src/*.rs','android/src/dev/inkthrum/*.java','android/tests/dev/inkthrum/tests/*.java','android/tests/AndroidManifest.xml','scripts/android-permission-ui.py') for f in pathlib.Path('.').glob(pattern)},
        'checks':[],'limitations':'API30 phone emulator only. Native permission denials, shell grants followed by explicit UI provider opt-in, external revocation and fresh-process checks. Microphone is exercised only while denied; no recorder is opened. Each denial/revocation is followed by a real Clock launch. Weather-specific consent and revocation are recorded separately.'}
require(record['size'].endswith('720x1280') and record['density'].endswith('320'),'Documented phone profile required')
presentation={key:run('shell','settings','get','system',key) for key in ('accelerometer_rotation','user_rotation')}
presentation['night']=run('shell','cmd','uimode','night').split()[-1]
require(presentation['night'] in ('yes','no','auto','custom'),'Unknown night mode')
permissions=('RECORD_AUDIO','READ_CONTACTS','READ_CALENDAR','ACCESS_FINE_LOCATION','ACCESS_COARSE_LOCATION')
def suite(revoked=False):
    raw=run('shell','am','instrument','-w','-e','revoked',str(revoked).lower(),'dev.inkthrum.tests/.PermissionTests',timeout=300)
    (out/('revoked.txt' if revoked else 'denied.txt')).write_text(raw)
    match=re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',raw)
    require(match,'Missing permission checks');checks=json.loads(match[1]);record['checks']+=checks
    require('INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw,raw)
    expected={
        'Q05 revoked contacts give guidance and disable contact access','Q05 apps launch after contacts revocation',
        'Q05 revoked calendar gives guidance and hides the event header','Q05 apps launch after calendar revocation',
        'Q05 revoked location gives guidance and disables place learning','Q05 apps launch after location revocation',
        'Q05 revoked microphone gives guidance without opening a recorder','Q05 apps launch after microphone revocation',
    } if revoked else {
        'Q05 microphone denial is clear and opens no recorder','Q05 apps launch after microphone denial',
        'Q05 contacts denial is clear','Q05 apps launch after contacts denial','Q05 calendar denial is clear','Q05 apps launch after calendar denial',
        'Q05 location denial is clear','Q05 apps launch after location denial','Q05 all four permission families can be granted','Q05 optional provider choices are enabled before external revocation',
    }
    require(len(checks)==len(expected) and {c['case'] for c in checks}==expected and all(c.get('passed') is True for c in checks),'Incomplete permission cases')
try:
    run('shell','settings','put','system','accelerometer_rotation','0');run('shell','settings','put','system','user_rotation','0');run('shell','cmd','uimode','night','no')
    run('shell','pm','clear','dev.inkthrum');suite()
    run('shell','am','force-stop','dev.inkthrum')
    for permission in permissions:
        run('shell','pm','revoke','dev.inkthrum','android.permission.'+permission)
    suite(True);record['checks_passed']=True
finally:
    try:
        run('shell','am','force-stop','dev.inkthrum')
        package=run('shell','dumpsys','package','dev.inkthrum')
        for permission in permissions:
            if re.search(re.escape('android.permission.'+permission)+r': granted=true',package):
                run('shell','pm','revoke','dev.inkthrum','android.permission.'+permission)
        package=run('shell','dumpsys','package','dev.inkthrum')
        require(not any(re.search(re.escape('android.permission.'+permission)+r': granted=true',package) for permission in permissions),'Permission cleanup failed')
        for key in ('accelerometer_rotation','user_rotation'):
            if presentation[key]=='null':run('shell','settings','delete','system',key)
            else:run('shell','settings','put','system',key,presentation[key])
        run('shell','cmd','uimode','night',presentation['night'])
        record['cleanup_verified']=True
    finally:
        record['completed']=record.get('checks_passed',False) and record.get('cleanup_verified',False)
        (out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps({'completed':record['completed'],'checks':len(record['checks'])}))
