#!/usr/bin/env python3
"""Real configured-widget recovery with an oversized installed label on an owned emulator."""
import argparse, hashlib, json, pathlib, re, subprocess
p = argparse.ArgumentParser()
for name in ('serial', 'adb-port', 'apk', 'tests', 'fixture', 'image-info', 'out'):
    p.add_argument('--' + name, required=True)
a = p.parse_args()
assert re.fullmatch(r'emulator-\d+', a.serial), 'Select an owned emulator'
out = pathlib.Path(a.out)
out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]
def run(*args, binary=False, timeout=60):
    value = subprocess.check_output(adb + list(args), timeout=timeout)
    return value if binary else value.decode().strip()
def digest(path):
    return hashlib.sha256(pathlib.Path(path).read_bytes()).hexdigest()
def remove_fixture():
    if run('shell', 'pm', 'list', 'packages', 'dev.inkthrum.invalidfixture'):
        run('uninstall', 'dev.inkthrum.invalidfixture')
assert run('shell', 'getprop', 'ro.kernel.qemu') == '1'
assert run('shell', 'id', '-u') == '0', 'A rooted disposable emulator is required'
record = {'completed': False, 'apk_sha256': digest(a.apk), 'tests_apk_sha256': digest(a.tests),
          'fixture_sha256': digest(a.fixture), 'image': json.loads(pathlib.Path(a.image_info).read_text()),
          'source_base': subprocess.check_output(['git', 'rev-parse', 'HEAD']).decode().strip(),
          'source_sha256': {str(f): digest(f) for pattern in ('core/src/*.rs', 'bridge/src/*.rs', 'android/src/dev/inkthrum/*.java', 'android/tests/dev/inkthrum/tests/*.java', 'android/tests/AndroidManifest.xml', 'scripts/android-widget-init-ui.py', 'scripts/build-catalog-fixtures.py') for f in pathlib.Path('.').glob(pattern)},
          'api': run('shell', 'getprop', 'ro.build.version.sdk'),
          'fingerprint': run('shell', 'getprop', 'ro.build.fingerprint'),
          'size': run('shell', 'wm', 'size'), 'density': run('shell', 'wm', 'density'),
          'checks': [], 'limitations': 'Configured native widget, oversized platform label and cold process on the recorded emulator only. This does not simulate every invalid catalog or provider/profile combination.'}
assert record['api'] == '30' and record['size'].endswith('720x1280') and record['density'].endswith('320')
original_home = run('shell', 'cmd', 'package', 'resolve-activity', '--brief', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME').splitlines()[-1]
assert re.fullmatch(r'[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+', original_home)
def suite(phase, *extra):
    raw = run('shell', 'am', 'instrument', '-w', '-e', 'phase', phase, *extra, 'dev.inkthrum.tests/.WidgetInitTests', timeout=180)
    (out / (phase + '.txt')).write_text(raw)
    match = re.search(r'INSTRUMENTATION_RESULT: checks=(.*)', raw)
    if match:
        record['checks'] += json.loads(match[1])
    assert 'INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw, raw
    return raw
try:
    remove_fixture()
    for package, apk in [('dev.inkthrum', a.apk), ('dev.inkthrum.tests', a.tests)]:
        run('install', '--no-incremental', '-r', apk, timeout=90)
        installed = run('shell', 'pm', 'path', package).removeprefix('package:')
        assert hashlib.sha256(run('exec-out', 'cat', installed, binary=True, timeout=90)).hexdigest() == digest(apk)
    run('shell', 'cmd', 'package', 'set-home-activity', 'dev.inkthrum/.HomeActivity')
    run('shell', 'pm', 'clear', 'dev.inkthrum')
    raw = suite('prepare')
    widget_id = re.search(r'widget_id=(\d+)', raw)[1]
    record['widget_id'] = int(widget_id)
    before = run('exec-out', 'cat', '/data/user/0/dev.inkthrum/files/state.json', binary=True)
    (out / 'preferences-before.json').write_bytes(before)
    run('install', '--no-incremental', '-r', a.fixture, timeout=90)
    run('shell', 'am', 'force-stop', 'dev.inkthrum')
    suite('verify', '-e', 'id', widget_id)
    assert len(record['checks']) == 12 and all(c['passed'] for c in record['checks'])
    record['completed'] = True
finally:
    try:
        remove_fixture()
        run('shell', 'cmd', 'package', 'set-home-activity', original_home)
    finally:
        (out / 'results.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps(record['checks']))
