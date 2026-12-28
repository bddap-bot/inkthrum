#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${GITHUB_REF_NAME:?Release tag is required}"
python3 scripts/check-release.py --tag "$GITHUB_REF_NAME"
flags=()
notes='Signed Android APK. The recognizer ships unadapted: on 20 held-out writers, two-letter retrieval loses 4.0 percentage points and three-letter retrieval loses 1.2 versus perfect letters. Adaptation on 30 confirmed letters reached 3.3 points after two and is not shipped. On the API 30 phone emulator, mean UI plus RenderThread CPU cost is 10.42 ms/frame for scrolling versus stock 19.83 (range 13.05–30.90); drawing UI mean is 1.80 ms/frame. Real-phone frame timing remains unmeasured. Phone design is accepted; tablet layout is a known gap. Nothing has been checked on a real phone. See the README for installation and evidence.'
case "$GITHUB_REF_NAME" in
  *-rc.*)
    flags=(--prerelease --latest=false)
    notes='Signed release candidate for published-APK validation. On 20 held-out writers, unadapted handwriting loses 4.0 percentage points after two letters and 1.2 after three versus perfect letters. Adaptation on 30 letters reached a 3.3-point two-letter loss and is not shipped. On the API 30 phone emulator, mean UI plus RenderThread CPU cost is 10.42 ms/frame for scrolling versus stock 19.83 (range 13.05–30.90); drawing UI mean is 1.80 ms/frame. Real-phone frame timing remains unmeasured. Tablet layout is unfinished. Nothing has been checked on a real phone. See the README for installation and evidence.'
    ;;
esac
gh release create "$GITHUB_REF_NAME" build/inkthrum.apk build/inkthrum.apk.sha256 \
  --verify-tag --title "Inkthrum $GITHUB_REF_NAME" --notes "$notes" "${flags[@]}"
