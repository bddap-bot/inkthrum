#!/usr/bin/env python3
"""Summarize dumpsys gfxinfo framestats captured around a documented UI flow."""
import csv
import json
import math
import pathlib
import sys

samples = []
header = None
for line in pathlib.Path(sys.argv[1]).read_text().splitlines():
    if line.startswith("Flags,IntendedVsync,"):
        header = next(csv.reader([line]))
    elif header and line and line[0].isdigit() and "," in line:
        row = dict(zip(header, next(csv.reader([line]))))
        if row.get("Flags") != "0":
            continue
        start, end = int(row["IntendedVsync"]), int(row["FrameCompleted"])
        if 0 < start < end < 2**63 - 1:
            samples.append((end-start)/1e6)
if not samples:
    raise SystemExit("No completed frame samples; no performance claim is possible")
samples.sort()
def percentile(q):
    return samples[max(0, math.ceil(q*len(samples))-1)]
print(json.dumps({"frames": len(samples), "p50_ms": percentile(.5), "p95_ms": percentile(.95), "p99_ms": percentile(.99), "over_60hz_budget": sum(x > 1000/60 for x in samples), "metric": "FrameCompleted minus IntendedVsync; emulator wall-clock frame duration, not GPU execution time"}, indent=2))
