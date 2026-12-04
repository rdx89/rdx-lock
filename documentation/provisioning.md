# Android QR provisioning

1. Upload the signed Customer APK as `RDX-Lock-Customer.apk` to an approved GitHub release over HTTPS.
2. Calculate the checksum of the exact distributed APK bytes. Run `openssl dgst -sha256 -binary RDX-Lock-Customer.apk | openssl base64 -A | tr '+/' '-_' | tr -d '='`. Set that value and the release asset URL in Firebase.
3. In Dealer, create the customer only after reviewing the agreement and consent. Open the customer record and generate the enrollment QR.
4. On a supported, authorized new or factory-reset device, open Setup Wizard's QR provisioning flow and scan the QR there. On compatible devices this starts by tapping the Welcome screen six times. Confirm the required Android prompts.
5. Android downloads and checks the APK. Open Customer after setup so it can exchange the short-lived enrollment token for a server-side device session. Refresh the Dealer customer record to check enrollment.

A standard camera scanner may display the JSON. Setup Wizard interprets the Android provisioning fields and performs installation. Keep the ten-minute QR private. Generating a new QR invalidates its predecessor. An authorized technician must validate OEM support and recovery on a spare phone before customer use. [Android provisioning documentation](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#EXTRA_PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM)

## Local preview on one phone

Generate a local enrollment QR in the Dealer customer record. Take a screenshot, open Customer Local and select that image. This preview uses the local server and does not provision Device Owner.

## Device Owner and resets

On eligible managed devices, Android controls ordinary removal of the Device Owner app while management is active. A factory reset clears the installed app and its local Device Owner state. Automatic enrollment again after a reset requires a separate, authorized enrollment program such as Android Enterprise zero-touch on eligible organization-owned hardware. RDX Lock does not implement integration with that program. [Android Enterprise zero-touch documentation](https://support.google.com/work/android/answer/7514005/)

On a successfully enrolled Device Owner phone with an active agreement, open Customer → Support → Device management → Protect managed settings. The confirmation explains that Android will disable the Factory reset action in Settings and developer debugging, including USB debugging. Use this only on authorized managed hardware with explicit consent. The Settings restriction does not cover recovery-mode resets. Management release removes the app's device-owner policies. [Android user restrictions](https://developer.android.com/reference/android/os/UserManager.html#DISALLOW_FACTORY_RESET)
