#!/usr/bin/env python3
"""Opt-in contacts and permission revocation on an explicitly selected emulator."""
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
          'checks': [], 'limitations': 'Recorded emulator profile only. Synthetic local contact and number; system dialer/composer opened without placing a call or sending a message. No real-phone coverage.'}
try:
    run('shell','pm','clear','dev.inkthrum')
    raw = run('shell','am','instrument','-w','dev.inkthrum.tests/.ContactTests',timeout=180)
    (a.out/'instrumentation.txt').write_text(raw)
    assert 'INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw, raw
    record['checks'] = json.loads(re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',raw)[1])
    run('shell','pm','revoke','dev.inkthrum','android.permission.READ_CONTACTS')
    run('shell','am','force-stop','dev.inkthrum')
    run('shell','am','start','-W','-n','dev.inkthrum/.HomeActivity')
    deadline=time.monotonic()+15
    attempt=0
    while True:
        run('shell','uiautomator','dump','/sdcard/contacts.xml')
        ui = run('exec-out','cat','/sdcard/contacts.xml')
        (a.out/f'revoked-{attempt}.xml').write_text(ui)
        if 'Contacts denied' in ui and 'Open ' in ui:
            (a.out/'revoked.xml').write_text(ui)
            break
        assert time.monotonic()<deadline, 'Revoked contact guidance did not appear on Home'
        attempt+=1
        time.sleep(.2)
    restored = run('shell','am','instrument','-w','-e','restore','true','dev.inkthrum.tests/.ContactTests',timeout=60)
    (a.out/'restore.txt').write_text(restored)
    assert 'INSTRUMENTATION_CODE: -1' in restored and 'failure=' not in restored, restored
    record['checks'] += json.loads(re.search(r'INSTRUMENTATION_RESULT: checks=(.*)',restored)[1])
    record['completed'] = True
finally:
    (a.out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps(record['checks']))
