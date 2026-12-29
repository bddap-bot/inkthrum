#!/usr/bin/env python3
"""Emulator UI coverage for the handwriting-first home; not full release coverage."""
import argparse
import hashlib
import json
import pathlib
import re
import shutil
import subprocess
import time
import xml.etree.ElementTree as ET

parser = argparse.ArgumentParser()
parser.add_argument('--serial', required=True)
parser.add_argument('--adb-port', required=True, type=int)
parser.add_argument('--out', required=True, type=pathlib.Path)
parser.add_argument('--apk', required=True, type=pathlib.Path)
parser.add_argument('--tests', type=pathlib.Path, default=pathlib.Path('build/tests.apk'))
parser.add_argument('--build-revision', required=True)
args = parser.parse_args()
if not re.fullmatch(r'emulator-\d+', args.serial):
    raise SystemExit('Select an owned emulator explicitly')
args.out.mkdir(parents=True, exist_ok=True)
adb = [shutil.which('adb') or 'adb', '-P', str(args.adb_port), '-s', args.serial]

def run(*words, binary=False, timeout=45):
    output = subprocess.run(adb + list(words), check=True, capture_output=True, timeout=timeout).stdout
    return output if binary else output.decode()

if run('shell', 'getprop', 'ro.kernel.qemu').strip() != '1':
    raise SystemExit('Target must be an emulator')
apk_hash = hashlib.sha256(args.apk.read_bytes()).hexdigest()
run('install', '--no-incremental', '-r', str(args.apk))
run('install', '--no-incremental', '-r', str(args.tests))
installed_path = run('shell', 'pm', 'path', 'dev.inkthrum').strip()
if not re.fullmatch(r'package:/data/app/[A-Za-z0-9_./=+~\-]+/base.apk', installed_path):
    raise SystemExit('Expected one installed base APK for dev.inkthrum')
installed_hash = hashlib.sha256(run('exec-out', 'cat', installed_path.removeprefix('package:'), binary=True)).hexdigest()
if installed_hash != apk_hash:
    raise SystemExit('Installed APK does not match the supplied APK')
checks = []

def ui():
    # A newly started activity can briefly have no accessibility root. Retry
    # only malformed/missing dumps, never a failed application assertion.
    for attempt in range(3):
        run('shell', 'rm', '-f', '/sdcard/inkthrum-ui.xml')
        status = run('shell', 'uiautomator', 'dump', '/sdcard/inkthrum-ui.xml')
        (args.out / 'dump-status.txt').write_text(status)
        content = run('exec-out', 'cat', '/sdcard/inkthrum-ui.xml')
        (args.out / 'last-ui.xml').write_text(content)
        try:
            return ET.fromstring(content)
        except ET.ParseError:
            if attempt == 2:
                raise

def node(label, tree=None):
    for n in (tree if tree is not None else ui()).iter('node'):
        if label.casefold() in (n.get('text', '').casefold(), n.get('content-desc', '').casefold(), n.get('resource-id', '').casefold()):
            return n
    raise AssertionError('Missing: ' + label)

def bounds(n):
    return tuple(map(int, re.findall(r'\d+', n.attrib['bounds'])))

def tap(label):
    x1,y1,x2,y2 = bounds(node(label))
    run('shell','input','tap',str((x1+x2)//2),str((y1+y2)//2))
    if label in ('Type an app name', 'Edit'):
        assert any(n.get('class') == 'android.widget.EditText' and n.get('focused') == 'true'
                   for n in ui().iter('node')), 'Typing field must be focused before input'

def check(name, condition=True):
    assert condition, name
    checks.append({'case':name,'passed':True})

def wait_for_activity(package):
    targets = (package,) if isinstance(package, str) else package
    deadline = time.monotonic() + 15
    while time.monotonic() < deadline:
        try:
            state = run('shell', 'dumpsys', 'activity', 'activities', timeout=max(0.1, deadline-time.monotonic()))
        except subprocess.TimeoutExpired:
            return False
        (args.out / 'launch-activity.txt').write_text(state)
        if any(re.search(r'(?:mResumedActivity:|topResumedActivity=|ResumedActivity:).*' + re.escape(target) + r'(?=\s|})', state) for target in targets):
            return True
        time.sleep(0.3)
    return False

def shot(name):
    (args.out/name).write_bytes(run('exec-out','screencap','-p',binary=True))

def home():
    run('shell','input','keyevent','HOME')

def search(text):
    home(); tap('Type an app name')
    run('shell','input','text',text)
    run('shell','input','keyevent','BACK')
    run('shell','input','keyevent','ENTER')

def ink_bounds(tree=None):
    area=next(n for n in (tree if tree is not None else ui()).iter('node') if n.get('class') in ('android.widget.ListView','android.widget.GridView'))
    x1,y1,x2,y2=bounds(area)
    return x1+(x2-x1)//4, x2-(x2-x1)//4, y1+(y2-y1)//6, y2-(y2-y1)//6

def ink(points):
    vertices=':'.join(f'{x},{y}' for x,y in points)
    output=run('shell','am','instrument','-w','-e','points',vertices,'dev.inkthrum.tests/.InputDriver')
    assert 'INSTRUMENTATION_CODE: -1' in output and 'failure=' not in output, output
    time.sleep(0.7)

metadata = {
    'api':run('shell','getprop','ro.build.version.sdk').strip(),
    'fingerprint':run('shell','getprop','ro.build.fingerprint').strip(),
    'size':run('shell','wm','size').strip(),
    'density':run('shell','wm','density').strip(),
    'build_revision':args.build_revision,
    'harness_sha256':hashlib.sha256(pathlib.Path(__file__).read_bytes()).hexdigest(),
    'instrumentation_apk_sha256':hashlib.sha256(args.tests.read_bytes()).hexdigest(),
    'apk_sha256':apk_hash,
    'installed_apk_sha256':installed_hash,
}
completed = False
try:
    run('shell','pm','clear','dev.inkthrum')
    run('shell','cmd','package','set-home-activity','dev.inkthrum/.HomeActivity')
    run('shell','settings','put','system','accelerometer_rotation','0')
    run('shell','settings','put','system','user_rotation','0')
    run('shell','settings','put','secure','show_ime_with_hard_keyboard','1')
    metadata['show_ime_with_hard_keyboard'] = run('shell','settings','get','secure','show_ime_with_hard_keyboard').strip()
    run('shell','cmd','uimode','night','no')
    run('shell','am','start','-W','-n','dev.inkthrum/.HomeActivity')
    tree=ui()
    if any(n.get('text','').casefold()=='skip' for n in tree.iter('node')):
        tap('Skip'); tree=ui()
    node('Draw on the list to find an app',tree)
    check('home offers direct handwriting and compact navigation')
    check('home has no branding, Draw, Clear or Set home button', not any(n.get('text') in ('Inkthrum','Draw','Clear','Set home','Use ink') for n in tree.iter('node')))
    check('typing is initially secondary',not any(n.get('class')=='android.widget.EditText' for n in tree.iter('node')))
    shot('01-home.png')
    # The header's accessibility click-action label is not its XML content-desc.
    # Match its displayed time, not the separate app row named "Open Clock".
    clock_headers = [n for n in tree.iter('node')
                     if n.get('class') == 'android.widget.TextView'
                     and re.fullmatch(r'\d{1,2}:\d{2}(?:\s*[AP]M)?', n.get('text', ''))]
    assert len(clock_headers) == 1, 'Expected one clock header in the English emulator locale'
    x1, y1, x2, y2 = bounds(clock_headers[0])
    run('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))
    check('clock shortcut opens the system clock', wait_for_activity(('com.android.deskclock/.DeskClock', 'com.google.android.deskclock/com.android.deskclock.DeskClock')))
    home()
    tree = ui()
    node('Draw on the list to find an app', tree)
    # Exactly one MOVE must retain the L corner when the list yields touch ownership.
    left,right,top,bottom=ink_bounds(tree)
    ink([(left,top),(left,bottom),(right,bottom)])
    check('query displays recognized L', any(n.get('text','').casefold()=='l' and n.get('class')!='android.widget.Button' for n in ui().iter('node')))
    node('l'); check('L over home list commits without confirmation')
    shot('03-ink.png')
    left,right,top,bottom=ink_bounds()
    ink([(left,top),(left,(top+bottom)//2),(left+1,bottom)])
    tree = ui()
    if not any(n.get('text','')=='li' for n in tree.iter('node')):
        tap('Change last letter to I')
    node('li'); check('sequential ambiguous vertical letter appends and I correction works')
    check('handwritten query hides the resting writing prompt', not any(n.get('text','')=='Draw on the list to find an app' for n in ui().iter('node')))
    left,right,top,bottom=ink_bounds()
    ink([(right,(top+bottom)//2),((left+right)//2,(top+bottom)//2),(left,(top+bottom)//2)])
    tree=ui(); node('Open Clock',tree)
    check('leftward gesture erases last character and restores a matching app', any(n.get('text','').casefold()=='l' and n.get('class')!='android.widget.Button' for n in tree.iter('node')))
    left,right,top,bottom=ink_bounds()
    ink([(right,(top+bottom)//2),((left+right)//2,(top+bottom)//2),(left,(top+bottom)//2)])
    check('erasing final character restores useful rows',any(n.get('content-desc','').startswith('Open ') for n in ui().iter('node')))
    home(); tap('All apps'); node('All apps · alphabetical')
    check('drawer is available through one visible control')
    tree=ui(); area=next(n for n in tree.iter('node') if n.get('class') in ('android.widget.ListView','android.widget.GridView'))
    x1,y1,x2,y2=bounds(area)
    # Keep the drag inside content, away from Android's bottom Home gesture.
    margin=max(20,(y2-y1)//5)
    run('shell','input','swipe',str((x1+x2)//2),str(y2-margin),str((x1+x2)//2),str(y1+margin),'400')
    check('drawer swipe keeps alphabetical mode',node('All apps · alphabetical') is not None)
    run('shell','input','keyevent','BACK')
    node('Draw on the list to find an app')
    check('Back exits alphabetical drawer')
    search('settings'); node('Open Settings'); check('typed search finds Settings')
    shot('02-search.png'); tap('Home suggestions'); tree=ui()
    check('Home control clears an active search', not any(n.get('text')=='settings' for n in tree.iter('node')) and node('Draw on the list to find an app',tree) is not None)
    search('settings'); tap('Open Settings')
    check('row tap launches Settings activity', wait_for_activity(('com.android.settings/.Settings', 'com.android.settings/.homepage.SettingsHomepageActivity')))
    home(); node('Draw on the list to find an app'); check('Home returns to suggestions')
    search('clock'); tap('Type an app name')
    run('shell','input','text','---')
    tree=ui()
    edit=next(n for n in tree.iter('node') if n.get('class')=='android.widget.EditText')
    check('punctuation edit shows no stale Clock results', edit.get('text')=='---' and not any(n.get('content-desc')=='Open Clock' for n in tree.iter('node')))
    node('No matching apps. Try another name or Apps.',tree)
    check('unmatched typing shows guidance while editing')
    tap('Done'); tap('Edit')
    node('No matching apps. Try another name or Apps.')
    check('reopening an unmatched query preserves guidance')
    home(); run('shell','cmd','uimode','night','yes'); node('All apps'); shot('04-dark.png')
    check('dark mode preserves navigation')
    x1,y1,x2,y2=bounds(node('Hold to talk. Speak an app name and release.'))
    run('shell','input','swipe',str((x1+x2)//2),str((y1+y2)//2),str((x1+x2)//2),str((y1+y2)//2),'600')
    tap('com.android.permissioncontroller:id/permission_deny_button')
    check('microphone denial retains useful fallback', any('Microphone denied' in n.get('text','') for n in ui().iter('node')))
    search('clock'); node('Open Clock'); check('typing works after microphone denial')
    run('shell','settings','put','system','user_rotation','1')
    tree=ui()
    check('device actually rotates to landscape',tree.get('rotation')=='1')
    node('Open Clock',tree); check('rotation preserves query and result')
    tap('Type an app name'); tree=ui()
    node('Open Clock', tree)
    clock_bounds=bounds(node('Open Clock', tree))
    ime = run('shell','dumpsys','input_method')
    (args.out / 'landscape-input-method.txt').write_text(ime)
    regions = re.findall(r'touchableInsets=\d+ touchableRegion=SkRegion\(\((-?\d+),(-?\d+),(-?\d+),(-?\d+)\)\)', ime)
    keyboard_visible = 'mInputShown=true' in ime and any(
        int(right) > int(left) and int(bottom) > int(top)
        for left, top, right, bottom in regions)
    check('landscape typing leaves a selectable result with software keyboard visible', keyboard_visible and clock_bounds[3]-clock_bounds[1] >= 40)
    check('landscape keyboard does not open fullscreen extract editor', not any(n.get('resource-id')=='android:id/inputExtractEditText' for n in tree.iter('node')))
    shot('05-landscape-typing.png')
    tap('Open Clock')
    check('landscape result launches while keyboard is open',wait_for_activity(('com.android.deskclock/.DeskClock', 'com.google.android.deskclock/com.android.deskclock.DeskClock')))
    home(); tree=ui(); app_bounds=bounds(node('All apps',tree))
    scale=int(re.findall(r'\d+',metadata['density'])[-1])/160
    visible_rows=[n for n in tree.iter('node') if n.get('content-desc','').startswith('Open ')]
    check('landscape home keeps six suggestions and Apps tappable', len(visible_rows)==6 and all(bounds(n)[3]-bounds(n)[1] >= 48*scale for n in visible_rows) and app_bounds[3]-app_bounds[1] >= 48*scale and app_bounds[2]-app_bounds[0] >= 48*scale)
    shot('07-landscape-home.png')
    run('shell','settings','put','system','user_rotation','0')
    run('shell','am','force-stop','dev.inkthrum'); run('shell','am','start','-W','-n','dev.inkthrum/.HomeActivity')
    node('All apps'); check('force-stop relaunch remains usable')
    tap('Launcher settings')
    for attempt in range(6):
        tree=ui()
        if any(n.get('text','')=='Input guide' for n in tree.iter('node')): break
        area=next(n for n in tree.iter('node') if n.get('scrollable')=='true')
        x1,y1,x2,y2=bounds(area)
        run('shell','input','swipe',str((x1+x2)//2),str(y2-30),str((x1+x2)//2),str(y1+30),'300')
    tap('Input guide'); node('Find your next app'); check('input guide is reachable in settings')
    run('shell','input','keyevent','BACK'); home()
    completed = True
finally:
    (args.out/'results.json').write_text(json.dumps({'device':metadata,'completed':completed,'checks':checks},indent=2)+'\n')
print(json.dumps({'checks_passed':len(checks),'device':metadata}))
