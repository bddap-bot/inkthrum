#!/usr/bin/env python3
"""Check actual native layout at a specified system font scale on an owned emulator."""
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
p.add_argument('--font-scale', type=float, required=True)
p.add_argument('--apk', type=pathlib.Path, required=True)
p.add_argument('--tests', type=pathlib.Path, required=True)
p.add_argument('--image-info', type=pathlib.Path, required=True)
p.add_argument('--out', type=pathlib.Path, required=True)
a = p.parse_args()
assert re.fullmatch(r'emulator-\d+', a.serial)
assert 1 <= a.font_scale <= 2
a.out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]


def run(*args, timeout=60):
    return subprocess.check_output(adb + list(args), timeout=timeout).decode().strip()


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


assert run('shell', 'getprop', 'ro.kernel.qemu') == '1'
record = {'completed': False, 'api': run('shell', 'getprop', 'ro.build.version.sdk'),
          'fingerprint': run('shell', 'getprop', 'ro.build.fingerprint'),
          'image': json.loads(a.image_info.read_text()),
          'apk_sha256': digest(a.apk), 'tests_sha256': digest(a.tests),
          'harness_sha256': digest(pathlib.Path(__file__)),
          'test_source_sha256': digest(pathlib.Path('android/tests/dev/inkthrum/tests/LargeTextTests.java')),
          'revision': subprocess.check_output(['git', 'rev-parse', 'HEAD'], text=True).strip(),
          'source_dirty': bool(subprocess.check_output(['git', 'status', '--porcelain'])),
          'app_source_sha256': {str(f): digest(f) for f in sorted(pathlib.Path('android/src').rglob('*.java'))},
          'font_scale': a.font_scale, 'profile': a.size, 'orientations': {},
          'limitations': 'Native layout and actual UI navigation only. This is not a TalkBack or visual-design approval. '
                         'Partially scrolled app rows may be clipped; main controls must expose a 48 dp target. '
                         'A typed Clock result must expose at least 48 dp above the system keyboard.'}
assert record['image']['fingerprint'] == record['fingerprint']
original_font = run('shell', 'settings', 'get', 'system', 'font_scale')
original_rotation = run('shell', 'settings', 'get', 'system', 'user_rotation')
original_accelerometer = run('shell', 'settings', 'get', 'system', 'accelerometer_rotation')
try:
    for package, apk in [('dev.inkthrum', a.apk), ('dev.inkthrum.tests', a.tests)]:
        run('install', '--no-incremental', '-r', str(apk), timeout=180)
        installed = run('shell', 'pm', 'path', package).removeprefix('package:')
        actual = subprocess.check_output(adb + ['exec-out', 'cat', installed], timeout=60)
        assert hashlib.sha256(actual).hexdigest() == digest(apk)
    size, density = ('720x1280', '320') if a.size == 'phone' else ('1440x2560', '240')
    run('shell', 'wm', 'size', size)
    run('shell', 'wm', 'density', density)
    record['size'] = run('shell', 'wm', 'size')
    record['density'] = run('shell', 'wm', 'density')
    assert record['size'].endswith(size) and record['density'].endswith(density)
    run('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0')
    run('shell', 'settings', 'put', 'system', 'font_scale', str(a.font_scale))
    run('shell', 'cmd', 'uimode', 'night', 'no')
    for orientation, rotation in [('portrait', '0'), ('landscape', '1')]:
        run('shell', 'settings', 'put', 'system', 'user_rotation', rotation)
        run('shell', 'am', 'force-stop', 'dev.inkthrum')
        raw = run('shell', 'am', 'instrument', '-w', 'dev.inkthrum.tests/.LargeTextTests', timeout=150)
        (a.out / f'{orientation}.txt').write_text(raw + '\n')
        fields = dict(re.findall(r'^INSTRUMENTATION_RESULT: (\w+)=(.*)$', raw, re.M))
        entry = {key: json.loads(fields[key]) for key in ['checks', 'controls', 'phases'] if key in fields}
        entry['raw_sha256'] = digest(a.out / f'{orientation}.txt')
        entry['raw'] = raw
        record['orientations'][orientation] = entry
        assert 'failure' not in fields and 'INSTRUMENTATION_CODE: -1' in raw, fields.get('failure', raw)
        assert abs(float(fields['font_scale']) - a.font_scale) < .001
        assert int(fields['density_dpi']) == int(density)
        assert int(fields['orientation']) == (1 if orientation == 'portrait' else 2)
        assert len(entry['checks']) > 30 and all(check['pass'] for check in entry['checks'])
        assert len({c['case'] for c in entry['checks']}) == len(entry['checks'])
        print('PASS', orientation, len(entry['checks']), flush=True)
    record['completed'] = True
finally:
    for key, value in [('font_scale', original_font), ('user_rotation', original_rotation),
                       ('accelerometer_rotation', original_accelerometer)]:
        if value == 'null':
            run('shell', 'settings', 'delete', 'system', key)
        else:
            run('shell', 'settings', 'put', 'system', key, value)
    (a.out / 'results.json').write_text(json.dumps(record, indent=2) + '\n')
