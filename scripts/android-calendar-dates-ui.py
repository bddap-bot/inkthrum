#!/usr/bin/env python3
"""All-day provider dates and original event intents on an explicitly selected emulator."""
import argparse, hashlib, json, pathlib, re, subprocess, time
p = argparse.ArgumentParser()
p.add_argument('--serial', required=True)
p.add_argument('--adb-port', required=True)
p.add_argument('--out', type=pathlib.Path, required=True)
p.add_argument('--apk', type=pathlib.Path, required=True)
p.add_argument('--history', choices=['timed','all-day'])
a = p.parse_args()
assert re.fullmatch(r'emulator-\d+', a.serial)
a.out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]
def run(*args, binary=False, timeout=30):
    value = subprocess.check_output(adb + list(args), timeout=timeout)
    return value if binary else value.decode().strip()
assert run('shell', 'getprop', 'ro.kernel.qemu') == '1'
installed = run('shell', 'pm', 'path', 'dev.inkthrum').removeprefix('package:')
assert hashlib.sha256(run('exec-out', 'cat', installed, binary=True)).hexdigest() == hashlib.sha256(a.apk.read_bytes()).hexdigest()
installed_tests=run('shell','pm','path','dev.inkthrum.tests').removeprefix('package:')
assert hashlib.sha256(run('exec-out','cat',installed_tests,binary=True)).hexdigest()==hashlib.sha256(pathlib.Path('build/tests.apk').read_bytes()).hexdigest()
record = {'history_control': a.history, 'completed': False, 'api': run('shell','getprop','ro.build.version.sdk'),
          'fingerprint': run('shell','getprop','ro.build.fingerprint'),
          'size': run('shell','wm','size'), 'density': run('shell','wm','density'),
          'apk_sha256': hashlib.sha256(a.apk.read_bytes()).hexdigest(),
          'apk_bytes': a.apk.stat().st_size,
          'instrumentation_apk_sha256': hashlib.sha256(pathlib.Path('build/tests.apk').read_bytes()).hexdigest(),
          'harness_sha256': hashlib.sha256(pathlib.Path(__file__).read_bytes()).hexdigest(),
          'source_base': subprocess.check_output(['git','rev-parse','HEAD']).decode().strip(),
          'source_sha256': {str(f):hashlib.sha256(f.read_bytes()).hexdigest() for pattern in ('core/src/*.rs','bridge/src/*.rs','android/src/dev/inkthrum/*.java','android/tests/dev/inkthrum/tests/*.java','android/AndroidManifest.xml') for f in pathlib.Path('.').glob(pattern)},
          'checks': [], 'limitations': 'API30 emulator only. Synthetic local all-day/timed provider events in four zones including23/25-hour days. External event intents intercepted to inspect original timestamps; actual external calendar launch covered by the separate timed-event suite. No real account or phone.'}
original_zone=run('shell','getprop','persist.sys.timezone')
original_time=int(run('shell','date','+%s'))*1000
started=time.monotonic()
record['original_timezone']=original_zone
try:
    run('shell','pm','clear','dev.inkthrum')
    arguments=['-e','history',a.history] if a.history else []
    raw = run('shell','am','instrument','-w',*arguments,'dev.inkthrum.tests/.CalendarDateTests',timeout=240)
    (a.out/'instrumentation.txt').write_text(raw)
    assert 'INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw, raw
    record['checks'] = json.loads(re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',raw)[1])
    assert len(record['checks'])==(4 if a.history else 40) and all(c['passed'] for c in record['checks'])
    record['restored_timezone']=run('shell','getprop','persist.sys.timezone')
    assert record['restored_timezone']==original_zone
    restored=int(run('shell','date','+%s'))*1000
    record['clock_restore_error_ms']=restored-(original_time+int((time.monotonic()-started)*1000))
    assert abs(record['clock_restore_error_ms'])<10000
    record['completed'] = True
finally:
    cleanup=[]
    try: run('shell','cmd','alarm','set-timezone',original_zone)
    except Exception as error: cleanup.append('timezone: '+str(error))
    try: run('shell','cmd','alarm','set-time',str(original_time+int((time.monotonic()-started)*1000)))
    except Exception as error: cleanup.append('clock: '+str(error))
    record['cleanup_errors']=cleanup
    if cleanup: record['completed']=False
    (a.out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
    if cleanup: raise RuntimeError('; '.join(cleanup))
print(json.dumps(record['checks']))
