#!/usr/bin/env python3
"""Real picker/configuration results after killing an owned emulator's launcher process."""
import argparse
import hashlib
import json
import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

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

def sha(path):
    return hashlib.sha256(pathlib.Path(path).read_bytes()).hexdigest()

assert run('shell', 'getprop', 'ro.kernel.qemu') == '1'
assert run('shell', 'id', '-u') == '0', 'Use adb root on the disposable emulator'
for package, apk in [('dev.inkthrum', a.apk), ('dev.inkthrum.tests', pathlib.Path('build/tests.apk'))]:
    run('install', '--no-incremental', '-r', str(apk), timeout=120)
    installed = run('shell', 'pm', 'path', package).removeprefix('package:')
    assert hashlib.sha256(run('exec-out', 'cat', installed, binary=True)).hexdigest() == sha(apk)
original_home = run('shell', 'cmd', 'package', 'resolve-activity', '--brief', '-a', 'android.intent.action.MAIN', '-c', 'android.intent.category.HOME').splitlines()[-1]
assert re.fullmatch(r'[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+', original_home)
record = {
    'completed': False, 'checks': [], 'phases': {},
    'api': run('shell', 'getprop', 'ro.build.version.sdk'),
    'fingerprint': run('shell', 'getprop', 'ro.build.fingerprint'),
    'size': run('shell', 'wm', 'size'), 'density': run('shell', 'wm', 'density'),
    'apk_sha256': sha(a.apk), 'apk_bytes': a.apk.stat().st_size,
    'instrumentation_apk_sha256': sha('build/tests.apk'), 'harness_sha256': sha(__file__),
    'source_base': subprocess.check_output(['git', 'rev-parse', 'HEAD']).decode().strip(),
    'source_sha256': {str(f): sha(f) for pattern in ('core/src/*.rs', 'bridge/src/*.rs', 'android/src/dev/inkthrum/*.java', 'android/tests/dev/inkthrum/tests/*.java', 'android/tests/AndroidManifest.xml') for f in pathlib.Path('.').glob(pattern)},
    'limitations': 'Recorded rooted emulator profile only. Actual system picker, synthetic provider configuration and RemoteViews. SIGKILL targets only the background launcher process, without force-stopping its task; no simulated low-memory pressure. The picker case first covers its translucent window with an opaque fixture so Android saves the stopped launcher. Direct SIGKILL of the still-visible unsaved launcher was observed to lose the Activity and is not fixed by saved-state restoration. Personal provider only; managed-provider configuration has a separate suite.'}
phase = 'setup'
sequence = 0

def check(name, condition):
    assert condition, phase + ': ' + name
    record['checks'].append({'case': 'H12 ' + phase + ': ' + name, 'passed': True})

def ui():
    global sequence
    sequence += 1
    target = '/sdcard/inkthrum-pending-widget.xml'
    run('shell', 'rm', '-f', target)
    output = run('shell', 'uiautomator', 'dump', target)
    (a.out / f'{phase}-{sequence}-dump.txt').write_text(output + '\n')
    if 'UI hierchary dumped to:' not in output:
        return None
    text = run('exec-out', 'cat', target)
    (a.out / f'{phase}-{sequence}.xml').write_text(text)
    return ET.fromstring(text)

def find(root, label):
    if root is None:
        return None
    for node in root.iter('node'):
        if label.casefold() not in (node.get('text', '').casefold(), node.get('content-desc', '').casefold()) or node.get('enabled') != 'true':
            continue
        bounds = list(map(int, re.findall(r'\d+', node.get('bounds', ''))))
        if len(bounds) == 4 and bounds[2] > bounds[0] and bounds[3] > bounds[1]:
            return node
    return None

def wait(label, seconds=25):
    end = time.monotonic() + seconds
    while True:
        node = find(ui(), label)
        if node is not None:
            return node
        assert time.monotonic() < end, 'Missing visible ' + label
        time.sleep(.2)

def tap_node(node):
    left, top, right, bottom = map(int, re.findall(r'\d+', node.get('bounds')))
    run('shell', 'input', 'tap', str((left + right) // 2), str((top + bottom) // 2))

def tap(label):
    tap_node(wait(label))

def configure():
    tap('Inkthrum widget')
    end = time.monotonic() + 25
    while True:
        tree = ui()
        if find(tree, 'Save widget') is not None:
            return
        for label in ['Create', 'Allow']:
            node = find(tree, label)
            if node is not None:
                tap_node(node)
                break
        assert time.monotonic() < end, 'Configuration did not open'
        time.sleep(.2)

def preferences(label):
    raw = run('exec-out', 'cat', '/data/user/0/dev.inkthrum/files/state.json', binary=True)
    (a.out / f'{phase}-{label}-preferences.json').write_bytes(raw)
    return json.loads(raw)['preferences'], raw

def bindings(label):
    text = run('shell', 'dumpsys', 'appwidget')
    (a.out / f'{phase}-{label}-bindings.txt').write_text(text)
    section = text.split('Widgets:\n', 1)[1].split('Hosts:\n', 1)[0]
    entries = re.findall(r'\[\d+\] id=(\d+)\n(.*?)(?=\n  \[\d+\]|\Z)', section, re.S)
    return {int(widget): detail for widget, detail in entries if re.search(r'host=HostId\{user:0, app:\d+, hostId:18766, pkg:dev\.inkthrum\}', detail)}

def kill_host(expected_component):
    deadline = time.monotonic() + 10
    while True:
        activity = run('shell', 'dumpsys', 'activity', 'activities')
        histories = re.split(r'\n\s*\* Hist #\d+: ', activity)[1:]
        home = [part.split('windows=', 1)[0] for part in histories if re.search(r'\bu0 dev\.inkthrum/\.HomeActivity ', part.splitlines()[0])]
        saved = len(home) == 1 and 'mHaveState=true mIcicle=Bundle[' in home[0] and 'state=STOPPED stopped=true' in home[0]
        if saved or time.monotonic() >= deadline:
            break
        time.sleep(.1)
    (a.out / f'{phase}-before-activity.txt').write_text(activity)
    check('launcher is stopped with framework-saved state', saved)
    if phase == 'picker-save':
        assert record['phases'][phase]['picker_result_to'] in activity, 'Picker result chain changed'

    check('external Activity is foreground before host death', bool(re.search(r'(?:mResumedActivity:|topResumedActivity=)[^\n]*u0 ' + expected_component, activity)))
    pid = run('shell', 'pidof', 'dev.inkthrum')
    assert re.fullmatch(r'\d+', pid)
    record['phases'][phase]['pid_before'] = pid
    run('shell', 'kill', '-9', pid)
    return pid

suite_passed = False
try:
    run('shell', 'cmd', 'package', 'set-home-activity', 'dev.inkthrum/.HomeActivity')
    for phase, stage, accepted in [('configuration-save', 'configuration', True), ('configuration-cancel', 'configuration', False), ('picker-save', 'picker', True)]:
        record['phases'][phase] = {}
        run('shell', 'am', 'force-stop', 'dev.inkthrum.tests')
        run('shell', 'pm', 'clear', 'dev.inkthrum')
        run('shell', 'am', 'start', '-W', '-n', 'dev.inkthrum/.HomeActivity')
        tap('Skip'); tap('Widgets'); tap('Add widget'); wait('Inkthrum widget')
        if stage == 'configuration':
            configure()
        own = bindings('before')
        check('exactly one pending Android host binding exists', len(own) == 1)
        widget = next(iter(own))
        record['phases'][phase]['widget_id'] = widget
        before, saved = preferences('before')
        check('pending widget is absent from confirmed preferences', before['widgets'] == [])
        if stage == 'configuration':
            check('binding belongs to the selected personal provider', 'cmp:ComponentInfo{dev.inkthrum.tests/dev.inkthrum.tests.WidgetFixture}' in own[widget])
        if stage == 'picker':
            picker = run('shell', 'dumpsys', 'activity', 'activities')
            (a.out / f'{phase}-before-cover-activity.txt').write_text(picker)
            chain = re.search(r'resultTo=ActivityRecord\{[^\n]* u0 dev\.inkthrum/\.HomeActivity [^\n]*\} resultWho=null resultCode=10', picker)
            assert chain, 'Picker has no result recipient'
            record['phases'][phase]['picker_result_to'] = chain[0]
            run('shell', 'am', 'start', '-W', '-n', 'dev.inkthrum.tests/.FixtureActivity')
            wait('Test Orbit launched')
        component = r'dev\.inkthrum\.tests/\.WidgetConfig' if stage == 'configuration' else r'dev\.inkthrum\.tests/\.FixtureActivity'
        pid = kill_host(component)
        wait('Save widget' if stage == 'configuration' else 'Test Orbit launched')
        if stage == 'picker':
            run('shell', 'input', 'keyevent', 'BACK')
            wait('Inkthrum widget')
        check('external choice remains usable after host death', preferences('after-kill')[1] == saved)
        if stage == 'picker':
            configure()
        tap('Save widget' if accepted else 'Cancel widget')
        wait('Add widget')
        after_pid = run('shell', 'pidof', 'dev.inkthrum')
        record['phases'][phase]['pid_after'] = after_pid
        check('result returns to a different launcher process', bool(re.fullmatch(r'\d+', after_pid)) and after_pid != pid)
        after, _ = preferences('result')
        remaining = bindings('result')
        if accepted:
            check('Save commits the original widget identity exactly once', len(after['widgets']) == 1 and after['widgets'][0]['id'] == widget and set(remaining) == {widget})
            node = wait('Saved widget ' + str(widget))
            check('saved provider RemoteViews are visible', node.get('text') == 'Configured widget ' + str(widget))
            tap('Manage widget 1'); tap('Remove')
            wait('No widgets yet. Choose Add widget.')
            check('removal clears saved identity and host binding', preferences('removed')[0]['widgets'] == [] and not bindings('removed'))
        else:
            check('Cancel leaves no preference or Android host binding', after['widgets'] == [] and not remaining)
            wait('No widgets yet. Choose Add widget.')
            check('canceled flow returns to the empty widget page', True)
    assert len(record['checks']) == 28 and all(c['passed'] for c in record['checks'])
    suite_passed = True
finally:
    try:
        run('shell', 'am', 'force-stop', 'dev.inkthrum.tests')
        run('shell', 'pm', 'clear', 'dev.inkthrum')
        run('shell', 'am', 'start', '-W', '-n', 'dev.inkthrum/.HomeActivity')
        wait('Skip')
        record['cleanup_verified'] = not bindings('cleanup')
        assert record['cleanup_verified']
        run('shell', 'cmd', 'package', 'set-home-activity', original_home)
        record['completed'] = suite_passed
    finally:
        (a.out / 'results.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps(record['checks']))
