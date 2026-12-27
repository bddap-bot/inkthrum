#!/usr/bin/env python3
"""Measure ten process-cold launches through an actual native UI response."""
import argparse
import hashlib
import json
import math
import pathlib
import re
import statistics
import subprocess
import time

p = argparse.ArgumentParser()
p.add_argument('--serial', required=True)
p.add_argument('--adb-port', required=True)
p.add_argument('--apk', type=pathlib.Path, required=True)
p.add_argument('--tests', type=pathlib.Path, required=True)
p.add_argument('--image-info', type=pathlib.Path, required=True)
p.add_argument('--out', type=pathlib.Path, required=True)
a = p.parse_args()
assert re.fullmatch(r'emulator-\d+', a.serial), 'Owned emulator required'
a.out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]


def run(*words, timeout=45, binary=False):
    raw = subprocess.check_output(adb + list(words), timeout=timeout)
    return raw if binary else raw.decode().strip()


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def home_component():
    output = run('shell', 'cmd', 'package', 'resolve-activity', '--brief', '--components',
                 '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME')
    components = re.findall(r'^[\w.]+/[\w.$]+$', output, re.M)
    assert len(components) == 1, output
    return components[0]


def summary(values):
    ordered = sorted(values)
    return {'median_ms': statistics.median(values),
            'p95_ms': ordered[math.ceil(.95 * len(ordered)) - 1],
            'minimum_ms': ordered[0], 'maximum_ms': ordered[-1]}


assert run('shell', 'getprop', 'ro.kernel.qemu') == '1'
assert run('shell', 'getprop', 'sys.boot_completed') == '1'
record = {'completed': False, 'api': run('shell', 'getprop', 'ro.build.version.sdk'),
          'fingerprint': run('shell', 'getprop', 'ro.build.fingerprint'),
          'image': json.loads(a.image_info.read_text()),
          'apk_sha256': digest(a.apk), 'apk_bytes': a.apk.stat().st_size,
          'tests_sha256': digest(a.tests), 'harness_sha256': digest(pathlib.Path(__file__)),
          'observer_sha256': digest(pathlib.Path('android/tests/dev/inkthrum/tests/StartupTests.java')),
          'source_revision': subprocess.check_output(['git', 'rev-parse', 'HEAD'], text=True).strip(),
          'source_dirty': bool(subprocess.check_output(['git', 'status', '--porcelain'])),
          'samples': [],
          'procedure': 'Ten force-stop process-cold, filesystem-cache-warm launches after first-run setup. '
                       'A separate test-package process verifies the app PID is absent, waits 500 ms '
                       'and verifies absence again. Device elapsedRealtimeNanos starts immediately before '
                       'am start; the observer injects DOWN/UP on the first visible enabled clickable Apps '
                       'control in a focused native window and waits for All apps · alphabetical. '
                       'No am start -W first-frame value is used as the interactive endpoint. '
                       'The stock launcher is default to prevent automatic process restart. '
                       'Optional providers and the media notification-listener grant are off; '
                       'ten fresh PIDs and actual drawer responses are required.',
          'limitations': 'Verified interactive time is an upper bound including shell dispatch, '
                         'accessibility traversal, synchronous touch injection and response observation. '
                         'Polling sleeps 10 ms, but IPC can take longer. It is not Android TTFD telemetry '
                         'or a real-phone measurement. Boot-cold, first-install and peak-memory costs are not measured.'}
assert record['api'] == '30'
assert record['image']['fingerprint'] == record['fingerprint']
original_home = home_component()
try:
    run('shell', 'wm', 'size', '720x1280')
    run('shell', 'wm', 'density', '320')
    run('shell', 'settings', 'put', 'system', 'font_scale', '1.0')
    run('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0')
    run('shell', 'settings', 'put', 'system', 'user_rotation', '0')
    run('shell', 'cmd', 'uimode', 'night', 'no')
    record['size'] = run('shell', 'wm', 'size')
    record['density'] = run('shell', 'wm', 'density')
    assert record['size'].endswith('720x1280') and record['density'].endswith('320')
    candidates = run('shell', 'cmd', 'package', 'query-activities', '--brief', '--components',
                     '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME')
    stock = re.findall(r'^com\.android\.launcher3/[\w.$]+$', candidates, re.M)
    assert len(stock) == 1, candidates
    record['stock_home_fixture'] = stock[0]
    run('shell', 'cmd', 'package', 'set-home-activity', stock[0])
    assert home_component() == stock[0]
    for package, apk in [('dev.inkthrum', a.apk), ('dev.inkthrum.tests', a.tests)]:
        run('install', '--no-incremental', '-r', str(apk), timeout=180)
        installed = run('shell', 'pm', 'path', package).removeprefix('package:')
        assert hashlib.sha256(run('exec-out', 'cat', installed, binary=True)).hexdigest() == digest(apk)
    catalog = run('shell', 'cmd', 'package', 'query-activities', '--brief', '--components',
                  '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.LAUNCHER')
    record['catalog_components'] = re.findall(r'^[\w.]+/[\w.$]+$', catalog, re.M)
    record['launcher_activity_count'] = len(record['catalog_components'])
    record['animation_scales'] = {key: run('shell', 'settings', 'get', 'global', key)
                                  for key in ('window_animation_scale', 'transition_animation_scale',
                                              'animator_duration_scale')}
    run('shell', 'pm', 'clear', 'dev.inkthrum')
    # A preceding media test grants a system binding, which survives app data
    # clearing and can restart the process after force-stop. Use new-install
    # consent state for this baseline and keep the PID checks strict.
    record['notification_listener_setup'] = run(
        'shell', 'cmd', 'notification', 'disallow_listener',
        'dev.inkthrum/dev.inkthrum.MediaListener')
    run('shell', 'cmd', 'package', 'set-home-activity', stock[0])
    assert home_component() == stock[0]
    with (a.out / 'instrumentation.txt').open('w') as log:
        subprocess.run(adb + ['shell', 'am', 'instrument', '-w',
                             'dev.inkthrum.tests/.StartupTests'], stdout=log,
                       stderr=subprocess.STDOUT, check=True, timeout=240)
    raw = (a.out / 'instrumentation.txt').read_text()
    match = re.search(r'INSTRUMENTATION_RESULT: samples=(.*)', raw)
    if match:
        record['samples'] = json.loads(match[1])
    assert 'INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw, raw
    samples = record['samples']
    assert len(samples) == 10 and len({s['pid'] for s in samples}) == 10
    assert [s['trial'] for s in samples] == list(range(1, 11))
    assert all(s['process_absent_before_launch'] and s['drawer_response_verified']
               and 0 < s['control_available_ms'] < s['verified_interactive_ms'] < 30000 for s in samples)
    record['interactive'] = summary([s['verified_interactive_ms'] for s in samples])
    record['control_available'] = summary([s['control_available_ms'] for s in samples])
    run('shell', 'am', 'force-stop', 'dev.inkthrum')
    run('shell', 'am', 'start', '-W', '-n', 'dev.inkthrum/.HomeActivity')
    time.sleep(10)
    memory = run('shell', 'dumpsys', 'meminfo', 'dev.inkthrum')
    (a.out / 'idle-memory.txt').write_text(memory + '\n')
    record['idle_memory'] = {'settle_seconds_after_am_start_W': 10,
                             'total_pss_kib': int(re.search(r'TOTAL PSS:\s*(\d+)', memory)[1]),
                             'raw': memory}
    record['completed'] = True
finally:
    run('shell', 'cmd', 'package', 'set-home-activity', original_home)
    (a.out / 'results.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps({key: record[key] for key in ('completed', 'interactive', 'control_available')}))
