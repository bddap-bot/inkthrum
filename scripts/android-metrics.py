#!/usr/bin/env python3
"""Capture raw emulator metrics; first-frame timing is not input-latency proof."""
import argparse
import csv
import json
import pathlib
import re
import shutil
import statistics
import subprocess
import time

p = argparse.ArgumentParser()
p.add_argument("--serial", required=True)
p.add_argument("--adb-port", type=int, required=True)
p.add_argument("--out", type=pathlib.Path, required=True)
a = p.parse_args()
if not a.serial.startswith("emulator-"):
    raise SystemExit("Metrics require an explicitly selected emulator")
adb = [shutil.which("adb") or "adb", "-P", str(a.adb_port), "-s", a.serial]
def run(*words):
    return subprocess.run(adb + list(words), check=True, capture_output=True, text=True, timeout=45).stdout
if run("shell", "getprop", "ro.kernel.qemu").strip() != "1":
    raise SystemExit("Target is not an emulator")
a.out.mkdir(parents=True, exist_ok=True)
metadata = {"api": run("shell", "getprop", "ro.build.version.sdk").strip(), "size": run("shell", "wm", "size").strip(), "density": run("shell", "wm", "density").strip(), "fingerprint": run("shell", "getprop", "ro.build.fingerprint").strip()}
# A default Home can be restarted automatically after force-stop. Select the
# disposable emulator's stock Home while measuring, then restore Inkthrum.
homes = run("shell", "cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.MAIN", "-c", "android.intent.category.HOME")
stock = next((s.strip() for s in homes.splitlines() if "/" in s and not s.strip().startswith("dev.inkthrum/")), None)
if not stock:
    raise SystemExit("No stock Home found; refusing potentially warm startup samples")
run("shell", "cmd", "package", "set-home-activity", stock)
samples = []
try:
    for i in range(10):
        run("shell", "am", "force-stop", "dev.inkthrum")
        output = run("shell", "am", "start", "-W", "-n", "dev.inkthrum/.HomeActivity")
        (a.out / f"cold-{i:02}.txt").write_text(output)
        if "LaunchState: COLD" not in output:
            raise RuntimeError("Startup sample was not COLD")
        samples.append(int(re.search(r"TotalTime: (\d+)", output).group(1)))
    time.sleep(10)
    memory = run("shell", "dumpsys", "meminfo", "dev.inkthrum")
    (a.out / "memory.txt").write_text(memory)
finally:
    run("shell", "cmd", "package", "set-home-activity", "dev.inkthrum/.HomeActivity")

summary = {"profile": metadata, "cold_first_frame_ms": samples, "cold_first_frame_median_ms": statistics.median(samples), "cold_first_frame_p95_ms": sorted(samples)[-1], "cold_start_to_interactive_ms": None, "timing_note": "am start -W TotalTime: cold first-frame proxy; not a direct interactive latency measurement. p95 uses nearest rank over ten samples."}
match = re.search(r"TOTAL PSS:\s*(\d+)", memory) or re.search(r"^\s*TOTAL\s+(\d+)", memory, re.M)
summary["idle_pss_kib"] = int(match.group(1)) if match else None
(a.out / "summary.json").write_text(json.dumps(summary, indent=2) + "\n")
print(json.dumps(summary))
