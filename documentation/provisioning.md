# Android QR provisioning

1. Upload the signed Customer APK as `RDX-Lock-Customer.apk` to an approved GitHub release over HTTPS.
2. Calculate the checksum of the exact distributed APK bytes. Run `openssl dgst -sha256 -binary RDX-Lock-Customer.apk | openssl base64 -A | tr '+/' '-_' | tr -d '='`. Set that value and the release asset URL in Firebase.
3. In Dealer, create the customer only after reviewing the agreement and consent. Open the customer record and generate the enrollment QR.
4. On a supported, authorized new or factory-reset device, open Setup Wizard's QR provisioning flow and scan the QR there. On compatible devices this starts by tapping the Welcome screen six times. Confirm the required Android prompts.
5. Android downloads and checks the APK. Open Customer after setup so it can exchange the short-lived enrollment token for a server-side device session. Refresh the Dealer customer record to check enrollment.

A standard camera scanner may display the JSON. Setup Wizard interprets the Android provisioning fields and performs installation. Keep the ten-minute QR private. Generating a new QR invalidates its predecessor. An authorized technician must validate OEM support and recovery on a spare phone before customer use. [Android provisioning documentation](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#EXTRA_PROVISIONING_DEVICE_ADMIN_PACKAGE_CHECKSUM)
