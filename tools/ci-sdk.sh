#!/usr/bin/env bash
set -euo pipefail
sdk="${RUNNER_TEMP:?}/android-sdk"
mkdir -p "$sdk/cmdline-tools"
archive="$RUNNER_TEMP/cli.zip"
curl --fail --location --retry 3 --silent --show-error \
  https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip -o "$archive"
echo "c71a5ad028f8cd0ed744b0876beb0007f93d082a7ba3e215685bb2b6420da9d3  $archive" | sha256sum -c -
unzip -q "$archive" -d "$sdk/cmdline-tools"
mv "$sdk/cmdline-tools/cmdline-tools" "$sdk/cmdline-tools/latest"
manager="$sdk/cmdline-tools/latest/bin/sdkmanager"
set +o pipefail
yes | "$manager" --sdk_root="$sdk" --licenses >/dev/null
set -o pipefail
"$manager" --sdk_root="$sdk" 'platforms;android-36' 'build-tools;36.0.0' 'platform-tools'
echo "ANDROID_HOME=$sdk" >> "$GITHUB_ENV"
echo "ANDROID_SDK_ROOT=$sdk" >> "$GITHUB_ENV"
