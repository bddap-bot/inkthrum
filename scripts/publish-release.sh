#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${GITHUB_REF_NAME:?Release tag is required}"
python3 scripts/check-release.py --tag "$GITHUB_REF_NAME"
flags=()
description="Signed Android APK."
case "$GITHUB_REF_NAME" in
  *-rc.*)
    flags=(--prerelease --latest=false)
    description="Signed Android release candidate for validation."
    ;;
esac
notes="$description

On 20 held-out writers, handwriting retrieval loses 4.0 percentage points after two letters and 1.2 after three versus perfect letters. Adaptation on 30 letters reached a 3.3-point two-letter loss and is not shipped. Frame CPU cost remains unmeasured because the calibration harness failed its burn-overshoot check.

On emulators, Android reported Inkthrum unresponsive twice under memory pressure and once without it. The quiet incident remains unexplained (#10). Separate long-press tests timed out during motion, so menus now open on lift. One-word speech found the intended app in 90/90 synthetic trials, but speaking immediately can lose audio (#11). Tablet layout has known gaps, including Android 17 taskbar overlap (#12). Nothing has been checked on a real phone. See the README for installation and test details."
gh release create "$GITHUB_REF_NAME" build/inkthrum.apk build/inkthrum.apk.sha256 \
  --verify-tag --title "Inkthrum $GITHUB_REF_NAME" --notes "$notes" "${flags[@]}"
