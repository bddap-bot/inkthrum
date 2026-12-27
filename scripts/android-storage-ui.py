#!/usr/bin/env python3
"""Durable-state fault injection on an explicitly selected owned API30 emulator."""
import argparse, base64, hashlib, json, pathlib, re, subprocess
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
        'source_sha256':{str(f):digest(f) for pattern in ('core/src/*.rs','core/tests/*.rs','bridge/src/*.rs','android/src/dev/inkthrum/*.java','android/tests/dev/inkthrum/tests/*.java','android/tests/AndroidManifest.xml','scripts/android-storage-ui.py') for f in pathlib.Path('.').glob(pattern)},
        'checks':[],'limitations':'API30 phone emulator only. Interrupted-write recovery is represented by a partial temporary file beside the committed snapshot; a temporary-path directory forces a real failed replacement. Corrupt and future state bytes are preserved. Legacy version-one field shape is upgraded through serde defaults and a real preference save. No power-loss, disk-hardware or real-phone claim.'}
require(record['size'].endswith('720x1280') and record['density'].endswith('320'),'Documented phone profile required')
original_home=run('shell','cmd','package','resolve-activity','--brief','-a','android.intent.action.MAIN','-c','android.intent.category.HOME').splitlines()[-1]
require(re.fullmatch(r'[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+',original_home),'Cannot identify original default home')
def files(operation, name='state.json', body=b''):
    raw=run('shell','am','instrument','-w','-e','operation',operation,'-e','name',name,'-e','body',base64.b64encode(body).decode() or '-', 'dev.inkthrum.tests/.StorageFiles',timeout=60)
    require('INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw,raw)
    match=re.search(r'INSTRUMENTATION_RESULT: value=(.*)',raw);require(match,'Missing file-operation result')
    stop()
    return match[1]
def read():return base64.b64decode(files('read'))
def write(name,body):files('write',name,body)
def stop():
    run('shell','input','keyevent','HOME');run('shell','am','force-stop','dev.inkthrum')
    status=subprocess.run(adb+['shell','pidof','dev.inkthrum'],capture_output=True,timeout=30)
    require(status.returncode==1 and not status.stdout.strip(),'Launcher must be stopped before state injection')
def check(case,value):
    require(value,case);record['checks'].append({'case':case,'passed':True})
def suite(phase):
    raw=run('shell','am','instrument','-w','-e','phase',phase,'dev.inkthrum.tests/.StorageTests',timeout=180)
    (out/(phase+'.txt')).write_text(raw)
    match=re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',raw);require(match,'Missing storage checks')
    checks=json.loads(match[1]);record['checks']+=checks
    require('INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw,raw)
    restored={'Q06 '+phase+' restores favorite and confirmed learning','Q06 '+phase+' keeps app search usable'}
    expected={
        'seed':{'Q06 favorite is set through native UI','Q06 a confirmed launch is learned','Q06 preferences persist before interruption'},
        'restore':restored,'upgrade_restart':restored,
        'write_failure':restored|{'Q06 failed replacement reports unchanged choices'},
        'corrupt':{'Q06 corrupt state gives a visible preservation notice','Q06 corrupt state still permits a real app launch'},
        'future':{'Q06 future state gives a visible preservation notice','Q06 future state still permits a real app launch'},
        'legacy':restored|{'Q06 missing newer fields load with safe defaults','Q06 migrated state accepts a new confirmed preference'},
    }[phase]
    require(len(checks)==len(expected) and {c['case'] for c in checks}==expected and all(c.get('passed') is True for c in checks),'Incomplete storage cases')
original_settings={key:run('shell','settings','get','system',key) for key in ('accelerometer_rotation','user_rotation')}
original_night=run('shell','cmd','uimode','night').split()[-1]
seed=None
try:
    run('shell','settings','put','system','accelerometer_rotation','0');run('shell','settings','put','system','user_rotation','0');run('shell','cmd','uimode','night','no')
    run('shell','cmd','package','set-home-activity','com.android.launcher3/.Launcher')
    run('shell','pm','clear','dev.inkthrum');suite('seed');stop();seed=read();(out/'seed-state.json').write_bytes(seed)
    write('state.json.tmp',b'{partial');suite('restore');stop();check('Q06 interrupted temporary file leaves committed state byte-identical',read()==seed)
    files('clear_temp');files('block_temp')
    suite('write_failure');stop();check('Q06 failed replacement preserves the committed bytes',read()==seed);files('clear_temp')
    corrupt=b'{partial';write('state.json',corrupt);suite('corrupt');stop();check('Q06 corrupt original bytes are never overwritten',read()==corrupt)
    future=json.loads(seed);future['version']=2;future=json.dumps(future).encode();write('state.json',future);suite('future');stop();check('Q06 future-schema original bytes are never overwritten',read()==future)
    original=json.loads(seed)['preferences'];legacy={key:original[key] for key in ('usage','hidden','favorites','provider','web_enabled','tutorial_seen')}
    legacy=json.loads(json.dumps(legacy))
    for usage in legacy['usage'].values():usage.pop('areas',None)
    write('state.json',json.dumps({'version':1,'preferences':legacy}).encode());suite('legacy');stop();migrated=json.loads(read())
    check('Q06 upgraded snapshot retains favorites and learning with new defaults',migrated['version']==1 and migrated['preferences']['favorites']==original['favorites'] and migrated['preferences']['usage']==original['usage'] and migrated['preferences']['provider']=='google' and migrated['preferences']['web_enabled']==original['web_enabled'] and migrated['preferences']['weather_enabled'] is False and migrated['preferences']['widgets']==[])
    check('Q06 committed preference file remains private mode 600',files('mode')=='600')
    suite('upgrade_restart');require(len(record['checks'])==24 and len({c['case'] for c in record['checks']})==24,'Missing or duplicate storage cases');record['checks_passed']=True
finally:
    try:
        failures=[]
        def cleanup(action):
            try:action()
            except Exception as error:failures.append(str(error))
        cleanup(stop)
        cleanup(lambda:files('clear_temp'))
        if seed is not None:cleanup(lambda:write('state.json',seed))
        cleanup(lambda:run('shell','cmd','package','set-home-activity',original_home))
        for key,value in original_settings.items():cleanup(lambda key=key,value=value:run('shell','settings','delete','system',key) if value=='null' else run('shell','settings','put','system',key,value))
        cleanup(lambda:run('shell','cmd','uimode','night',original_night))
        def verify_cleanup():
            require(run('shell','cmd','package','resolve-activity','--brief','-a','android.intent.action.MAIN','-c','android.intent.category.HOME').splitlines()[-1]==original_home,'HOME restoration failed')
            require(all(run('shell','settings','get','system',key)==value for key,value in original_settings.items()),'Rotation restoration failed')
            require(run('shell','cmd','uimode','night').split()[-1]==original_night,'Night mode restoration failed')
            # File instrumentation must run while the launcher is not the default HOME.
            run('shell','cmd','package','set-home-activity','com.android.launcher3/.Launcher')
            try:
                if seed is not None:require(read()==seed,'Seed state restoration failed')
                require(files('temp_exists')=='false','Temporary fault path remains')
            finally:run('shell','cmd','package','set-home-activity',original_home)
        cleanup(verify_cleanup)
        record['cleanup_errors']=failures
        record['cleanup_verified']=not failures
        require(not failures,'Storage cleanup failed: '+str(failures))
    finally:
        record['completed']=record.get('checks_passed',False) and record.get('cleanup_verified',False)
        (out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps({'completed':record['completed'],'checks':len(record['checks'])}))
