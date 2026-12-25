# Raha Fast Reset 1.1.0 · Verification

Package ir.raha.fastreset. Version code 3. Min API 21, target API 33, compile API 36. Based on f8d88927fd34a1356591299eab6182b70e81784e.

## Automated checks

- All 55 Persian and English string keys and format placeholders matched. XML parsed and privacy checks passed.
- The role matrix includes 1,632 combinations of SDK 21–37, target 32/33/34/36, system-user status (yes/no/unknown), admin, owner and restriction flags. These combinations test the decision function, not 1,632 physical devices.
- Controller tests cover the consent window, denial, stale access, removal, repeat presses, missing services, failed persistence and recovery after a process restart.
- UI tests use Robolectric on API 35 with a fake policy service. They exercise consent, cancellation, one tap, paused and changed roles, duplicate protection, Persian blocked state and pending removal. No reset call reaches Android in these tests.
- R8 and resource shrinking enabled. The single APK contains one classes.dex, the Persian and English resources, the original Vazirmatn font and its OFL license. The final manifest has no internet permission or debuggable flag. Backup is disabled. The administrator receiver requires BIND_DEVICE_ADMIN.
- Signing certificate SHA-256 is checked against signing-cert.sha256. Android signature schemes v1, v2 and v3 and ZIP alignment verified. This certificate is different from the former CI debug certificate. A new release key cannot directly update the old debug build.

## Remaining validation

Factory reset was deliberately not performed. No claim of successful real erasure, reset timing, Google Play eligibility, or universal manufacturer compatibility. Check a spare empty device separately with its owner’s permission. Recheck One UI, manufacturer restrictions, work profiles, other users, font scaling, TalkBack, rotation, and Android versions 5–17. Compare startup percentiles and memory on identical physical hardware before making performance claims. Do not use a primary phone for an erasure test.

## Release checks

Before each update, increment versionCode, sign with the same protected key and check the release fingerprint, digest, APK manifest and in-place upgrade. Publish no private key or password.

## 2026-12-25 local test record

Gradle assembleRelease, testDebugUnitTest and lintRelease succeeded. There were 21 passed tests, 0 skipped and 0 failed. Lint reported 0 errors and 9 warnings. The target is intentional for the documented administrator route. Cleartext configuration is not applicable before API 23 and the APK requests no internet permission. There are six resource and rendering warnings (one redundant background, three unused resources and two redundant XML namespaces). The remaining touch accessibility warning is on the overlay filter. Ordinary touches are passed to the button's click listener. TalkBack on physical devices is not yet verified.

APK size 128909 bytes. SHA-256 fb03c8759253eb0fd4760aa2826dda9532fc4c637c7ae85d28a34d026df4c79b.

### ir.raha.fastreset.ControllerTest

- PASS oneTapAndBurst
- PASS permissionDeniedClearsConsent
- PASS allNonReadyBlocked
- PASS defaultsToConfirm
- PASS matrix
- PASS timerAndPause
- PASS unknownOutcomeNeverRetries
- PASS readOrWriteFailureIsSafe
- PASS removalRemainsLocked
- PASS noOwnerRemoval
- PASS lostRoleAndRevision

### ir.raha.fastreset.ScreenTest

- PASS disablingOneTapRestoresConfirmation
- PASS changedAccessBeforeConfirmation
- PASS previousConsentIsDiscarded
- PASS persianBlocked
- PASS managedOwnerCannotBeRemovedAndNoAutoRequests
- PASS roleCallbackDisarms
- PASS oneTapTimesOutAndDoesNotSurvivePause
- PASS pendingRemovalAndCallback
- PASS regularCancelAndConfirm
- PASS oneTapRequiresConsentAndLocksAfterOne
