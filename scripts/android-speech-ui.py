#!/usr/bin/env python3
"""Exercise real synthesized speech through an isolated emulator microphone."""
import argparse, hashlib, json, os, pathlib, re, subprocess, time, xml.etree.ElementTree as ET
p=argparse.ArgumentParser()
p.add_argument('--serial',required=True);p.add_argument('--adb-port',type=int,required=True)
p.add_argument('--apk',type=pathlib.Path,required=True);p.add_argument('--tests',type=pathlib.Path,required=True)
p.add_argument('--audio',type=pathlib.Path,required=True);p.add_argument('--pulse-server',required=True)
p.add_argument('--out',type=pathlib.Path,required=True);p.add_argument('--revision',required=True)
a=p.parse_args();a.out.mkdir(parents=True,exist_ok=True)
assert re.fullmatch(r'emulator-\d+',a.serial)
adb=['adb','-P',str(a.adb_port),'-s',a.serial]
def run(*args,binary=False,timeout=60):
 r=subprocess.run(adb+list(args),check=True,capture_output=True,timeout=timeout).stdout
 return r if binary else r.decode()
def ui():
 for attempt in range(3):
  run('shell','rm','-f','/sdcard/speech-ui.xml')
  run('shell','uiautomator','dump','/sdcard/speech-ui.xml')
  s=run('exec-out','cat','/sdcard/speech-ui.xml');(a.out/'last-ui.xml').write_text(s)
  try: return ET.fromstring(s)
  except ET.ParseError:
   if attempt==2: raise
   time.sleep(.5)
def node(text,tree=None):
 nodes=list((tree if tree is not None else ui()).iter('node'))
 return next(n for key in ('content-desc','text','resource-id') for n in nodes if text.casefold()==(n.get(key) or '').casefold())
def center(n):
 x,y,x2,y2=map(int,re.findall(r'\d+',n.get('bounds')));return str((x+x2)//2),str((y+y2)//2)
def tap(text):run('shell','input','tap',*center(node(text)))
def home():run('shell','input','keyevent','HOME')
def hold():
 xy=center(node('Hold to talk'));run('shell','input','motionevent','DOWN',*xy);return xy
def release(xy):run('shell','input','motionevent','UP',*xy)
checks=[]
def check(name,passed=True):
 assert passed,name
 checks.append({'case':name,'passed':True})
completed=False;metadata={}
try:
 assert run('shell','getprop','ro.kernel.qemu').strip()=='1'
 env=dict(os.environ,PULSE_SERVER=a.pulse_server)
 sources=subprocess.check_output(['pactl','list','short','sources'],env=env).decode()
 assert all(line.split()[1].endswith('.monitor') for line in sources.splitlines()) and sources.strip(), 'Only isolated monitor sources are permitted'
 metadata={'api':run('shell','getprop','ro.build.version.sdk').strip(),'fingerprint':run('shell','getprop','ro.build.fingerprint').strip(),'size':run('shell','wm','size').strip(),'density':run('shell','wm','density').strip(),'source_revision':a.revision,'apk_sha256':hashlib.sha256(a.apk.read_bytes()).hexdigest(),'apk_bytes':a.apk.stat().st_size,'audio_sha256':hashlib.sha256(a.audio.read_bytes()).hexdigest(),'audio':'eSpeak NG English: open settings; 16 kHz mono PCM with leading/trailing silence','harness_sha256':hashlib.sha256(pathlib.Path(__file__).read_bytes()).hexdigest()}
 run('install','--no-incremental','-r',str(a.apk));run('install','--no-incremental','-r',str(a.tests))
 path=run('shell','pm','path','dev.inkthrum').strip().removeprefix('package:')
 metadata['installed_apk_sha256']=hashlib.sha256(run('exec-out','cat',path,binary=True)).hexdigest()
 assert metadata['installed_apk_sha256']==metadata['apk_sha256']
 run('shell','pm','clear','dev.inkthrum');run('shell','cmd','package','set-home-activity','dev.inkthrum/.HomeActivity')
 run('shell','cmd','connectivity','airplane-mode','enable');run('shell','svc','wifi','disable');run('shell','svc','data','disable')
 run('shell','pm','grant','dev.inkthrum','android.permission.RECORD_AUDIO')
 run('emu','avd','hostmicon');home();time.sleep(2)
 if any(n.get('text','').casefold()=='skip' for n in ui().iter('node')):tap('Skip')
 xy=hold();time.sleep(.4)
 active=run('shell','dumpsys','audio');(a.out/'recording-active.txt').write_text(active)
 assert 'active? true' in active and 'silenced:false' in active
 deadline=time.monotonic()+3
 while True:
  outputs=subprocess.check_output(['pactl','list','source-outputs'],env=env).decode()
  if 'Corked: no' in outputs: break
  if time.monotonic()>deadline: raise AssertionError('Virtual microphone did not become ready')
  time.sleep(.1)
 (a.out/'virtual-input-ready.txt').write_text('Virtual monitor input uncorked before playback.\n')
 subprocess.run(['paplay',str(a.audio)],env=env,check=True,timeout=10)
 time.sleep(.4);release(xy);time.sleep(7)
 tree=ui();node('Closest app names · tap to open',tree);node('Open Settings',tree)
 check('P01 real synthesized microphone audio produces selectable installed Settings')
 check('P02 recognition with airplane mode and Wi-Fi/data disabled',run('shell','settings','get','global','airplane_mode_on').strip()=='1')
 activity=run('shell','dumpsys','activity','activities');(a.out/'before-selection.txt').write_text(activity)
 check('P01 speech does not automatically launch',bool(re.search(r'(?:mResumedActivity:|topResumedActivity=)[^\n]*u0 dev\.inkthrum/\.HomeActivity',activity)))
 tap('Open Settings');deadline=time.monotonic()+10
 while True:
  activity=run('shell','dumpsys','activity','activities')
  selected=bool(re.search(r'(?:mResumedActivity:|topResumedActivity=)[^\n]*u0 com\.android\.settings/',activity))
  if selected or time.monotonic()>=deadline:break
  time.sleep(.1)
 (a.out/'selected-activity.txt').write_text(activity)
 check('P01 selecting the speech result launches Settings',selected)
 home()
 output=run('shell','am','instrument','-w','dev.inkthrum.tests/.FeatureTests',timeout=90)
 (a.out/'instrumentation.txt').write_text(output)
 assert 'INSTRUMENTATION_CODE: -1' in output and 'INSTRUMENTATION_RESULT: failure=' not in output,output
 checks.extend(json.loads(re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',output).group(1)))
 run('shell','pm','revoke','dev.inkthrum','android.permission.RECORD_AUDIO')
 run('shell','pm','clear','dev.inkthrum');run('shell','am','start','-W','-n','dev.inkthrum/.HomeActivity');time.sleep(1)
 if any(n.get('text','').casefold()=='skip' for n in ui().iter('node')):tap('Skip')
 for label in ['denial','permanent denial']:
  xy=hold();release(xy)
  tree=ui()
  deny=next(n for n in tree.iter('node') if n.get('resource-id') in tuple(package+':id/'+button for package in ('com.android.permissioncontroller','com.google.android.permissioncontroller') for button in ('permission_deny_button','permission_deny_and_dont_ask_again_button')))
  run('shell','input','tap',*center(deny))
  tree=ui()
  check('P04 '+label+' leaves clear fallback',any('Microphone denied' in n.get('text','') for n in tree.iter('node')))
 xy=hold();release(xy)
 tree=ui()
 check('P04 permanent denial does not strand recording',any('Microphone denied' in n.get('text','') for n in tree.iter('node')))
 tap('Type an app name');run('shell','input','text','Clock');run('shell','input','keyevent','BACK')
 node('Open Clock');check('P04 typing remains useful after permanent denial')
 completed=True
finally:
 (a.out/'results.json').write_text(json.dumps({'device':metadata,'completed':completed,'checks':checks},indent=2)+'\n')
print(json.dumps({'completed':completed,'passed':len(checks)}))
