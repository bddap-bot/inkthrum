#!/usr/bin/env python3
"""Stale calendar actions after an oversized real provider refresh."""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess

p = argparse.ArgumentParser()
p.add_argument('--serial', required=True)
p.add_argument('--adb-port', required=True)
p.add_argument('--apk', type=pathlib.Path, required=True)
p.add_argument('--out', type=pathlib.Path, required=True)
a = p.parse_args()
assert re.fullmatch(r'emulator-\d+', a.serial)
a.out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]

def run(*args, binary=False, timeout=60):
    raw = subprocess.check_output(adb + list(args), timeout=timeout)
    return raw if binary else raw.decode().strip()

def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

assert run('shell', 'getprop', 'ro.kernel.qemu') == '1'
for package, apk in [('dev.inkthrum', a.apk), ('dev.inkthrum.tests', pathlib.Path('build/tests.apk'))]:
    run('install', '-r', str(apk), timeout=120)
    installed = run('shell', 'pm', 'path', package).removeprefix('package:')
    assert hashlib.sha256(run('exec-out', 'cat', installed, binary=True)).hexdigest() == digest(apk)
record = {
    'completed': False,
    'api': run('shell', 'getprop', 'ro.build.version.sdk'),
    'fingerprint': run('shell', 'getprop', 'ro.build.fingerprint'),
    'size': run('shell', 'wm', 'size'),
    'density': run('shell', 'wm', 'density'),
    'apk_sha256': digest(a.apk), 'apk_bytes': a.apk.stat().st_size,
    'instrumentation_apk_sha256': digest(pathlib.Path('build/tests.apk')),
    'harness_sha256': digest(pathlib.Path(__file__)),
    'source_base': subprocess.check_output(['git', 'rev-parse', 'HEAD']).decode().strip(),
    'source_sha256': {str(f): digest(f) for pattern in (
        'core/src/*.rs', 'bridge/src/*.rs', 'android/src/dev/inkthrum/*.java',
        'android/tests/dev/inkthrum/tests/*.java', 'android/tests/AndroidManifest.xml')
        for f in pathlib.Path('.').glob(pattern)},
    'checks': [],
    'limitations': 'API 30 emulator phone only. Synthetic events in a dedicated local calendar; only that calendar is deleted. Provider changes and the visible header click execute in one UI callback, keeping observer notifications queued. External calendar intents intercepted. No real-phone coverage.'}
suite_passed = False
try:
    run('shell', 'cmd', 'package', 'set-home-activity', 'dev.inkthrum/.HomeActivity')
    run('shell', 'pm', 'clear', 'dev.inkthrum')
    raw = run('shell', 'am', 'instrument', '-w', 'dev.inkthrum.tests/.CalendarBoundsTests', timeout=600)
    (a.out / 'instrumentation.txt').write_text(raw + '\n')
    for key in ('provider_request_bytes', 'provider_rows', 'stale_intent', 'action_after_rejection', 'fixture_cleanup_verified', 'failure', 'cleanup_failure'):
        match = re.search(r'^INSTRUMENTATION_RESULT: ' + key + r'=(.*)$', raw, re.M)
        if match:
            record[key] = match[1]
    match = re.search(r'^INSTRUMENTATION_RESULT: checks=(.*)$', raw, re.M)
    if match:
        record['checks'] = json.loads(match[1])
    assert 'INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw, raw
    source = pathlib.Path('android/tests/dev/inkthrum/tests/CalendarBoundsTests.java').read_text()
    expected = re.findall(r'check\("(H14 [^"]+)"', source)
    assert len(expected) == 11 and [c['case'] for c in record['checks']] == expected
    assert all(c['passed'] for c in record['checks'])
    assert record['fixture_cleanup_verified'] == 'true'
    suite_passed = True
finally:
    try:
        cleanup = run('shell', 'am', 'instrument', '-w', '-e', 'cleanup', 'true', 'dev.inkthrum.tests/.CalendarBoundsTests', timeout=120)
        (a.out / 'cleanup.txt').write_text(cleanup + '\n')
        record['independent_cleanup_verified'] = 'INSTRUMENTATION_CODE: -1' in cleanup and 'fixture_cleanup_verified=true' in cleanup and 'failure=' not in cleanup
        assert record['independent_cleanup_verified'], cleanup
        record['completed'] = suite_passed
    finally:
        (a.out / 'results.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps(record['checks']))
