#!/usr/bin/env python3
"""Verify native time/date formatting on a disposable emulator, restoring settings."""
import argparse,hashlib,re,subprocess,pathlib,time,json,xml.etree.ElementTree as ET
parser=argparse.ArgumentParser()
parser.add_argument('--serial',required=True);parser.add_argument('--adb-port',type=int,required=True);parser.add_argument('--out',type=pathlib.Path,required=True);parser.add_argument('--apk',type=pathlib.Path,required=True)
a=parser.parse_args();assert re.fullmatch(r'emulator-\d+',a.serial)
out=a.out;out.mkdir(parents=True,exist_ok=True)
adb=['adb','-P',str(a.adb_port),'-s',a.serial]
def run(*args):return subprocess.check_output(adb+list(args),timeout=30).decode().strip()
def view(name):
 run('shell','uiautomator','dump','/sdcard/clock.xml');raw=run('exec-out','cat','/sdcard/clock.xml');(out/(name+'.xml')).write_text(raw)
 root=ET.fromstring(raw);assert next(root.iter("node")).get("package")=="dev.inkthrum", "Clock test requires Inkthrum in front";header=[n.get('text') for n in root.iter('node') if n.get('class')=='android.widget.TextView' and n.get('text')][:2];return dict(zip(('Open clock','Open calendar'),header))
def await_view(name, predicate):
 deadline=time.monotonic()+15;attempt=0
 while True:
  shown=view(name+'-'+str(attempt))
  if predicate(shown):return shown
  assert time.monotonic()<deadline,shown
  attempt+=1;time.sleep(.2)
assert run('shell','getprop','ro.kernel.qemu')=='1'
installed=run('shell','pm','path','dev.inkthrum').removeprefix('package:')
assert hashlib.sha256(subprocess.check_output(adb+['exec-out','cat',installed],timeout=30)).hexdigest()==hashlib.sha256(a.apk.read_bytes()).hexdigest()
original={'auto':run('shell','settings','get','global','auto_time'),'format':run('shell','settings','get','system','time_12_24'),'zone':run('shell','getprop','persist.sys.timezone')};checks=[];started=time.monotonic();original_time=int(run('shell','date','+%s'));completed=False
try:
 run('shell','settings','put','global','auto_time','0');run('shell','cmd','alarm','set-timezone','UTC')
 run('shell','am','start','-W','-n','dev.inkthrum/.HomeActivity');run('shell','input','keyevent','HOME')
 run('shell','settings','put','system','time_12_24','24');assert run('shell','settings','get','system','time_12_24')=='24';run('shell','cmd','alarm','set-time','1798329480000')
 before=await_view('before-midnight',lambda value:value.get('Open clock')=='23:58');checks.append({'case':'H13 system 24-hour format','shown':before,'passed':True})
 run('shell','settings','put','system','time_12_24','12');assert run('shell','settings','get','system','time_12_24')=='12';b=await_view('12-hour',lambda value:'11:58' in value.get('Open clock',''));checks.append({'case':'H13 live 12-hour setting update','shown':b,'passed':True})
 run('shell','cmd','alarm','set-time','1798329660000');c=await_view('after-midnight',lambda value:'12:01' in value.get('Open clock','') and value.get('Open calendar')!=before['Open calendar']);checks.append({'case':'H13 time and date update across midnight','shown':c,'passed':True});completed=True
finally:
 run('shell','cmd','alarm','set-time',str(int((original_time+time.monotonic()-started)*1000)));run('shell','cmd','alarm','set-timezone',original['zone']);run('shell','settings','put','global','auto_time',original['auto'])
 if original['format']=='null':run('shell','settings','delete','system','time_12_24')
 else:run('shell','settings','put','system','time_12_24',original['format'])
 (out/'results.json').write_text(json.dumps({'completed':completed,'apk_sha256':hashlib.sha256(a.apk.read_bytes()).hexdigest(),'api':run('shell','getprop','ro.build.version.sdk'),'checks':checks},indent=2))
print(json.dumps(checks))
