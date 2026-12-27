#!/usr/bin/env python3
"""Managed-profile behavior on an explicitly selected owned emulator."""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess
import time

p=argparse.ArgumentParser()
p.add_argument('--serial',required=True)
p.add_argument('--adb-port',required=True)
p.add_argument('--out',type=pathlib.Path,required=True)
p.add_argument('--apk',type=pathlib.Path,required=True)
p.add_argument('--tests',type=pathlib.Path,required=True)
p.add_argument('--expected-api', choices=['30', '37'], default='30')
p.add_argument('--profile', choices=['phone', 'tablet'], default='phone')
p.add_argument('--suite',choices=['lifecycle','choices','widgets'],default='lifecycle')
a=p.parse_args()
def require(value,message):
    if not value: raise RuntimeError(message)
require(re.fullmatch(r'emulator-\d+',a.serial),'Select an owned emulator')
a.out.mkdir(parents=True,exist_ok=True)
adb=['adb','-P',a.adb_port,'-s',a.serial]
def run(*words,binary=False,timeout=60):
    value=subprocess.check_output(adb+list(words),timeout=timeout)
    return value if binary else value.decode().strip()
def digest(path):return hashlib.sha256(path.read_bytes()).hexdigest()
def verify(package,apk):
    path=run('shell','pm','path',package)
    require(re.fullmatch(r'package:/data/app/[A-Za-z0-9_./=+~\-]+/base.apk',path),'Expected one APK')
    require(hashlib.sha256(run('exec-out','cat',path.removeprefix('package:'),binary=True)).hexdigest()==digest(apk),'Installed APK differs')
require(run('shell','getprop','ro.kernel.qemu')=='1','Target must be emulator')
require(run('shell','getprop','ro.build.version.sdk')==a.expected_api,'Expected API required')
require(run('shell','wm','size').endswith('720x1280' if a.profile=='phone' else '1440x2560') and run('shell','wm','density').endswith('320' if a.profile=='phone' else '240'),'Expected screen profile required')
record={'suite':a.suite,'completed':False,'api':a.expected_api,'fingerprint':run('shell','getprop','ro.build.fingerprint'),'size':run('shell','wm','size'),'density':run('shell','wm','density'),
        'apk_sha256':digest(a.apk),'tests_apk_sha256':digest(a.tests),'source_base':subprocess.check_output(['git','rev-parse','HEAD']).decode().strip(),
        'source_sha256':{str(f):digest(f) for pattern in ('core/src/*.rs','bridge/src/*.rs','android/src/dev/inkthrum/*.java','android/tests/dev/inkthrum/tests/*.java','android/tests/AndroidManifest.xml','android/tests/res/xml/*.xml','scripts/android-profile-ui.py') for f in pathlib.Path('.').glob(pattern)},
        'checks':[],'limitations':'Recorded emulator profile only. Synthetic managed profile and duplicate fixture app; paused, stopped/locked, restarted and removed with real Android APIs. Stopped/locked means UserManager reports not unlocked, not a credential-entry test. Native icon rendering is compared for profile badging; TalkBack and real enterprise policies remain outside this run.'}
if a.suite=='widgets': record['limitations']='Recorded emulator only. Actual allowed work-profile widget provider, real binding and configuration Activity, exact resumed user and RemoteViews. Binding and picker result are injected to isolate post-picker configuration; standard picker coverage is a separate suite. No enterprise deployment claim.'
if a.suite=='choices': record['limitations']='Recorded emulator profile only. Real isolated managed-profile duplicate, native visible/accessibility labels and exact resumed users. Accessibility-tree checks, not spoken TalkBack output or enterprise-policy coverage.'
profile=None
creation_attempted=False
try:
    require(re.findall(r'UserInfo\{(\d+):',run('shell','pm','list','users'))==['0'],'Start with only the isolated emulator personal user')
    packages=[('dev.inkthrum',a.apk),('dev.inkthrum.tests',a.tests)]
    if a.suite!='widgets': packages.append(('dev.inkthrum.changefixture',pathlib.Path('build/catalog-fixtures/change-new.apk')))
    for package,apk in packages:
        run('install','--no-incremental','-r',str(apk));verify(package,apk)
    if a.suite!='widgets': record['fixture_apk_sha256']=digest(pathlib.Path('build/catalog-fixtures/change-new.apk'))
    if run('shell','pm','list','packages','dev.inkthrum.catalogfixture')=='package:dev.inkthrum.catalogfixture':
        require('Success' in run('uninstall','dev.inkthrum.catalogfixture'),'Large fixture removal failed')
    creation_attempted=True
    created=run('shell','pm','create-user','--profileOf','0','--managed','InkthrumWork')
    match=re.search(r'Success: created user id (\d+)',created);require(match,'Managed profile creation failed')
    profile=int(match[1]);require(profile>0,'Never operate on personal user');record['work_profile_id']=profile
    (a.out/'create-user.txt').write_text(created)
    run('shell','am','start-user','-w',str(profile))
    run('shell','settings','--user',str(profile),'put','secure','user_setup_complete','1')
    if a.suite=='widgets':
        run('shell','cmd','package','install-existing','--user',str(profile),'dev.inkthrum.tests')
        owner=run('shell','dpm','set-profile-owner','--user',str(profile),'dev.inkthrum.tests/.WidgetAdmin')
        (a.out/'profile-owner.txt').write_text(owner);require('Success' in owner,'Profile owner setup failed')
        run('shell','am','start','-W','--user',str(profile),'-n','dev.inkthrum.tests/.WidgetPolicy')
        (a.out/'device-policy.txt').write_text(run('shell','dumpsys','device_policy'))
    else: run('shell','cmd','package','install-existing','--user',str(profile),'dev.inkthrum.changefixture')
    run('shell','settings','put','system','accelerometer_rotation','0');run('shell','settings','put','system','user_rotation','0')
    run('shell','cmd','uimode','night','no');run('shell','cmd','package','set-home-activity','dev.inkthrum/.HomeActivity');run('shell','pm','clear','dev.inkthrum')
    raw=run('shell','am','instrument','-w','-e','profile',str(profile),'dev.inkthrum.tests/.'+{'choices':'ProfileChoiceTests','lifecycle':'ProfileTests','widgets':'ManagedWidgetTests'}[a.suite],timeout=300)
    (a.out/'instrumentation.txt').write_text(raw)
    match=re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',raw)
    if match:record['checks']=json.loads(match[1])
    require('INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw,raw)
    expected={
        'Q03 managed profile starts unlocked and active',
        'Q03 duplicate personal and work apps have distinct accessible labels',
        'Q03 platform badged work icon differs from the same personal app',
        'Q03 work result launches in the managed user',
        'Q03 personal duplicate launches in the personal user',
        'Q03 system accepts pausing the managed profile',
        'Q03 paused work apps disappear live while personal apps remain',
        'Q03 system accepts resuming the managed profile',
        'Q03 resumed work apps return live',
        'Q03 stopped managed profile is locked',
        'Q03 locked profile removes inaccessible work rows live',
        'Q03 unlocked work profile returns live',
        'Q03 isolated work profile removal succeeds',
        'Q03 removed profile disappears live without removing personal duplicate',
    }
    if a.suite=='choices':
        expected={
            'H09 add favorite Clock',
            'H09 add favorite Contacts',
            'Q03 work app menu identifies the chosen profile',
            'Q03 pin dialog identifies its work target',
            'Q03 personal app menu remains distinct',
            'Q03 occupied slot names retain work identity',
            'Q03 duplicate favorites have distinct visible and accessible labels',
            'Q03 work identity remains visible before favorite truncation',
            'Q03 favorite launches exact work user',
            'Q03 favorite launches exact personal user',
            'Q03 favorite slot dialog distinguishes both profile copies',
            'Q03 favorite management list distinguishes both profiles',
            'Q03 favorite management title retains work identity',
            'Q03 replacement choices distinguish both profiles',
            'Q03 replacement saves the selected work identity',
            'Q03 replacement launches the selected work user',
            'Q03 hidden choices distinguish both profiles',
            'Q03 restore changes only the selected profile',
            'Q03 restored choice launches the work user',
            'Q03 unavailable work favorite retains identity without launch action',
            'Q03 resumed favorite restores its work label',
        }
    if a.suite=='widgets':
        expected={
            'H12 allowed work widget is exposed by Android',
            'H12 work widget configuration opens in its provider user',
            'H12 canceled work widget removes pending state and native binding',
            'H12 repeated work configuration retains its provider user',
            'H12 accepted work widget commits the exact host identity',
            'H12 work RemoteViews render in the personal host',
            'H12 work widget removal deletes preference and binding',
        }
    require(len(record['checks'])==len(expected) and {c['case'] for c in record['checks']}==expected and all(c.get('passed') is True for c in record['checks']),'Incomplete profile checks')
    record['checks_passed']=True
finally:
    try:
        if creation_attempted:
            listing=run('shell','pm','list','users')
            owned={int(value) for value in re.findall(r'UserInfo\{(\d+):InkthrumWork:',listing)}
            if profile is not None: owned.add(profile)
            for user in owned:
                require(user>0,'Never remove personal user')
                if str(user) in re.findall(r'UserInfo\{(\d+):',listing):
                    require('Success' in run('shell','pm','remove-user',str(user)),'Profile cleanup failed')
            end=time.monotonic()+15
            while True:
                remaining={int(value) for value in re.findall(r'UserInfo\{(\d+):',run('shell','pm','list','users'))}
                if not remaining.intersection(owned): break
                require(time.monotonic()<end,'Profile cleanup did not complete')
                time.sleep(0.2)
            record['profile_cleanup_verified']=True
    except Exception as error:
        record['completed']=False
        record['cleanup_error']=str(error)
        raise
    finally:
        record['completed']=record.get('checks_passed',False) and record.get('profile_cleanup_verified',False)
        (a.out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps({'completed':record['completed'],'checks':len(record['checks'])}))
