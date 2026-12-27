#!/usr/bin/env python3
"""Live opt-in weather and controlled transport failures on an owned emulator."""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess

p = argparse.ArgumentParser()
p.add_argument('--serial', required=True)
p.add_argument('--adb-port', required=True)
p.add_argument('--out', type=pathlib.Path, required=True)
p.add_argument('--apk', type=pathlib.Path, required=True)
p.add_argument('--tests', type=pathlib.Path, required=True)
a = p.parse_args()
def require(value, message):
    if not value:
        raise RuntimeError(message)
require(re.fullmatch(r'emulator-\d+', a.serial), 'Select an owned emulator')
a.out.mkdir(parents=True, exist_ok=True)
adb = ['adb', '-P', a.adb_port, '-s', a.serial]
def run(*words, binary=False, timeout=45):
    value = subprocess.check_output(adb + list(words), timeout=timeout)
    return value if binary else value.decode().strip()
def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()
require(run('shell', 'getprop', 'ro.kernel.qemu') == '1', 'Target must be an emulator')
for package, apk in [('dev.inkthrum', a.apk), ('dev.inkthrum.tests', a.tests)]:
    run('install', '--no-incremental', '-r', str(apk))
    installed = run('shell', 'pm', 'path', package)
    require(re.fullmatch(r'package:/data/app/[A-Za-z0-9_./=+~\-]+/base.apk', installed), 'Expected one installed APK')
    require(hashlib.sha256(run('exec-out', 'cat', installed.removeprefix('package:'), binary=True)).hexdigest() == digest(apk), 'Installed APK hash differs')
record = {'completed': False, 'api': run('shell','getprop','ro.build.version.sdk'),
          'fingerprint': run('shell','getprop','ro.build.fingerprint'),
          'size': run('shell','wm','size'), 'density': run('shell','wm','density'),
          'apk_sha256': digest(a.apk), 'tests_apk_sha256': digest(a.tests), 'apk_bytes': a.apk.stat().st_size,
          'source_base': subprocess.check_output(['git','rev-parse','HEAD']).decode().strip(),
          'source_sha256': {str(f):digest(f) for pattern in ('core/src/*.rs','bridge/src/*.rs','android/src/dev/inkthrum/*.java','android/tests/dev/inkthrum/tests/WeatherTests.java','android/AndroidManifest.xml','scripts/android-weather-ui.py') for f in pathlib.Path('.').glob(pattern)},
          'checks': [], 'limitations': 'Recorded emulator profile, synthetic GPS coordinates. One real HTTPS Open-Meteo fetch. Malformed/stale payloads enter the real Rust bridge directly; queued, active, paused and deadline transport cases use a blocking HTTPS connection fixture after the live fetch. No real-phone or physical-location claim.'}
def suite(restore=False):
    raw = run('shell','am','instrument','-w', *(['-e','restore','true'] if restore else []), 'dev.inkthrum.tests/.WeatherTests',timeout=300)
    (a.out/('restore.txt' if restore else 'instrumentation.txt')).write_text(raw)
    require('INSTRUMENTATION_CODE: -1' in raw and 'failure=' not in raw, raw)
    match = re.search(r'INSTRUMENTATION_RESULT: checks=(.*)', raw)
    require(match, 'Missing checks')
    checks = json.loads(match[1])
    require(len(checks) == (4 if restore else 22) and all(c.get('passed') is True for c in checks), 'Missing or failed checks')
    require(len({c['case'] for c in checks}) == len(checks), 'Duplicate checks')
    record['checks'] += checks
    if not restore:
        for field in ('live_celsius','live_fahrenheit'):
            match = re.search('INSTRUMENTATION_RESULT: '+field+r'=(.*)', raw)
            require(match and 'Open-Meteo' in match[1], 'Missing live temperature')
            record[field] = match[1]
try:
    run('shell','cmd','connectivity','airplane-mode','disable')
    run('shell','svc','wifi','enable')
    run('shell','svc','data','enable')
    run('shell','settings','put','secure','location_mode','3')
    run('shell','pm','clear','dev.inkthrum')
    suite()
    run('shell','am','force-stop','dev.inkthrum')
    run('shell','pm','revoke','dev.inkthrum','android.permission.ACCESS_FINE_LOCATION')
    run('shell','pm','revoke','dev.inkthrum','android.permission.ACCESS_COARSE_LOCATION')
    suite(True)
    record['completed'] = True
finally:
    (a.out/'results.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps({'completed':record['completed'], 'checks':len(record['checks']), 'live':record.get('live_celsius')}))
