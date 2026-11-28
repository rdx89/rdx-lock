# Installation and signing

Requirements are Android SDK 36, build tools 35.0.0 and JDK 17 or compatible. Set `RDX_FIREBASE_API_KEY` and `RDX_ENDPOINT` before building. A debug build without these settings launches but cannot use the backend.

For distribution provide an existing release keystore with environment variables `RDX_SIGNING_FILE`, `RDX_STORE_PASSWORD`, `RDX_KEY_ALIAS` and `RDX_KEY_PASSWORD`. Store signing material separately from the source. Run `./gradlew :dealer-app:assembleRelease :customer-app:assembleRelease` and verify the APKs with Android build tools `apksigner verify --print-certs`. Rename each signed output to its requested RDX Lock filename. Retain the signing key for updates.

Install the Dealer APK on the shop phone. Enter the mobile number and preserve the generated recovery key. Use the Android Setup Wizard on the customer device as described in the provisioning guide.

The manual GitHub Actions release workflow reads the Firebase values from repository variables and the keystore material from production environment secrets. Use the workflow only after authorizing publication. Its output includes signed APKs and SHA-256 checksums.

Both Android release builds fail if the Firebase API key, HTTPS endpoint, keystore or signing settings are missing.
