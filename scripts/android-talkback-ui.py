#!/usr/bin/env python3
"""Observe real TalkBack gestures delivered through an owned emulator touchscreen."""
import argparse
import hashlib
import json
import pathlib
import re
import selectors
import shlex
import subprocess
import time

p = argparse.ArgumentParser()
p.add_argument('--serial', required=True)
p.add_argument('--adb-port', required=True)
p.add_argument('--input-device', required=True)
p.add_argument('--apk', type=pathlib.Path, required=True)
p.add_argument('--tests', type=pathlib.Path, required=True)
p.add_argument('--fixture-info', type=pathlib.Path, required=True)
p.add_argument('--image-info', type=pathlib.Path, required=True)
p.add_argument('--out', type=pathlib.Path, required=True)
a = p.parse_args()
assert re.fullmatch(r'emulator-\d+', a.serial)
assert re.fullmatch(r'/dev/input/event\d+', a.input_device)
a.out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]


def run(*args, timeout=45, binary=False):
    raw = subprocess.check_output(adb + list(args), timeout=timeout)
    return raw if binary else raw.decode().strip()


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


assert run('shell', 'getprop', 'ro.kernel.qemu') == '1'
assert run('shell', 'getprop', 'ro.product.cpu.abi') == 'x86_64'
assert run('shell', 'id', '-u') == '0', 'Rooted owned emulator required for kernel touchscreen input'
assert run('shell', 'settings', 'get', 'system', 'user_rotation') == '0', 'Portrait required'
assert run('shell', 'settings', 'get', 'system', 'accelerometer_rotation') == '0'
size = run('shell', 'wm', 'size')
width, height = map(int, re.findall(r'(\d+)x(\d+)', size)[-1])
device = run('shell', 'getevent', '-lp', a.input_device)
assert 'ABS_MT_POSITION_X' in device and 'ABS_MT_POSITION_Y' in device
assert len(re.findall(r'ABS_MT_POSITION_[XY].*min 0, max 32767', device)) == 2
mapping = run('shell', 'dumpsys', 'input')
(a.out / 'input-device.txt').write_text(device + '\n')
(a.out / 'input-mapping.txt').write_text(mapping + '\n')
name = re.search(r'name:\s*"([^"]+)"', device)[1]
blocks = re.split(r'\n  Device \d+: ', mapping)
assert any(block.startswith(name + '\n') and 'mode - direct' in block
           and 'Viewport INTERNAL: displayId=0,' in block for block in blocks), 'Touchscreen must map to display 0'
fixture = json.loads(a.fixture_info.read_text())
for package, expected in [('com.android.talkback', fixture['apk_sha256']),
                          ('com.reecedunn.espeak', fixture['espeak']['sha256'])]:
    installed = run('shell', 'pm', 'path', package).removeprefix('package:')
    assert hashlib.sha256(run('exec-out', 'cat', installed, binary=True)).hexdigest() == expected
for package, apk in [('dev.inkthrum', a.apk), ('dev.inkthrum.tests', a.tests)]:
    run('install', '--no-incremental', '-r', str(apk), timeout=180)
    installed = run('shell', 'pm', 'path', package).removeprefix('package:')
    assert hashlib.sha256(run('exec-out', 'cat', installed, binary=True)).hexdigest() == digest(apk)
    if package == 'dev.inkthrum.tests':
        test_path = installed
record = {'completed': False, 'api': run('shell', 'getprop', 'ro.build.version.sdk'),
          'fingerprint': run('shell', 'getprop', 'ro.build.fingerprint'), 'size': size,
          'density': run('shell', 'wm', 'density'),
          'font_scale': run('shell', 'settings', 'get', 'system', 'font_scale'),
          'image': json.loads(a.image_info.read_text()), 'fixture': fixture,
          'apk_sha256': digest(a.apk), 'tests_sha256': digest(a.tests),
          'harness_sha256': digest(pathlib.Path(__file__)),
          'test_source_sha256': digest(pathlib.Path('android/tests/dev/inkthrum/tests/TalkBackTests.java')),
          'kernel_source_sha256': digest(pathlib.Path('android/tests/dev/inkthrum/tests/KernelTouch.java')),
          'input_device': name, 'input_mapping_sha256': digest(a.out / 'input-mapping.txt'),
          'revision': subprocess.check_output(['git', 'rev-parse', 'HEAD'], text=True).strip(),
          'source_dirty': bool(subprocess.check_output(['git', 'status', '--porcelain'])),
          'checks': [], 'kernel_events': [],
          'procedure': 'Actual upstream TalkBack stays bound with DONT_SUPPRESS_ACCESSIBILITY_SERVICES. '
                       'The observer requests touchscreen points, the host writes Linux multitouch events '
                       'to the verified primary emulator device, and the observer verifies accessibility '
                       'focus and visible results. UiAutomation input injection is not used for gestures. '
                       'Query text uses the native editable node ACTION_SET_TEXT.',
          'limitations': 'Synthetic gestures on a rooted emulator, not a blind-user usability review or physical-phone test.'}
assert record['fingerprint'] == record['image']['fingerprint']
assert run('shell', 'settings', 'get', 'global', 'airplane_mode_on') == '1'
assert run('shell', 'settings', 'get', 'global', 'wifi_on') == '0'
run('shell', 'pm', 'clear', 'dev.inkthrum')
run('shell', 'cmd', 'package', 'set-home-activity', 'dev.inkthrum/.HomeActivity')
run('shell', 'am', 'start', '-W', '-n', 'dev.inkthrum/.HomeActivity')
process = None
tracking = 0


def kernel(events):
    command = '; '.join(f'sendevent {a.input_device} {kind} {code} {value}' for kind, code, value in events)
    run('shell', command, timeout=5)


try:
    process = subprocess.Popen(adb + ['shell', 'am', 'instrument', '-w', 'dev.inkthrum.tests/.TalkBackTests'],
                               stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    selector = selectors.DefaultSelector()
    selector.register(process.stdout, selectors.EVENT_READ)
    deadline = time.monotonic() + 180
    pending = b''
    request = {}
    with (a.out / 'instrumentation.txt').open('wb') as log:
        while True:
            remaining = deadline - time.monotonic()
            if remaining <= 0 or not selector.select(remaining):
                raise TimeoutError('TalkBack observer deadline')
            chunk = process.stdout.read1(4096)
            if not chunk:
                break
            log.write(chunk); log.flush(); pending += chunk
            while b'\n' in pending:
                line, pending = pending.split(b'\n', 1)
                match = re.fullmatch(rb'INSTRUMENTATION_STATUS: (gesture|gesture_ack)=(.*)\r?', line)
                if match:
                    request[match[1].decode()] = match[2].decode().strip()
                if not line.startswith(b'INSTRUMENTATION_STATUS_CODE:'):
                    continue
                if 'gesture' not in request:
                    continue
                ack = request['gesture_ack']
                assert re.fullmatch(r'/data/user/0/dev\.inkthrum\.tests/files/gesture-\d+', ack)
                points = json.loads(request['gesture'])
                request = {}
                assert 2 <= len(points) <= 100
                gesture = []
                for action, x, y, delay in points:
                    action = int(action)
                    assert action in (0, 1, 2) and 0 <= x < width and 0 <= y < height and 0 <= delay <= 1500
                    events = [(3, 47, 0)]
                    if action == 0:
                        tracking += 1
                        assert tracking < 100
                        events.append((3, 57, tracking))
                    if action == 1:
                        events.append((3, 57, -1))
                    else:
                        events += [(3, 53, round(x * 32767 / (width - 1))),
                                   (3, 54, round(y * 32767 / (height - 1))), (3, 58, 512)]
                    events.append((0, 0, 0))
                    gesture.append({'action': action, 'x': x, 'y': y, 'delay_ms': delay, 'events': events})
                started = time.monotonic()
                command = ('CLASSPATH=' + shlex.quote(test_path) + ' app_process /system/bin '
                           'dev.inkthrum.tests.KernelTouch ' + a.input_device + ' '
                           + shlex.quote(json.dumps(gesture, separators=(',', ':'))))
                timing = json.loads(run('shell', command, timeout=10))
                run('shell', 'touch', ack, timeout=5)
                assert len(timing['frame_times_ns']) == len(gesture)
                record['kernel_events'].append({'points': gesture, **timing,
                                               'host_dispatch_ms': (time.monotonic() - started) * 1000})
    selector.close()
    assert process.wait(timeout=10) == 0
    raw = (a.out / 'instrumentation.txt').read_text()
    match = re.search(r'INSTRUMENTATION_RESULT: checks=(.*)', raw)
    if match:
        record['checks'] = json.loads(match[1])
    assert 'failure=' not in raw and 'INSTRUMENTATION_CODE: -1' in raw, raw
    assert len(record['checks']) >= 15 and all(c['pass'] for c in record['checks'])
    record['completed'] = True
finally:
    if process is not None and process.poll() is None:
        process.terminate(); process.wait(timeout=10)
        run('shell', 'am', 'force-stop', 'dev.inkthrum.tests')
    kernel([(3, 47, 0), (3, 57, -1), (0, 0, 0)])
    record['accessibility_after'] = run('shell', 'dumpsys', 'accessibility')
    (a.out / 'results.json').write_text(json.dumps(record, indent=2) + '\n')
print('PASS', len(record['checks']), 'TalkBack checks')
