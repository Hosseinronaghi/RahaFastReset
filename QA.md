# Raha Fast Reset 1.2.0 · Verification

Package ir.raha.fastreset, version code 4, min API 21, target 33, compile 36. Based on 44dff6c0e0e771fda9ad3fb73d38890937e374dc.

## Automated checks

Run `python3 tools/verify_source.py` and `bash gradlew testDebugUnitTest lintRelease assembleRelease`. The source checker validates XML, 90 Persian and English string pairs and formatting placeholders, separate administrator policies, and the power-menu service capabilities.

Controller tests cover 1,632 logical combinations of API, target, current user, administrator, device owner and restrictions. Other tests cover stale consent, denial, uncertain results, duplicate touches, permission removal, process death and journal failure. The combinations describe simulated policy inputs, not devices.

Robolectric API 35 uses a test policy and never invokes real erasure. In addition to the 1.1.0 scenarios, the screen suite covers manual Persian and English selection, dark and light appearance, corner touches, visible countdown, settings cancellation, account settings return, power menu opt-in, separate lock policy and stale owner status during restart.

The signing script compares the signing certificate with signing-cert.sha256 and checks package, alignment and production flags. The Actions workflow must pass the following tests before creating the release.

1. Check hashes of the previous and current signed APKs. Install 1.1.0 on isolated Android 9 and Android 15 emulators, install 1.2.0 in place, check version code and unchanged first installation time.
2. Launch, inspect UI without enrollment, reinstall and launch again. Save startup times and screenshots.
3. Switch the interface from English to Persian and select the dark theme. Confirm the translated setup control appears and one-tap is unavailable without enrollment.
4. Run Gradle verification independently. Check the signed artifact against the pinned certificate and version and publish that exact file.

## Remaining manual checks

- On a physically isolated, empty test device with permission, check the manufacturer-specific enrollment flow and the actual result of a reset separately. No destructive operation is exercised in CI.
- Test on One UI, check the optional accessibility service and Android restricted settings, secure screen lock, biometric behavior after lock, and reboot on a provisioned owner device. No automated test switches off, restarts or locks physical hardware.
- Verify account settings on the target device. Account names, removal and device protection state are never read. Returning from Settings never submits reset.
- Check maximum text scaling, rotation and TalkBack on real devices. The targeted SDK retains legacy administrator compatibility for GitHub distribution. Play Store eligibility and OEM support are not claimed.

## Local verification

Gradle release packaging and tests passed on JDK 21. 11 controller and 18 UI tests passed, none skipped. Lint found zero errors and five warnings about the target SDK, the cleartext flag on API 21–22, two tool updates, and the overlay touch filter. Normal touches go through the dialog button click listener. The APK has no internet permission. APK signature schemes v1, v2 and v3, the certificate pin and ZIP alignment were verified. The verifier also notes that two build metadata entries in META-INF are outside the legacy JAR signature.
