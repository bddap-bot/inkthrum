#!/usr/bin/env python3
"""Fail closed until the complete published acceptance inventory has evidence."""
import json
import pathlib
import re

root = pathlib.Path(__file__).resolve().parent.parent
text = (root / "docs/FEATURES.md").read_text()
items = re.findall(r"^- \[([ xX])\] ([HPQ]\d+) ", text, re.M)
if len(items) != 45 or len({key for _, key in items}) != 45:
    raise SystemExit("Release refused: acceptance inventory is incomplete or duplicated")
pending = [key for checked, key in items if checked.lower() != "x"]
if pending:
    raise SystemExit("Release refused: unfinished acceptance items: " + ", ".join(pending))
evidence_path = root / "docs/release-evidence.json"
if not evidence_path.exists():
    raise SystemExit("Release refused: release evidence is missing")
evidence = json.loads(evidence_path.read_text())
for _, key in items:
    if not evidence.get(key, {}).get("artifact_url", "").startswith("https://"):
        raise SystemExit(f"Release refused: {key} has no published evidence artifact")
print("Every acceptance item has an evidence reference. Review evidence before tagging.")
