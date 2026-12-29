#!/usr/bin/env python3
"""Capture bounded per-gesture gfxinfo traces on an explicitly owned emulator."""
import argparse
import csv
import hashlib
import json
import math
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

p = argparse.ArgumentParser()
p.add_argument('--serial', required=True)
p.add_argument('--adb-port', required=True)
p.add_argument('--apk', type=pathlib.Path, required=True)
p.add_argument('--tests', type=pathlib.Path, required=True)
p.add_argument('--image-info', type=pathlib.Path, required=True)
p.add_argument('--case', choices=['reference', 'scroll', 'draw'], required=True)
p.add_argument('--out', type=pathlib.Path, required=True)
a = p.parse_args()
assert re.fullmatch(r'emulator-\d+', a.serial)
a.out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]


def run(*words, timeout=60, binary=False):
    raw = subprocess.check_output(adb + list(words), timeout=timeout)
    return raw if binary else raw.decode().strip()


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def ui(name):
    for attempt in range(3):
        run('shell', 'rm', '-f', '/sdcard/frames-ui.xml')
        status = run('shell', 'uiautomator', 'dump', '/sdcard/frames-ui.xml')
        (a.out / f'{name}-dump-{attempt}.txt').write_text(status + '\n')
        try:
            raw = run('exec-out', 'cat', '/sdcard/frames-ui.xml')
            tree = ET.fromstring(raw)
            (a.out / (name + '.xml')).write_text(raw)
            return tree
        except (subprocess.CalledProcessError, ET.ParseError):
            if attempt == 2:
                raise
            time.sleep(.3)


def await_ui(label, name):
    deadline = time.monotonic() + 15
    attempt = 0
    while True:
        tree = ui(f'{name}-{attempt}')
        try:
            node(label, tree)
            return tree
        except StopIteration:
            assert time.monotonic() < deadline, f'Missing visible state: {label}'
            attempt += 1
            time.sleep(.1)


def node(label, tree):
    return next(n for n in tree.iter('node') if label.casefold() in
                ((n.get('text') or '').casefold(), (n.get('content-desc') or '').casefold()))


def bounds(n):
    return tuple(map(int, re.findall(r'\d+', n.get('bounds'))))


def tap(label, tree):
    x, y, right, bottom = bounds(node(label, tree))
    assert right > x and bottom > y
    run('shell', 'input', 'tap', str((x + right) // 2), str((y + bottom) // 2))


def frame_rows(raw):
    header = None
    rows = []
    for line in raw.splitlines():
        if line.startswith('Flags,IntendedVsync,'):
            header = next(csv.reader([line]))
        elif header and line and line[0].isdigit() and ',' in line:
            rows.append(dict(zip(header, next(csv.reader([line])))))
    return rows


def summarize(trials):
    durations = []
    seen = set()
    excluded_flags = invalid = 0
    for trial in trials:
        for row in trial['raw_frame_rows']:
            if row.get('Flags') != '0':
                excluded_flags += 1
                continue
            start, end = int(row['IntendedVsync']), int(row['FrameCompleted'])
            if not 0 < start < end < 2**63 - 1:
                invalid += 1
                continue
            identity = (start, end)
            assert identity not in seen, 'Duplicate frames across reset traces'
            seen.add(identity)
            durations.append((end - start) / 1e6)
    assert durations, 'No valid frames'
    durations.sort()
    misses = sum(d > 1000 / 60 for d in durations)
    return {'frames': len(durations), 'p50_ms': durations[math.ceil(.5 * len(durations)) - 1],
            'p95_ms': durations[math.ceil(.95 * len(durations)) - 1],
            'p99_ms': durations[math.ceil(.99 * len(durations)) - 1],
            'over_60hz_budget': misses, 'over_60hz_fraction': misses / len(durations),
            'excluded_flagged_rows': excluded_flags, 'invalid_or_incomplete_rows': invalid,
            'durations_ms': durations}


assert run('shell', 'getprop', 'ro.kernel.qemu') == '1'
assert re.findall(r'UserInfo\{(\d+):', run('shell', 'pm', 'list', 'users')) == ['0'], 'Benchmark requires a single personal profile'
record = {'completed': False, 'case': a.case, 'trials': [],
          'api': run('shell', 'getprop', 'ro.build.version.sdk'),
          'fingerprint': run('shell', 'getprop', 'ro.build.fingerprint'),
          'image': json.loads(a.image_info.read_text()),
          'apk_sha256': digest(a.apk), 'tests_sha256': digest(a.tests),
          'harness_sha256': digest(pathlib.Path(__file__)),
          'reference_source_sha256': digest(pathlib.Path('android/tests/dev/inkthrum/tests/StockListActivity.java')),
          'count_probe_source_sha256': digest(pathlib.Path('android/tests/dev/inkthrum/tests/FrameCountTests.java')),
          'source_revision': subprocess.check_output(['git', 'rev-parse', 'HEAD'], text=True).strip(),
          'source_dirty': bool(subprocess.check_output(['git', 'status', '--porcelain'])),
          'metric': 'FrameCompleted minus IntendedVsync for completed Flags=0 frames, '
                    'nearest-rank percentiles and strictly greater than 1000/60 ms deadlines. '
                    'This is emulator wall-clock duration, not GPU execution time or real-phone evidence.',
          'procedure': 'Reset gfxinfo before each gesture and retain the complete raw output afterward. '
                       'Twelve alternating 400 ms swipes use identical coordinates for app and reference. '
                       'The reference is a plain Android ListView with the same entry count, default '
                       'text-only rows and a full-screen viewport; Inkthrum has icons and its normal header. '
                       'Drawing uses ten separate 33-point L strokes with 40 ms point intervals, '
                       'including the first classifier use. Navigation and settling occur outside each trace.'}
assert record['api'] == '30' and record['fingerprint'] == record['image']['fingerprint']
try:
    run('shell', 'wm', 'size', '720x1280')
    run('shell', 'wm', 'density', '320')
    run('shell', 'settings', 'put', 'system', 'font_scale', '1.0')
    run('shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0')
    run('shell', 'settings', 'put', 'system', 'user_rotation', '0')
    run('shell', 'cmd', 'uimode', 'night', 'no')
    record['size'], record['density'] = run('shell', 'wm', 'size'), run('shell', 'wm', 'density')
    assert record['size'].endswith('720x1280') and record['density'].endswith('320')
    for package, apk in [('dev.inkthrum', a.apk), ('dev.inkthrum.tests', a.tests)]:
        run('install', '--no-incremental', '-r', str(apk), timeout=180)
        installed = run('shell', 'pm', 'path', package).removeprefix('package:')
        assert hashlib.sha256(run('exec-out', 'cat', installed, binary=True)).hexdigest() == digest(apk)
    catalog = run('shell', 'cmd', 'package', 'query-activities', '--brief', '--components',
                  '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.LAUNCHER')
    # The launcher excludes its own entry from the catalog. Match that count.
    record['catalog_components'] = [c for c in re.findall(r'^[\w.]+/[\w.$]+$', catalog, re.M)
                                    if not c.startswith('dev.inkthrum/')]
    count = len(record['catalog_components'])
    assert 20 <= count <= 200
    record['launcher_activity_count'] = count
    record['animation_scales'] = {key: run('shell', 'settings', 'get', 'global', key)
                                  for key in ('window_animation_scale', 'transition_animation_scale',
                                              'animator_duration_scale')}
    renderer = run('shell', 'dumpsys', 'SurfaceFlinger')
    (a.out / 'surfaceflinger.txt').write_text(renderer + '\n')
    record['renderer'] = [line.strip() for line in renderer.splitlines() if 'GLES:' in line]
    assert record['renderer'], 'Actual renderer not identified'
    run('shell', 'cmd', 'notification', 'disallow_listener', 'dev.inkthrum/dev.inkthrum.MediaListener')
    run('shell', 'pm', 'clear', 'dev.inkthrum')
    run('shell', 'am', 'start', '-W', '-n', 'dev.inkthrum/.HomeActivity')
    tree = await_ui('Skip', 'onboarding')
    tap('Skip', tree)
    tree = await_ui('All apps', 'home')
    tap('All apps', tree)
    tree = await_ui('All apps · alphabetical', 'drawer')
    node('All apps · alphabetical', tree)
    probe = run('shell', 'am', 'instrument', '-w', 'dev.inkthrum.tests/.FrameCountTests')
    (a.out / 'drawer-count.txt').write_text(probe + '\n')
    observed = re.search(r'INSTRUMENTATION_RESULT: rows=(\d+)', probe)
    assert 'INSTRUMENTATION_CODE: -1' in probe and 'failure=' not in probe and observed, 'Drawer count probe failed'
    record['drawer_row_count'] = int(observed[1])
    assert record['drawer_row_count'] == count, 'Reference count differs from the actual drawer'
    # Target-process instrumentation can restart Home. Re-establish the drawer
    # before deriving geometry, warming frames, or collecting any timing.
    run('shell', 'am', 'start', '-W', '-n', 'dev.inkthrum/.HomeActivity')
    tree = await_ui('All apps', 'home-after-count')
    tap('All apps', tree)
    tree = await_ui('All apps · alphabetical', 'drawer-after-count')
    listing = next(n for n in tree.iter('node') if n.get('class') == 'android.widget.ListView')
    left, top, right, bottom = bounds(listing)
    x, low, high = (left + right) // 2, bottom - (bottom - top) // 5, top + (bottom - top) // 5
    record['swipe'] = {'x': x, 'low_y': low, 'high_y': high, 'duration_ms': 400,
                       'app_list_bounds': [left, top, right, bottom]}
    target = 'dev.inkthrum.tests' if a.case == 'reference' else 'dev.inkthrum'
    if a.case == 'reference':
        run('shell', 'am', 'start', '-W', '-n', 'dev.inkthrum.tests/.StockListActivity', '--ei', 'count', str(count))
        await_ui('Stock list reference', 'reference')
    for index in range(10 if a.case == 'draw' else 12):
        if a.case == 'draw':
            tap('Home suggestions', ui(f'before-home-{index}'))
            tree = ui(f'home-{index}')
            node('Draw on the list to find an app', tree)
        else:
            tree = ui(f'before-{index}')
        visible_before = [n.get('text') for n in tree.iter('node') if n.get('text')]
        time.sleep(1)
        run('shell', 'dumpsys', 'gfxinfo', target, 'reset')
        if a.case == 'draw':
            # Stay inside the normal phone list, below its header and above its end.
            stroke_left, stroke_top = left + 80, top + 24
            stroke_bottom, stroke_right = min(bottom - 80, stroke_top + 240), left + 280
            points = [(stroke_left, round(stroke_top + (stroke_bottom - stroke_top) * i / 20)) for i in range(21)]
            points += [(round(stroke_left + (stroke_right - stroke_left) * i / 12), stroke_bottom) for i in range(1, 13)]
            encoded = ':'.join(f'{px},{py}' for px, py in points)
            injected = run('shell', 'am', 'instrument', '-w', '-e', 'points', encoded,
                           'dev.inkthrum.tests/.InputDriver')
            (a.out / f'input-{index}.txt').write_text(injected + '\n')
            assert 'INSTRUMENTATION_CODE: -1' in injected and 'failure=' not in injected
            time.sleep(1)
        else:
            start_y, end_y = (low, high) if index % 2 == 0 else (high, low)
            run('shell', 'input', 'swipe', str(x), str(start_y), str(x), str(end_y), '400')
            time.sleep(2)
        after = await_ui('L', f'after-{index}') if a.case == 'draw' else ui(f'after-{index}')
        if a.case == 'draw':
            node('L', after)
        else:
            visible_after = [n.get('text') for n in after.iter('node') if n.get('text')]
            assert visible_before != visible_after, 'Swipe did not visibly move rows'
        raw = run('shell', 'dumpsys', 'gfxinfo', target, 'framestats')
        (a.out / f'frames-{index}.txt').write_text(raw + '\n')
        rows = frame_rows(raw)
        assert 0 < len(rows) < 120, 'Empty or potentially truncated frame buffer'
        record['trials'].append({'index': index + 1, 'raw_frame_rows': rows,
                                  'raw_trace_sha256': hashlib.sha256((raw + '\n').encode()).hexdigest(),
                                  'raw_trace': raw})
        print(f'PASS {a.case} gesture {index + 1}: {len(rows)} raw frames', flush=True)
    record['summary'] = summarize(record['trials'])
    record['completed'] = True
finally:
    (a.out / 'results.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps(record['summary']))
