#!/usr/bin/env python3
"""Native consent controls under real failed preference replacement on an owned emulator."""
import argparse, hashlib, json, pathlib, re, subprocess
p = argparse.ArgumentParser()
for name in ('serial', 'adb-port', 'apk', 'tests', 'image-info', 'out'):
    p.add_argument('--' + name, required=True)
a = p.parse_args()
assert re.fullmatch(r'emulator-\d+', a.serial)
out = pathlib.Path(a.out)
out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]
def run(*args, binary=False, timeout=60):
    data = subprocess.check_output(adb + list(args), timeout=timeout)
    return data if binary else data.decode().strip()
def digest(path):
    return hashlib.sha256(pathlib.Path(path).read_bytes()).hexdigest()
assert run('shell', 'getprop', 'ro.kernel.qemu') == '1'
record = {'completed': False, 'apk_sha256': digest(a.apk), 'tests_apk_sha256': digest(a.tests),
          'api': run('shell', 'getprop', 'ro.build.version.sdk'), 'fingerprint': run('shell', 'getprop', 'ro.build.fingerprint'),
          'size': run('shell', 'wm', 'size'), 'density': run('shell', 'wm', 'density'),
          'image': json.loads(pathlib.Path(a.image_info).read_text()),
          'source_base': subprocess.check_output(['git', 'rev-parse', 'HEAD']).decode().strip(),
          'source_sha256': {str(f): digest(f) for pattern in ('android/src/dev/inkthrum/*.java', 'bridge/src/*.rs', 'core/src/*.rs', 'android/tests/dev/inkthrum/tests/*.java', 'android/tests/AndroidManifest.xml', 'scripts/android-opt-out-ui.py') for f in pathlib.Path('.').glob(pattern)},
          'checks': [], 'failures': [],
          'limitations': 'Recorded emulator only. A directory at the temporary save path forces actual replacement failure. Tests inspect effective consent and committed bytes, visible failure, successful retry and cold restart; they do not claim provider-content or real-phone coverage.'}
assert record['api'] == '30' and record['size'].endswith('720x1280') and record['density'].endswith('320')
original_home = run('shell', 'cmd', 'package', 'resolve-activity', '--brief', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME').splitlines()[-1]
assert re.fullmatch(r'[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+', original_home)
listener = 'dev.inkthrum/.MediaListener'
original_access = run('shell', 'settings', 'get', 'secure', 'enabled_notification_listeners')
def suite(feature, restore=False):
    args = ['-e', 'feature', feature]
    if restore: args += ['-e', 'restore', 'true']
    raw = run('shell', 'am', 'instrument', '-w', *args, 'dev.inkthrum.tests/.OptOutTests', timeout=180)
    (out / (feature + ('-restart' if restore else '') + '.txt')).write_text(raw)
    found = re.search(r'INSTRUMENTATION_RESULT: checks=(.*)', raw)
    if found: record['checks'] += json.loads(found[1])
    passed = 'INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw
    if not passed: record['failures'].append(feature + (' restart' if restore else ''))
    return passed
try:
    for package, apk in [('dev.inkthrum', a.apk), ('dev.inkthrum.tests', a.tests)]:
        run('install', '--no-incremental', '-r', apk, timeout=90)
        installed = run('shell', 'pm', 'path', package).removeprefix('package:')
        assert hashlib.sha256(run('exec-out', 'cat', installed, binary=True, timeout=90)).hexdigest() == digest(apk)
    run('shell', 'cmd', 'package', 'set-home-activity', 'dev.inkthrum/.HomeActivity')
    for feature in ('location', 'contacts', 'calendar', 'media'):
        run('shell', 'pm', 'clear', 'dev.inkthrum')
        for permission in ('ACCESS_FINE_LOCATION', 'ACCESS_COARSE_LOCATION', 'READ_CONTACTS', 'READ_CALENDAR'):
            run('shell', 'pm', 'grant', 'dev.inkthrum', 'android.permission.' + permission)
        run('shell', 'cmd', 'notification', 'allow_listener', listener)
        if suite(feature):
            run('shell', 'am', 'force-stop', 'dev.inkthrum')
            suite(feature, restore=True)
    record['completed'] = not record['failures'] and len(record['checks']) == 32 and all(c['passed'] for c in record['checks'])
finally:
    try:
        if 'dev.inkthrum/' not in original_access:
            run('shell', 'cmd', 'notification', 'disallow_listener', listener)
        run('shell', 'cmd', 'package', 'set-home-activity', original_home)
    finally:
        (out / 'results.json').write_text(json.dumps(record, indent=2) + '\n')
assert record['completed'], record['failures']
print(json.dumps(record['checks']))
