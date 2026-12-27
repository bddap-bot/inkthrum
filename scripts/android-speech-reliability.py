#!/usr/bin/env python3
"""Replay synthetic PCM and test an isolated emulator microphone route."""
import argparse, hashlib, json, os, pathlib, re, subprocess, wave
p=argparse.ArgumentParser()
for name in ('serial','pulse-server','revision'):p.add_argument('--'+name,required=True)
p.add_argument('--adb-port',type=int,required=True)
for name in ('apk','tests','audio','unrelated','out'):p.add_argument('--'+name,type=pathlib.Path,required=True)
p.add_argument('--replay-dir',type=pathlib.Path)
a=p.parse_args();a.out.mkdir(parents=True,exist_ok=True)
assert re.fullmatch(r'emulator-\d+',a.serial)
adb=['adb','-P',str(a.adb_port),'-s',a.serial]
def run(*args):return subprocess.check_output(adb+list(args),timeout=60)
def digest(path):return hashlib.sha256(path.read_bytes()).hexdigest()
def pcm(path):
 with wave.open(str(path)) as f:
  assert (f.getnchannels(),f.getsampwidth(),f.getframerate())==(1,2,16000)
  return f.readframes(f.getnframes())
def push(data):
 subprocess.run(adb+['shell','sh','-c','"cat > /data/user/0/dev.inkthrum/files/probe.pcm; chmod 644 /data/user/0/dev.inkthrum/files/probe.pcm"'],input=data,check=True,timeout=30)
checks=[];completed=False;metadata={}
try:
 assert run('shell','getprop','ro.kernel.qemu').strip()==b'1'
 env=dict(os.environ,PULSE_SERVER=a.pulse_server)
 sources=subprocess.check_output(['pactl','list','short','sources'],env=env).decode()
 assert sources.strip() and all(line.split()[1].endswith('.monitor') for line in sources.splitlines())
 run('root');run('wait-for-device')
 run('install','--no-incremental','-r',str(a.apk));run('install','--no-incremental','-r',str(a.tests))
 run('shell','pm','grant','dev.inkthrum','android.permission.RECORD_AUDIO')
 run('shell','cmd','connectivity','airplane-mode','enable');run('shell','svc','wifi','disable');run('shell','svc','data','disable')
 run('emu','avd','hostmicon')
 metadata={'revision':a.revision,'apk_sha256':digest(a.apk),'apk_bytes':a.apk.stat().st_size,'tests_sha256':digest(a.tests),'harness_sha256':digest(pathlib.Path(__file__)),'audio_sha256':digest(a.audio),'unrelated_sha256':digest(a.unrelated),'api':run('shell','getprop','ro.build.version.sdk').decode().strip(),'fingerprint':run('shell','getprop','ro.build.fingerprint').decode().strip(),'size':run('shell','wm','size').decode().strip(),'density':run('shell','wm','density').decode().strip()}
 installed=run('shell','pm','path','dev.inkthrum').decode().strip().removeprefix('package:')
 assert hashlib.sha256(run('exec-out','cat',installed)).hexdigest()==metadata['apk_sha256']
 cases=[('direct','Settings','',pcm(a.audio)),('silence','none','',b'\0'*96000),('unrelated','none','',pcm(a.unrelated)),('unfamiliar-app','Setings','oov',pcm(a.audio))]
 if a.replay_dir:
  cases += [(f'replay-{f.stem}','Settings','',f.read_bytes()) for f in sorted(a.replay_dir.glob('route-*.pcm'))]
 cases += [(f'live-{i}','Settings','',None) for i in range(10)]
 for name,expected,fixture,data in cases:
  if data is not None:push(data)
  mode='route' if data is None else 'direct'
  proc=subprocess.Popen(['timeout','60']+adb+['shell','am','instrument','-w','-e','mode',mode,'-e','expected',expected,'-e','fixture',fixture or 'normal','dev.inkthrum.tests/.SpeechRouteProbe'],stdout=subprocess.PIPE,text=True)
  lines=[]
  try:
   for line in proc.stdout:
    lines.append(line)
    if 'ready=recording' in line:
     subprocess.run(['paplay',str(a.audio)],env=env,check=True,timeout=10)
   proc.wait(timeout=60)
  finally:
   if proc.poll() is None:proc.kill();proc.wait()
  output=''.join(lines);(a.out/(name+'.txt')).write_text(output)
  if data is None:(a.out/(name+'.pcm')).write_bytes(run('exec-out','cat','/data/user/0/dev.inkthrum/files/captured.pcm'))
  assert 'INSTRUMENTATION_CODE: -1' in output and 'INSTRUMENTATION_RESULT: failure=' not in output,output
  report=json.loads(re.search(r'INSTRUMENTATION_RESULT: report=(.*)',output).group(1));assert report['passed']
  checks.append({'case':name,'passed':True,'report':report,'metrics':re.search(r'INSTRUMENTATION_RESULT: metrics=(.*)',output).group(1)})
  print(name+' passed',flush=True)
 completed=True
finally:
 (a.out/'results.json').write_text(json.dumps({'device':metadata,'completed':completed,'checks':checks},indent=2)+'\n')
print(json.dumps({'completed':completed,'passed':len(checks)}))
