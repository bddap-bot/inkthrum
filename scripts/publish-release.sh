#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${GITHUB_REF_NAME:?Release tag is required}"
python3 scripts/check-release.py --tag "$GITHUB_REF_NAME"
flags=()
notes='Signed Android APK. The recognizer ships unadapted: on 20 held-out writers, two-letter retrieval loses 4.0 percentage points and three-letter retrieval loses 1.2 versus perfect letters. Adaptation on 30 confirmed letters reached 3.3 points after two and is not shipped. Frame CPU cost is a named cut and remains unmeasured by an accepted method: the calibration harness failed its burn-overshoot guard. A numerical comparison within 20% does not override the failed record. Real-phone frame timing remains unmeasured. Phone design is accepted; tablet layout is a known gap. On an emulator short of memory, Android twice reported Inkthrum not responding; a comparison with the stock launcher found no app fault (issue #10). One-word spoken queries sometimes find nothing on an emulator (issue #11). Nothing has been checked on a real phone. See the README for installation and evidence.'
case "$GITHUB_REF_NAME" in
  *-rc.*)
    flags=(--prerelease --latest=false)
    notes='Signed release candidate for published-APK validation. On 20 held-out writers, unadapted handwriting loses 4.0 percentage points after two letters and 1.2 after three versus perfect letters. Adaptation on 30 letters reached a 3.3-point two-letter loss and is not shipped. Frame CPU cost is a named cut and remains unmeasured by an accepted method: the calibration harness failed its burn-overshoot guard. A numerical comparison within 20% does not override the failed record. Real-phone frame timing remains unmeasured. Tablet layout is unfinished. On an emulator short of memory, Android twice reported Inkthrum not responding; a comparison with the stock launcher found no app fault (issue #10). One-word spoken queries sometimes find nothing on an emulator (issue #11). Nothing has been checked on a real phone. See the README for installation and evidence.'
    ;;
esac
gh release create "$GITHUB_REF_NAME" build/inkthrum.apk build/inkthrum.apk.sha256 \
  --verify-tag --title "Inkthrum $GITHUB_REF_NAME" --notes "$notes" "${flags[@]}"
