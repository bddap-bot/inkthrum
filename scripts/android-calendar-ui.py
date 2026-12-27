#!/usr/bin/env python3
"""Calendar provider, header and date changes on an explicitly selected emulator."""
import argparse, hashlib, json, pathlib, re, subprocess, time
p = argparse.ArgumentParser()
p.add_argument('--serial', required=True)
p.add_argument('--adb-port', required=True)
p.add_argument('--out', type=pathlib.Path, required=True)
p.add_argument('--apk', type=pathlib.Path, required=True)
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
record = {'completed': False, 'api': run('shell','getprop','ro.build.version.sdk'),
          'fingerprint': run('shell','getprop','ro.build.fingerprint'),
          'size': run('shell','wm','size'), 'density': run('shell','wm','density'),
          'apk_sha256': hashlib.sha256(a.apk.read_bytes()).hexdigest(),
          'apk_bytes': a.apk.stat().st_size,
          'instrumentation_apk_sha256': hashlib.sha256(pathlib.Path('build/tests.apk').read_bytes()).hexdigest(),
          'harness_sha256': hashlib.sha256(pathlib.Path(__file__).read_bytes()).hexdigest(),
          'source_base': subprocess.check_output(['git','rev-parse','HEAD']).decode().strip(),
          'source_sha256': {str(f):hashlib.sha256(f.read_bytes()).hexdigest() for pattern in ('core/src/*.rs','bridge/src/*.rs','android/src/dev/inkthrum/*.java','android/tests/dev/inkthrum/tests/*.java','android/AndroidManifest.xml') for f in pathlib.Path('.').glob(pattern)},
          'checks': [], 'limitations': 'Recorded emulator profile only. Synthetic local calendar with two events; system time changes restored. no real account or phone used.'}
try:
    # The external calendar fixture needs its own provider grants before an
    # event deep link. These do not grant anything to the launcher under test.
    calendar_apk = run('shell','pm','path','ws.xsoh.etar').removeprefix('package:')
    assert calendar_apk.startswith('/'), 'Install the documented Etar fixture first'
    record['calendar_fixture_sha256'] = hashlib.sha256(run('exec-out','cat',calendar_apk,binary=True)).hexdigest()
    run('shell','pm','grant','ws.xsoh.etar','android.permission.READ_CALENDAR')
    run('shell','pm','grant','ws.xsoh.etar','android.permission.WRITE_CALENDAR')
    if int(record['api']) >= 31:
        run('shell','appops','set','ws.xsoh.etar','SCHEDULE_EXACT_ALARM','allow')
        record['calendar_alarm_access'] = run('shell','appops','get','ws.xsoh.etar','SCHEDULE_EXACT_ALARM')
        assert 'SCHEDULE_EXACT_ALARM: allow' in record['calendar_alarm_access']
    run('shell','pm','clear','dev.inkthrum')
    raw = run('shell','am','instrument','-w','dev.inkthrum.tests/.CalendarTests',timeout=180)
    (a.out/'instrumentation.txt').write_text(raw)
    assert 'INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw, raw
    record['checks'] = json.loads(re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',raw)[1])
    record['completed'] = True
finally:
    (a.out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps(record['checks']))
