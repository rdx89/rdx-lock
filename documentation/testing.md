# Verification and implementation status

| Area | Result |
| --- | --- |
| Flat and reducing-balance calculation | Six automated finance tests pass, including the ₹1,400 example, zero interest, month-end dates, partial payments and full settlement |
| Backend syntax | Node syntax check passes |
| Firebase Auth, Functions and Firestore | Local emulator smoke test passed. Covered authorization, dealer isolation, consent, QR payload and token replacement/replay, payment idempotency, partial payments, reversals, disputes and recovery |
| Android builds | Both app-specific debug Gradle builds passed. Package names, SDK metadata, v2 debug signatures and SHA-256 checksums verified |
| Android lint | Local offline toolchain lacked the lint dependency. GitHub Actions is configured to run lint |
| Android QR Setup Wizard, Device Owner and release | Hardware verification pending |
| UPI payment | App opens the user's UPI application. Dealer must verify funds and record receipt |
| Offline behavior | Customer reads last encrypted statement; automatic refresh while app is open |
| Production deployment | Requires an approved Firebase project, release signing and release host |

FCM and scheduled reminders, Room/WorkManager, encrypted dealer export, Hindi translations, and advanced reports are outside the delivered implementation. Dealer restore uses a recovery credential against server data. This version does not enforce device access restrictions. Signed device-management commands and an authorized OEM finance-lock integration are not implemented.

Run `node --test tests/*.test.mjs` to repeat the finance tests. The CI workflow configures a separate Firebase emulator job to exercise dealer registration and recovery, isolation, customer creation with consent, token replay, ledger idempotency, payment correction and dispute submission. Android Setup Wizard and Device Owner checks require supported hardware.

The emulator ran on Node 26 in the local Android environment. The backend and CI specify Node 22. The delivered APKs use the Android debug certificate and were built without a live Firebase API key or endpoint.

The RDX shield and startup theme were verified in both APK resource tables. The branded splash and page transitions compiled in both builds. Physical-device rendering and provisioning still need verification. The standalone Node API passed the same integration smoke test through the Auth and Firestore emulators. The Android release guard rejected a build with missing Firebase and signing settings as expected.
