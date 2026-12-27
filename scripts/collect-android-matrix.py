#!/usr/bin/env python3
"""Validate and collect completed suites from one or more matrix invocations."""
import argparse
import hashlib
import json
import pathlib

p = argparse.ArgumentParser()
p.add_argument('--out', type=pathlib.Path, required=True)
p.add_argument('parts', type=pathlib.Path, nargs='+')
a = p.parse_args()
counts = dict(breadth=22, preferences=43, context=14, contacts=10, calendar=8,
              media=10, appearance=14, widgets=11, weather=28, clock=3,
              home=31, handwriting=124, speech=20, profiles=14)
identity = ('api', 'fingerprint', 'size', 'density', 'apk_sha256', 'profile', 'image', 'app_source_sha256')
result = None
for part in a.parts:
    master = json.loads((part / 'matrix.json').read_text())
    metadata = {key: master[key] for key in identity}
    if result is None:
        result = dict(metadata, completed=False, suites={})
    assert metadata == {key: result[key] for key in identity}, 'Different device or application'
    for name, entry in master['suites'].items():
        assert name in counts and name not in result['suites'], 'Unknown or duplicate suite'
        path = part / name / 'results.json'
        assert entry['path'] == f'{name}/results.json', 'Unexpected result path'
        raw = path.read_bytes()
        assert hashlib.sha256(raw).hexdigest() == entry['sha256'], 'Result changed since run'
        suite = json.loads(raw)
        assert suite['completed'] is True, 'Incomplete suite'
        checks = suite['checks']
        assert len(checks) == entry['checks'] == counts[name], 'Missing checks'
        assert len({check['case'] for check in checks}) == counts[name], 'Duplicate checks'
        assert all(check['passed'] is True for check in checks), 'Failed check'
        device = suite.get('device', suite)
        for key in identity[:5]:
            if key in device:
                assert device[key] == master[key], f'Different suite metadata: {key}'
        for key in ('instrumentation_apk_sha256', 'tests_apk_sha256', 'tests_sha256'):
            if key in device:
                assert device[key] == master['tests_sha256'], 'Different test APK'
        result['suites'][name] = dict(
            checks=entry['checks'], result_sha256=entry['sha256'],
            tests_sha256=master['tests_sha256'],
            source_revision=master['source_revision'],
            source_dirty=master['source_dirty'],
            matrix_harness_sha256=master['harness_sha256'], result=suite)
assert result is not None and set(result['suites']) == set(counts), 'Incomplete feature matrix'
result['completed'] = True
result['check_count'] = sum(counts.values())
result['scope'] = (
    'All fourteen feature suites on this emulator profile. Completed suites may come '
    'from separate invocations after test-only repairs; each retains its test APK, '
    'source revision and original result digest. Failed attempts are excluded and '
    'remain in raw run artifacts. This does not establish held-out writer accuracy, '
    'whole-product accessibility, visual approval, real-phone behavior or release readiness.')
a.out.parent.mkdir(parents=True, exist_ok=True)
a.out.write_text(json.dumps(result, indent=2) + '\n')
print(json.dumps(dict(completed=True, suites=len(counts), checks=result['check_count'])))
