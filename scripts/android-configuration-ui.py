#!/usr/bin/env python3
"""Configuration restoration on an explicitly selected disposable emulator."""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess

p=argparse.ArgumentParser()
for name in ('serial','adb-port','apk','tests','out'):p.add_argument('--'+name,required=True)
p.add_argument('--phase',choices=['ink','speech','all'],default='all')
p.add_argument('--synthetic-audio',action='store_true',help='Confirm emulator input is a synthetic or silent monitor source, required for the recording case')
a=p.parse_args()
def require(value,message):
    if not value:raise RuntimeError(message)
require(re.fullmatch(r'emulator-\d+',a.serial),'Select an owned emulator')
require(a.phase!='all' or a.synthetic_audio,'Configure synthetic emulator audio before the recording case')
out=pathlib.Path(a.out);out.mkdir(parents=True,exist_ok=True)
adb=['adb','-P',a.adb_port,'-s',a.serial]
def run(*words,binary=False,timeout=60):
    value=subprocess.check_output(adb+list(words),timeout=timeout)
    return value if binary else value.decode().strip()
def sha(path):return hashlib.sha256(pathlib.Path(path).read_bytes()).hexdigest()
def verify(package,apk):
    path=run('shell','pm','path',package)
    require(re.fullmatch(r'package:/data/app/[A-Za-z0-9_./=+~\-]+/base.apk',path),'Expected one APK')
    require(hashlib.sha256(run('exec-out','cat',path.removeprefix('package:'),binary=True)).hexdigest()==sha(apk),'Installed APK differs')
require(run('shell','getprop','ro.kernel.qemu')=='1','Target must be emulator')
require(run('shell','getprop','ro.build.version.sdk')=='30','API30 required')
require(run('shell','wm','size').endswith('720x1280') and run('shell','wm','density').endswith('320'),'Phone profile required')
original={key:run('shell','settings','get','system',key) for key in ('accelerometer_rotation','user_rotation')}
night=run('shell','settings','get','secure','ui_night_mode')
require(night in ('0','1','2'),'Known original night mode required')
record={'completed':False,'phase':a.phase,'api':'30','fingerprint':run('shell','getprop','ro.build.fingerprint'),
    'size':run('shell','wm','size'),'density':run('shell','wm','density'),'apk_sha256':sha(a.apk),'tests_apk_sha256':sha(a.tests),
    'source_base':subprocess.check_output(['git','rev-parse','HEAD']).decode().strip(),
    'source_sha256':{str(f):sha(f) for pattern in ('core/src/*.rs','bridge/src/*.rs','android/src/dev/inkthrum/*.java','android/tests/dev/inkthrum/tests/*.java','android/AndroidManifest.xml','android/tests/AndroidManifest.xml','scripts/android-configuration-ui.py') for f in pathlib.Path('.').glob(pattern)},
    'checks':[],'pids':{},'limitations':'API30 phone only. Actual Activity recreation, physical ink gesture and injected decoder-boundary hypotheses; no audio recognition claim. Cold process is force-stopped and restarted, not an operating-system memory-pressure simulation.'}
expected={
    'ink':[
        'Q02 ink control has a letter and correction choices',
        'Q02 ink rotation actually recreates the Activity',
        'Q02 rotation preserves ink alternatives and ordered results',
        'Q02 ink night mode actually recreates the Activity',
        'Q02 night mode preserves ink alternatives and ordered results',
        'Q02 retained ink correction remains selectable',
    ],
    'speech':[
        'Q02 accepted speech control has Settings first',
        'Q02 speech rotation actually recreates the Activity',
        'Q02 rotation preserves accepted speech results',
        'Q02 speech night mode actually recreates the Activity',
        'Q02 night mode preserves accepted speech results',
        'Q02 speech hypotheses are absent from saved state',
        'Q02 retained speech launches the exact selected component',
    ],
    'cold':[
        'Q02 cold process starts without accepted speech or ink',
        'Q02 cold process retains confirmed preferences',
    ],
    'cancel':[
        'Q02 recording control opens the emulator AudioRecord',
        'Q02 cancel rotation actually recreates the Activity',
        'Q02 rotation closes recording without retaining the adapter',
        'Q02 rotation rejects the canceled recording callback',
        'Q02 another recording can start after rotation',
    ],
}
def suite(phase):
    raw=run('shell','am','instrument','-w','-e','phase',phase,'dev.inkthrum.tests/.ConfigurationTests',timeout=180)
    (out/(phase+'.txt')).write_text(raw)
    match=re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',raw)
    checks=json.loads(match[1]) if match else []
    record['checks']+=checks
    require('INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw,raw)
    require(checks==[{'case':name,'passed':True} for name in expected[phase]],'Incomplete phase')
    record['pids'][phase]=int(re.search(r'INSTRUMENTATION_RESULT: pid=(\d+)',raw)[1])
try:
    for package,apk in [('dev.inkthrum',a.apk),('dev.inkthrum.tests',a.tests)]:
        run('install','--no-incremental','-r',apk);verify(package,apk)
    run('shell','cmd','package','set-home-activity','dev.inkthrum/.HomeActivity')
    for phase in (['ink','speech'] if a.phase=='all' else [a.phase]):
        run('shell','pm','clear','dev.inkthrum')
        run('shell','settings','put','system','accelerometer_rotation','0');run('shell','settings','put','system','user_rotation','0')
        run('shell','cmd','uimode','night','no')
        suite(phase)
    if a.phase=='all':
        before=run('exec-out','cat','/data/user/0/dev.inkthrum/files/state.json',binary=True)
        record['preferences_before_restart_sha256']=hashlib.sha256(before).hexdigest()
        run('shell','am','force-stop','dev.inkthrum')
        suite('cold')
        after=run('exec-out','cat','/data/user/0/dev.inkthrum/files/state.json',binary=True)
        require(before==after and record['pids']['cold']!=record['pids']['speech'],'Cold process or preference preservation failed')
        record['preferences_after_restart_sha256']=hashlib.sha256(after).hexdigest()
        run('shell','pm','clear','dev.inkthrum')
        run('shell','cmd','uimode','night','no')
        run('shell','pm','grant','dev.inkthrum','android.permission.RECORD_AUDIO')
        suite('cancel')
        record['limitations']+=' The recording lifecycle case uses a caller-confirmed synthetic/silent emulator input source.'
    record['checks_passed']=True
finally:
    try:
        for key,value in original.items():
            run('shell','settings','delete','system',key) if value=='null' else run('shell','settings','put','system',key,value)
        run('shell','cmd','uimode','night',{'0':'auto','1':'no','2':'yes'}[night])
        require(all(run('shell','settings','get','system',key)==value for key,value in original.items()),'Rotation settings restoration failed')
        require(run('shell','settings','get','secure','ui_night_mode')==night,'Night mode restoration failed')
        record['settings_restored']=True
    finally:
        record['completed']=record.get('checks_passed',False) and record.get('settings_restored',False)
        (out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps({'completed':record['completed'],'checks':len(record['checks'])}))
