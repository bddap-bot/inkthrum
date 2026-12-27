#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
: "${GITHUB_REF_NAME:?Release tag is required}"
python3 scripts/check-release.py --tag "$GITHUB_REF_NAME"
flags=()
notes='Signed Android APK. See the README for compatibility, installation and validation evidence.'
case "$GITHUB_REF_NAME" in
  *-rc.*)
    flags=(--prerelease --latest=false)
    notes='Signed release candidate for published-APK validation. See the README for the acceptance evidence and remaining publication checks.'
    ;;
esac
gh release create "$GITHUB_REF_NAME" build/inkthrum.apk build/inkthrum.apk.sha256 \
  --verify-tag --title "Inkthrum $GITHUB_REF_NAME" --notes "$notes" "${flags[@]}"
