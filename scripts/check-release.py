#!/usr/bin/env python3
"""Check final or candidate readiness against the recorded acceptance inventory."""
import argparse
import json
import pathlib
import re

EXPECTED = {f"{group}{n:02}" for group, count in (("H", 21), ("P", 8), ("Q", 16))
            for n in range(1, count + 1)}
# Q15's complete proof index also depends on the published-candidate checks.
CANDIDATE_PENDING = {"H03", "P06", "P07", "Q09", "Q11", "Q14", "Q15"}
TAG = re.compile(r"v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-rc\.[1-9][0-9]*)?")


def check(root, tag):
    """Return whether this is a candidate; raise ValueError on missing evidence."""
    match = TAG.fullmatch(tag)
    if not match:
        raise ValueError("tag must be vX.Y.Z or vX.Y.Z-rc.N (N starts at 1)")
    candidate = match[4] is not None
    items = re.findall(r"^- \[([ xX])\] ([HPQ]\d+) ",
                       (root / "docs/FEATURES.md").read_text(), re.M)
    cuts = re.findall(r"^- CUT ([HPQ]\d+) (.+)$",
                      (root / "docs/FEATURES.md").read_text(), re.M)
    for key, reason in cuts:
        name, separator, decision = reason.partition("Decision:")
        if key not in {"H03", "Q09"} or not separator or not name.strip() or not decision.strip():
            raise ValueError(f"{key} cut needs an authorized Decision")
    accounted = [key for _, key in items] + [key for key, _ in cuts]
    if len(accounted) != len(EXPECTED) or set(accounted) != EXPECTED:
        raise ValueError("acceptance inventory is incomplete or duplicated")
    pending = {key for checked, key in items if checked.lower() != "x"}
    blocked = pending - (CANDIDATE_PENDING if candidate else set())
    if blocked:
        raise ValueError("unfinished acceptance items: " + ", ".join(sorted(blocked)))
    evidence_path = root / "docs/release-evidence.json"
    if not evidence_path.exists():
        raise ValueError("release evidence is missing")
    evidence = json.loads(evidence_path.read_text())
    if not isinstance(evidence, dict):
        raise ValueError("release evidence must map acceptance IDs to artifacts")
    for key in sorted(EXPECTED - pending):
        entry = evidence.get(key)
        url = entry.get("artifact_url") if isinstance(entry, dict) else None
        if not isinstance(url, str) or not re.match(r"https://[^/\s]+/\S+\Z", url):
            raise ValueError(f"{key} has no published evidence artifact")
    return candidate


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tag", required=True)
    args = parser.parse_args()
    try:
        candidate = check(pathlib.Path(__file__).resolve().parent.parent, args.tag)
    except (ValueError, OSError) as error:
        raise SystemExit("Release refused: " + str(error)) from error
    if candidate:
        print("Candidate ready: publish as pre-release; publication checks remain required for the final tag.")
    else:
        print("Final release ready: every acceptance item is checked or an authorized cut with published evidence.")


if __name__ == "__main__":
    main()
