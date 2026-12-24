#!/usr/bin/env bash
# The one gate for every change. CI runs the same script.
set -euo pipefail
cd "$(dirname "$0")/.."

./gradlew testDebugUnitTest lintDebug assembleDebug

# Merged manifests also show permissions that a library brings in.
manifests=$(find app/build/intermediates/merged_manifests/debug -name AndroidManifest.xml)
[ -n "$manifests" ] || { echo "FAILED: merged manifest not found"; exit 1; }
if grep -n 'android.permission.INTERNET' $manifests; then
    echo "FAILED: NBoard must not have the Internet permission"
    exit 1
fi

echo "OK"
