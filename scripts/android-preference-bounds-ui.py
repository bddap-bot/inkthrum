#!/usr/bin/env python3
"""Cold recovery from semantically invalid preferences on an owned emulator."""
import argparse,base64,hashlib,json,pathlib,re,subprocess
p=argparse.ArgumentParser()
for name in ('serial','adb-port','apk','tests','out'):p.add_argument('--'+name,required=True)
a=p.parse_args();out=pathlib.Path(a.out);out.mkdir(parents=True,exist_ok=True)
assert re.fullmatch(r'emulator-\d+',a.serial)
adb=['adb','-P',a.adb_port,'-s',a.serial]
def run(*args,binary=False,timeout=60):
 value=subprocess.check_output(adb+list(args),timeout=timeout)
 return value if binary else value.decode().strip()
def digest(path):return hashlib.sha256(pathlib.Path(path).read_bytes()).hexdigest()
assert run('shell','getprop','ro.kernel.qemu')=='1'
record={'completed':False,'api':run('shell','getprop','ro.build.version.sdk'),'fingerprint':run('shell','getprop','ro.build.fingerprint'),'size':run('shell','wm','size'),'density':run('shell','wm','density'),'apk_sha256':digest(a.apk),'tests_apk_sha256':digest(a.tests),'checks':[],
 'source_base':subprocess.check_output(['git','rev-parse','HEAD'],text=True).strip(),
 'source_sha256':{str(f):digest(f) for pattern in ('core/src/*.rs','core/tests/*.rs','bridge/src/*.rs','android/src/dev/inkthrum/*.java','android/tests/dev/inkthrum/tests/*.java','android/tests/AndroidManifest.xml') for f in pathlib.Path('.').glob(pattern)},
 'limitations':'API30 phone, actual five-favorite saved state and configured native widget; other malformed identity and area cases are native unit tests. No real phone or power-loss claim.'}
assert record['api']=='30' and record['size'].endswith('720x1280') and record['density'].endswith('320')
original_home=run('shell','cmd','package','resolve-activity','--brief','-a','android.intent.action.MAIN','-c','android.intent.category.HOME').splitlines()[-1]
assert re.fullmatch(r'[\w.]+/[\w.$]+',original_home)
def stop():
 run('shell','am','force-stop','dev.inkthrum')
 r=subprocess.run(adb+['shell','pidof','dev.inkthrum'],capture_output=True,timeout=30)
 assert r.returncode==1 and not r.stdout.strip(),'App must be stopped before state injection'
def write(body):
 raw=run('shell','am','instrument','-w','-e','name','state.json','-e','operation','write','-e','body',base64.b64encode(body).decode(),'dev.inkthrum.tests/.StorageFiles')
 assert 'INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw,raw
 stop()
def read():
 raw=run('shell','am','instrument','-w','-e','name','state.json','-e','operation','read','dev.inkthrum.tests/.StorageFiles')
 assert 'INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw,raw
 match=re.search(r'INSTRUMENTATION_RESULT: value=(.*)',raw);assert match
 stop();return base64.b64decode(match[1])
def suite(target,name,*args):
 raw=run('shell','am','instrument','-w',*args,'dev.inkthrum.tests/.'+target,timeout=180)
 (out/(name+'.txt')).write_text(raw)
 match=re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',raw)
 if match:record['checks']+=json.loads(match[1])
 assert 'INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw,raw
 return raw
original=None
try:
 for package,apk in [('dev.inkthrum',a.apk),('dev.inkthrum.tests',a.tests)]:
  run('install','--no-incremental','-r',apk,timeout=180)
  installed=run('shell','pm','path',package).removeprefix('package:')
  assert hashlib.sha256(run('exec-out','cat',installed,binary=True)).hexdigest()==digest(apk)
 run('shell','cmd','package','set-home-activity','dev.inkthrum/.HomeActivity')
 run('shell','pm','clear','dev.inkthrum')
 prepared=suite('WidgetInitTests','prepare','-e','phase','prepare');widget_id=re.search(r'widget_id=(\d+)',prepared)[1]
 record['widget_id']=int(widget_id)
 run('shell','cmd','package','set-home-activity','com.android.launcher3/.Launcher');stop()
 original=read();(out/'original-state.json').write_bytes(original)
 invalid=json.loads(original);invalid['preferences']['favorites']=['0:test/'+name for name in ('A','B','C','D','E')]
 invalid=json.dumps(invalid).encode();(out/'invalid-state.json').write_bytes(invalid);write(invalid)
 assert read()==invalid
 suite('PreferenceBoundsTests','verify','-e','widget_id',widget_id)
 stop();assert read()==invalid
 record['checks'].append({'case':'Q06 external readback preserves the invalid saved bytes','passed':True})
 assert len(record['checks'])==11 and all(c['passed'] for c in record['checks'])
 record['checks_passed']=True
finally:
 errors=[]
 def cleanup(action):
  try:action()
  except Exception as error:errors.append(str(error))
 cleanup(lambda:run('shell','cmd','package','set-home-activity','com.android.launcher3/.Launcher'))
 cleanup(stop)
 def restore_state():
  if original is not None:
   write(original)
   if read()!=original:raise AssertionError('Original state restoration failed')
 cleanup(restore_state)
 cleanup(lambda:run('shell','cmd','package','set-home-activity',original_home))
 def verify_home():
  if run('shell','cmd','package','resolve-activity','--brief','-a','android.intent.action.MAIN','-c','android.intent.category.HOME').splitlines()[-1]!=original_home:
   raise AssertionError('Original Home restoration failed')
 cleanup(verify_home)
 record['cleanup_errors']=errors;record['cleanup_verified']=not errors
 record['completed']=record.get('checks_passed',False) and not errors
 (out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
 assert not errors,errors
print(json.dumps({'completed':record['completed'],'checks':len(record['checks'])}))
