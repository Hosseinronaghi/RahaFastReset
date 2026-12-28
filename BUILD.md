# Build and verification

Use JDK 21, Android platform 36, Build Tools 36.0.0 and the checked-in Gradle 8.13 wrapper. The first build needs Google Maven, Maven Central and the Robolectric runtime. The checks never request an actual reset.

```sh
python3 tools/verify_source.py
bash gradlew testDebugUnitTest lintRelease assembleRelease
```

Release signing uses an external PKCS12 key with alias rahafastreset and the same password for the key and keystore. Set RAHA_KEYSTORE and RAHA_PASS_FILE to absolute paths outside the checkout. The password file must contain the password alone on the first line. The recovery note is not a password file. Set ANDROID_HOME to the installed SDK and run:

```sh
bash tools/sign.sh
```

The script verifies alignment and signature, checks the public fingerprint and package, and writes a single versioned APK and a SHA-256 file into release/. Store the key and its recovery note separately. If the key is unavailable the build must fail instead of creating another release identity.

CI verifies source, runs tests, and compiles an independent unsigned artifact. A main-branch push marked [release 1.2.0] also waits for the emulator upgrade and language checks, verifies the pre-signed package in distribution/ and publishes that exact file. Future releases require a reviewed version bump, an updated signed artifact and digest, and a matching change to the release job. Signing is local. This pipeline never requires the private key or password on GitHub.
