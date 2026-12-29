#!/usr/bin/env python3
"""Run feature suites on an explicitly owned emulator and screen profile."""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess

p = argparse.ArgumentParser()
p.add_argument('--serial', required=True)
p.add_argument('--adb-port', required=True)
p.add_argument('--size', choices=['phone', 'tablet'], required=True)
p.add_argument('--apk', type=pathlib.Path, required=True)
p.add_argument('--tests', type=pathlib.Path, required=True)
p.add_argument('--out', type=pathlib.Path, required=True)
p.add_argument('--image-info', type=pathlib.Path, required=True)
p.add_argument('--samples', type=pathlib.Path)
p.add_argument('--archive', type=pathlib.Path)
p.add_argument('--audio', type=pathlib.Path)
p.add_argument('--pulse-server')
p.add_argument('--suites', nargs='+', default=['breadth', 'preferences', 'context', 'contacts', 'calendar', 'media', 'appearance', 'widgets', 'weather', 'clock', 'home', 'handwriting', 'speech', 'profiles'])
a = p.parse_args()
counts = dict(breadth=22, preferences=47, context=14, contacts=10, calendar=8, media=10, appearance=14, widgets=11, weather=28, clock=3, home=31, handwriting=124, speech=20, profiles=14)
if len(set(a.suites)) != len(a.suites) or any(s not in counts for s in a.suites):
    raise SystemExit('Select distinct known suites')
if a.tests.resolve() != pathlib.Path('build/tests.apk').resolve():
    raise SystemExit('Existing child suites require build/tests.apk')
if not re.fullmatch(r'emulator-\d+', a.serial):
    raise SystemExit('Select an owned emulator')
if 'handwriting' in a.suites and (a.samples is None or a.archive is None):
    raise SystemExit('Handwriting requires the fixed samples and licensed archive')
if 'speech' in a.suites and (a.audio is None or a.pulse_server is None):
    raise SystemExit('Speech requires synthesized audio and an isolated monitor server')
a.out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]
def run(*args, timeout=60):
    return subprocess.check_output(adb + list(args), timeout=timeout).decode().strip()
def require(ok, message):
    if not ok:
        raise AssertionError(message)
def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()
require(run('shell', 'getprop', 'ro.kernel.qemu') == '1', 'Emulator required')
require(run('shell', 'getprop', 'sys.boot_completed') == '1', 'Emulator not booted')
expected_size = '720x1280' if a.size == 'phone' else '1440x2560'
expected_density = '320' if a.size == 'phone' else '240'
run('shell', 'wm', 'size', expected_size)
run('shell', 'wm', 'density', expected_density)
run('shell', 'settings', 'put', 'system', 'font_scale', '1.0')
run('shell', 'settings', 'put', 'secure', 'show_ime_with_hard_keyboard', '1')
run('shell', 'cmd', 'connectivity', 'airplane-mode', 'disable')
run('shell', 'svc', 'wifi', 'enable')
run('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0')
run('shell', 'settings', 'put', 'system', 'user_rotation', '0')
run('shell', 'cmd', 'uimode', 'night', 'no')
for package, apk in [('dev.inkthrum', a.apk), ('dev.inkthrum.tests', a.tests)]:
    run('install', '--no-incremental', '-r', str(apk), timeout=180)
    installed = run('shell', 'pm', 'path', package).removeprefix('package:')
    actual = subprocess.check_output(adb + ['exec-out', 'cat', installed], timeout=60)
    require(hashlib.sha256(actual).hexdigest() == digest(apk), 'Installed APK differs')
record = dict(completed=False, api=run('shell','getprop','ro.build.version.sdk'),
              fingerprint=run('shell','getprop','ro.build.fingerprint'),
              size=run('shell','wm','size'), density=run('shell','wm','density'),
              apk_sha256=digest(a.apk), tests_sha256=digest(a.tests),
              harness_sha256=digest(pathlib.Path(__file__)), suites={}, requested_suites=a.suites,
              profile=a.size, source_revision=subprocess.check_output(['git','rev-parse','HEAD']).decode().strip(),
              source_dirty=bool(subprocess.check_output(['git','status','--porcelain'])),
              app_source_sha256={str(f):digest(f) for pattern in (
                  'core/src/**/*.rs', 'bridge/src/**/*.rs', 'android/src/**/*.java',
                  'core/data/*', 'android/AndroidManifest.xml', 'Cargo.toml', 'Cargo.lock',
                  'core/Cargo.toml', 'bridge/Cargo.toml', 'bridge/build.rs')
                  for f in pathlib.Path('.').glob(pattern) if f.is_file()},
              image=json.loads(a.image_info.read_text()),
              scope='Requested suites on the recorded emulator profile only. Full Q07 requires all feature suites at both sizes/APIs. Writer accuracy, whole-product accessibility, visual approval and release checks are separate gates.')
require(re.findall(r'\d+x\d+', record['size'])[-1] == expected_size, 'Effective screen size differs')
require(re.findall(r'\d+', record['density'])[-1] == expected_density, 'Effective density differs')
require(str(record['image']['api']).split('.')[0] == record['api'], 'Image API differs')
require(record['image']['fingerprint'] == record['fingerprint'], 'Image fingerprint differs')
def validate_checks(checks, expected):
    require(len(checks) == expected and all(c.get('passed') is True for c in checks), 'Missing/failed checks')
    require(len({c['case'] for c in checks}) == expected, 'Duplicate checks')
def instrument(component, destination, expected, restore=False):
    transcript = destination / ('restore.txt' if restore else 'instrumentation.txt')
    try:
        with transcript.open('w') as log:
            subprocess.run(adb + ['shell', 'am', 'instrument', '-w', component],
                           stdout=log, stderr=subprocess.STDOUT, timeout=300, check=True)
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired):
        (destination / 'interrupted-instrumentation.txt').write_bytes(transcript.read_bytes())
        raise
    raw = transcript.read_text()
    require('INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw, raw)
    match = re.search(r'INSTRUMENTATION_RESULT: checks=(.*)', raw)
    require(match is not None, 'Missing checks')
    checks = json.loads(match[1])
    validate_checks(checks, expected)
    return checks
try:
    for suite in a.suites:
        # The role suite intentionally leaves another launcher selected.
        run('shell', 'cmd', 'package', 'set-home-activity', 'dev.inkthrum/.HomeActivity')
        destination = a.out / suite
        destination.mkdir(exist_ok=True)
        (destination/'results.json').unlink(missing_ok=True)
        print('START', suite, flush=True)
        if suite in ('breadth', 'preferences'):
            run('shell', 'pm', 'clear', 'dev.inkthrum')
            if suite == 'breadth':
                if run('shell', 'pm', 'list', 'packages', 'dev.inkthrum.changefixture') == 'package:dev.inkthrum.changefixture':
                    run('uninstall', 'dev.inkthrum.changefixture')
                run('push', 'build/catalog-fixtures/change-new.apk', '/data/local/tmp/inkthrum-refresh.apk')
            component, count = ('BreadthTests', 22) if suite == 'breadth' else ('PreferenceTests', 37)
            checks = instrument('dev.inkthrum.tests/.' + component, destination, count)
            if suite == 'preferences':
                run('shell', 'am', 'force-stop', 'dev.inkthrum')
                checks += instrument('dev.inkthrum.tests/.RestoreTests', destination, 10, restore=True)
            result = dict(record, completed=True, checks=checks)
            result.pop('suites')
            (destination / 'results.json').write_text(json.dumps(result, indent=2)+'\n')
        else:
            script = {'profiles':'profile', 'contacts':'contact', 'media':'extra', 'appearance':'extra', 'widgets':'extra'}.get(suite, suite)
            cmd = ['python3', f'scripts/android-{script}-ui.py', '--serial', a.serial, '--adb-port', a.adb_port, '--apk', str(a.apk), '--out', str(destination)]
            if suite in ('media', 'appearance', 'widgets'):
                cmd += ['--case', suite]
            if suite == 'profiles':
                cmd += ['--tests', str(a.tests), '--expected-api', record['api'], '--profile', a.size]
            if suite == 'handwriting':
                cmd += ['--samples', str(a.samples), '--archive', str(a.archive), '--tests', str(a.tests)]
            if suite == 'speech':
                cmd += ['--tests', str(a.tests), '--audio', str(a.audio), '--pulse-server', a.pulse_server, '--revision', record['source_revision']]
            if suite in ('weather', 'home'):
                cmd += ['--tests', str(a.tests)]
            if suite == 'home':
                cmd += ['--build-revision', subprocess.check_output(['git','rev-parse','HEAD']).decode().strip()]
            with (destination / 'runner.log').open('w') as log:
                subprocess.run(cmd, stdout=log, stderr=subprocess.STDOUT, timeout=900, check=True)
            result = json.loads((destination/'results.json').read_text())
            require(result.get('completed') is True, 'Suite incomplete')
        validate_checks(result['checks'], counts[suite])
        metadata = result.get('device', result)
        for key in ('api', 'fingerprint', 'size', 'density', 'apk_sha256'):
            if key in metadata:
                require(metadata[key] == record[key], 'Child metadata differs: '+key)
        for key in ('instrumentation_apk_sha256', 'tests_apk_sha256', 'tests_sha256'):
            if key in metadata:
                require(metadata[key] == record['tests_sha256'], 'Child test APK differs')
        record['suites'][suite] = dict(checks=len(result['checks']), path=f'{suite}/results.json', sha256=digest(destination/'results.json'))
        print('PASS', suite, record['suites'][suite]['checks'], flush=True)
    record['completed'] = True
finally:
    (a.out/'matrix.json').write_text(json.dumps(record, indent=2)+'\n')
