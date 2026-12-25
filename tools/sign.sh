#!/usr/bin/env bash
# Sign exactly one optimized APK. Keep the key and password outside the repository.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${RAHA_KEYSTORE:?Path to private PKCS12 required}"
: "${RAHA_PASS_FILE:?Path to private one-line password file required}"
tools="${ANDROID_HOME:?Android SDK required}/build-tools/36.0.0"
input=app/build/outputs/apk/release/app-release-unsigned.apk
version=$(python3 -c "import json; print(json.load(open('app/build/outputs/apk/release/output-metadata.json'))['elements'][0]['versionName'])")
[[ "$version" =~ ^[0-9.]+(-[a-zA-Z0-9.]+)?$ ]]
mkdir -p release
file="release/RahaFastReset-$version.apk"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
"$tools/zipalign" -f -p 4 "$input" "$tmp/aligned.apk"
"$tools/apksigner" sign --ks "$RAHA_KEYSTORE" --ks-type PKCS12 --ks-key-alias rahafastreset \
  --ks-pass "file:$RAHA_PASS_FILE" --v4-signing-enabled false \
  --out "$tmp/release.apk" "$tmp/aligned.apk"
"$tools/apksigner" verify --verbose --print-certs "$tmp/release.apk" > "$tmp/result"
pin=$(awk '/Signer #1 certificate SHA-256 digest:/{print $NF}' "$tmp/result")
[[ "$pin" == "$(cat signing-cert.sha256)" ]] || { echo 'Unexpected signer' >&2; exit 1; }
"$tools/zipalign" -c -p 4 "$tmp/release.apk"
"$tools/aapt" dump badging "$tmp/release.apk" > "$tmp/manifest"
grep -q "^package: name='ir.raha.fastreset'" "$tmp/manifest"
if grep -E "application-debuggable|android.permission.INTERNET" "$tmp/manifest"; then exit 1; fi
cat "$tmp/result"
cp "$tmp/release.apk" "$file"
(cd release && sha256sum "$(basename "$file")" > "$(basename "$file").sha256")
cat "$file.sha256"
