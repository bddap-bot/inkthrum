#!/usr/bin/env python3
"""Small development smoke suite. Does not certify the full feature checklist."""
import argparse
import json
import pathlib
import re
import shutil
import subprocess
import time
import xml.etree.ElementTree as ET

parser = argparse.ArgumentParser()
parser.add_argument("--serial", required=True)
parser.add_argument("--adb-port", required=True, type=int)
parser.add_argument("--out", required=True, type=pathlib.Path)
parser.add_argument("--record", action="store_true")
args = parser.parse_args()
if not args.serial.startswith("emulator-"):
    raise SystemExit("This suite only accepts an explicitly selected emulator")
args.out.mkdir(parents=True, exist_ok=True)
adb = [shutil.which("adb") or "adb", "-P", str(args.adb_port), "-s", args.serial]

def run(*words, binary=False, timeout=30):
    result = subprocess.run(adb + list(words), check=True, capture_output=True, timeout=timeout)
    return result.stdout if binary else result.stdout.decode()

if run("shell", "getprop", "ro.kernel.qemu").strip() != "1":
    raise SystemExit("Selected target is not an emulator")

results = []
recorder = None

def ui():
    run("shell", "uiautomator", "dump", "/sdcard/inkthrum-window.xml")
    return ET.fromstring(run("exec-out", "cat", "/sdcard/inkthrum-window.xml"))

def node(label):
    tree = ui()
    for item in tree.iter("node"):
        if label.casefold() in (item.get("text", "").casefold(), item.get("content-desc", "").casefold()):
            return item
    raise AssertionError(f"Missing UI control: {label}; visible texts: {[n.get('text') for n in tree.iter('node')]}")

def bounds(item):
    return tuple(map(int, re.findall(r"\d+", item.get("bounds", ""))))

def tap(label):
    x1, y1, x2, y2 = bounds(node(label))
    run("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))

def check(label):
    node(label)
    results.append({"case": label, "passed": True})

def shot(name):
    (args.out / name).write_bytes(run("exec-out", "screencap", "-p", binary=True))

def search(query):
    tap("Clear")
    tap("Find an app")
    run("shell", "input", "text", query)
    run("shell", "input", "keyevent", "BACK")

try:
    run("shell", "pm", "clear", "dev.inkthrum")
    run("shell", "cmd", "uimode", "night", "no")
    run("shell", "settings", "put", "system", "user_rotation", "0")
    run("shell", "am", "start", "-W", "-n", "dev.inkthrum/.HomeActivity")
    if args.record:
        recorder = subprocess.Popen(adb + ["shell", "screenrecord", "--bit-rate", "1500000", "--time-limit", "180", "/sdcard/inkthrum-demo.mp4"], stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
    check("Inkthrum")
    check("For this moment · learns as you launch")
    shot("01-home.png")
    tap("All apps")
    check("All apps · alphabetical")
    tap("Find an app")
    run("shell", "input", "text", "settings")
    tap("Draw")
    area = node("Handwriting area. Draw a letter then tap Use ink. Typing is available above.")
    x1, y1, x2, y2 = bounds(area)
    assert y2 - y1 > 300, "Keyboard obscures drawing area after typing"
    results.append({"case": "typing to Draw dismisses keyboard and exposes canvas", "passed": True})
    tap("All apps")
    assert node("Find an app").get("text", "") in ("", "Find an app"), "All apps retains stale query text"
    check("All apps · alphabetical")
    results.append({"case": "All apps clears the previous search query", "passed": True})
    search("settings")
    check("Open Settings")
    shot("02-search.png")
    tap("Open Settings")
    top = run("shell", "dumpsys", "activity", "activities")
    assert re.search(r"mResumedActivity:.*com\.android\.settings", top), "Settings did not launch"
    results.append({"case": "launch exact Settings activity", "passed": True})
    run("shell", "cmd", "package", "set-home-activity", "dev.inkthrum/.HomeActivity")
    run("shell", "input", "keyevent", "HOME")
    check("Inkthrum")
    search("zzzzzzzz")
    check("No matching apps. Try another name or All apps.")
    tap("Clear")
    tap("Draw")
    area = node("Handwriting area. Draw a letter then tap Use ink. Typing is available above.")
    x1, y1, x2, y2 = bounds(area)
    left, top = x1 + (x2-x1)//4, y1 + (y2-y1)//6
    right, bottom = x2 - (x2-x1)//4, y2 - (y2-y1)//6
    # A single continuous L, injected through the emulator's touchscreen.
    command = f"input touchscreen motionevent DOWN {left} {top}; input touchscreen motionevent MOVE {left} {bottom}; input touchscreen motionevent UP {right} {bottom}"
    run("shell", command)
    tap("Use ink")
    check("L")
    shot("03-ink.png")
    tap("L")
    check("Find an app")
    tap("Clear")
    run("shell", "cmd", "uimode", "night", "yes")
    check("Inkthrum")
    shot("04-dark.png")
    # Permission request is exercised without opening a microphone.
    talk = node("Hold to talk. Speak an app name and release.")
    x1, y1, x2, y2 = bounds(talk)
    x, y = (x1+x2)//2, (y1+y2)//2
    run("shell", "input", "swipe", str(x), str(y), str(x), str(y), "600")
    tap("Deny")
    assert any("Microphone denied. Typing and drawing still work." in n.get("text", "") for n in ui().iter("node")), "Microphone denial prompt was lost"
    results.append({"case": "microphone denial leaves a visible prompt", "passed": True})
    search("clock")
    check("Open Clock")
    run("shell", "am", "force-stop", "dev.inkthrum")
    run("shell", "am", "start", "-W", "-n", "dev.inkthrum/.HomeActivity")
    check("Inkthrum")
    run("shell", "settings", "put", "system", "accelerometer_rotation", "0")
    run("shell", "settings", "put", "system", "user_rotation", "1")
    check("Inkthrum")
    check("All apps")
    run("shell", "settings", "put", "system", "user_rotation", "0")
    run("shell", "cmd", "uimode", "night", "no")
finally:
    (args.out / "smoke-results.json").write_text(json.dumps(results, indent=2) + "\n")
    if recorder:
        recorder.wait(timeout=190)
        if recorder.returncode != 0:
            raise RuntimeError(recorder.stderr.read().decode())
        run("pull", "/sdcard/inkthrum-demo.mp4", str(args.out / "demo.mp4"))
print(json.dumps({"checks_passed": len(results), "serial": args.serial}))
