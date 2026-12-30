#!/usr/bin/env python3
"""Replay a fixed held-out subset through Android touch dispatch and native Views."""
import argparse,hashlib,importlib.util,json,pathlib,re,subprocess
p=argparse.ArgumentParser();p.add_argument('--adb-port',required=True);p.add_argument('--serial',required=True);p.add_argument('--samples',type=pathlib.Path,required=True);p.add_argument('--apk',type=pathlib.Path,required=True);p.add_argument('--out',type=pathlib.Path,required=True);p.add_argument('--archive',type=pathlib.Path,required=True);p.add_argument('--tests',type=pathlib.Path,default=pathlib.Path('build/tests.apk'));a=p.parse_args()
def require(condition,message):
 if not condition:raise ValueError(message)
require(re.fullmatch(r'emulator-\d+',a.serial),'Select an emulator serial')
spec=importlib.util.spec_from_file_location('data',pathlib.Path(__file__).with_name('handwriting-data.py'));data=importlib.util.module_from_spec(spec);spec.loader.exec_module(data)
split=json.loads(pathlib.Path('docs/handwriting-split.json').read_text())
expected=data.ui_samples(a.archive,split['test'])
require(json.loads(a.samples.read_text())==expected, 'Replay must exactly match the fixed official held-out samples and strokes')
a.out.mkdir(parents=True,exist_ok=True);adb=['adb','-P',a.adb_port,'-s',a.serial]
def run(*args,binary=False,timeout=45):
 result=subprocess.check_output(adb+list(args),timeout=timeout)
 return result if binary else result.decode().strip()
require(run('shell','getprop','ro.kernel.qemu')=='1','Target must be an emulator')
installed=run('shell','pm','path','dev.inkthrum').removeprefix('package:')
require(hashlib.sha256(run('exec-out','cat',installed,binary=True)).hexdigest()==hashlib.sha256(a.apk.read_bytes()).hexdigest(),'Installed application APK differs')
installed_tests=run('shell','pm','path','dev.inkthrum.tests').removeprefix('package:')
test_hash=hashlib.sha256(a.tests.read_bytes()).hexdigest()
require(hashlib.sha256(run('exec-out','cat',installed_tests,binary=True)).hexdigest()==test_hash,'Installed instrumentation APK differs')
record=dict(instrumentation_apk_sha256=test_hash,archive_sha256=data.ARCHIVE_SHA256,harness_sha256=hashlib.sha256(pathlib.Path(__file__).read_bytes()).hexdigest(),completed=False,api=run('shell','getprop','ro.build.version.sdk'),fingerprint=run('shell','getprop','ro.build.fingerprint'),size=run('shell','wm','size'),density=run('shell','wm','density'),apk_sha256=hashlib.sha256(a.apk.read_bytes()).hexdigest(),apk_bytes=a.apk.stat().st_size,samples_sha256=hashlib.sha256(a.samples.read_bytes()).hexdigest(),checkout_model_sha256=hashlib.sha256(pathlib.Path('core/data/handwriting.bin').read_bytes()).hexdigest(),checks=[],checkout_source_sha256={str(f):hashlib.sha256(f.read_bytes()).hexdigest() for pattern in ('core/src/*.rs','bridge/src/*.rs','android/src/dev/inkthrum/*.java','android/tests/dev/inkthrum/tests/*.java') for f in pathlib.Path('.').glob(pattern)},limitations='40 preselected recorded samples, one uppercase and lowercase per held-out writer, cycling C/H/M/R/S/T/V/W. No model fitting or selection uses this replay. Native touch dispatch and correction/refresh checks, not a full native accuracy or retrieval certification. Stylus recordings replayed with synthetic timing; no physical finger test. Checkout hashes describe local files; installed binary hashes are verified separately. This record alone does not prove source-to-binary reproducibility.')
try:
 run('push',str(a.samples),'/data/local/tmp/inkthrum-heldout.json')
 run('shell','pm','clear','dev.inkthrum')
 run('shell','cmd','package','set-home-activity','dev.inkthrum/.HomeActivity')
 raw=run('shell','am','instrument','-w','dev.inkthrum.tests/.HandwritingTests',timeout=600)
 (a.out/'instrumentation.txt').write_text(raw)
 for key in ('checks','observations'):
  match=re.search(r'INSTRUMENTATION_RESULT: '+key+r'=(.*)',raw)
  require(match is not None,'Missing instrumentation '+key)
  record[key]=json.loads(match[1])
 require('INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw,raw)
 require([(s.get('id'),s.get('label')) for s in record['observations']]==[(s['id'],s['label']) for s in expected],'Native observation cohort is incomplete or changed')
 require(all(len(s.get('query',''))==1 for s in record['observations']),'Native observations must report one-letter queries')
 expected_checks=['H03 native replay has 40 preselected held-out uppercase/lowercase samples']
 for n,sample in enumerate(expected):
  expected_checks += ['H03 recorded sample '+sample['id']+' appends exactly one letter','H03 recorded sample '+sample['id']+' keeps alternatives and rows on refresh','H03 query shows continuation guidance for '+sample['id']]
  if n==0:expected_checks += ['H03 correction is visibly offered','H03 explicit correction changes the final letter']
 expected_checks += ['H03 a tap never appends a letter']
 expected_checks += ['A stem has a correction'] + ['Drawing adds regardless of start height '+str(n) for n in (1,2,3)]
 require(record['checks']==[dict(case=name,passed=True) for name in expected_checks],'Native checks are incomplete or failed')
 record['completed']=True
finally:(a.out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps({k:v for k,v in record.items() if k not in ('checkout_source_sha256','checks','observations')}))
