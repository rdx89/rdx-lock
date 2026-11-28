# Firebase setup

Use a Firebase project you control. Enable Anonymous Authentication and create a Firestore database. Configure the Firebase project for Functions deployment on Blaze. Firebase lists no-cost quotas by product and location. Deployments can incur charges for storage, network traffic, Firestore and function executions. Review quotas and set billing alerts. Alerts do not cap spend. [Firebase pricing](https://firebase.google.com/pricing)

Install the Firebase CLI and authenticate as a project operator. Select the project using `firebase use --add`. From this source tree install backend dependencies with `npm ci --prefix firebase-backend`. Set the deployment parameters in `firebase-backend/.env.PROJECT_ID`:

```dotenv
CUSTOMER_APK_URL=https://github.com/OWNER/rdx-lock/releases/download/TAG/RDX-Lock-Customer.apk
CUSTOMER_APK_CHECKSUM=BASE64URL_SHA256
```

Deploy with `firebase deploy --only firestore,functions`. Copy the deployed `rdx` HTTPS endpoint and the Firebase project's web API key into the build environment. The web API key identifies the project for Firebase Auth. The runtime uses Application Default Credentials. Keep service account keys out of the build and repository.

Cloud Functions verify Firebase ID tokens and authorize by UID and server-owned session role. Firestore rules disable direct client access. Enrollment tokens and recovery credentials are stored as hashes. An account restore consumes the old credential, rotates the key and disables the old session in the backend. Archive the new key immediately.

## Spark plan with an existing server

Firebase Cloud Functions deployment requires Blaze. On Spark, run the same authenticated API on a Node.js 22 server you control. Keep Firebase Anonymous Authentication and the Firestore database on Spark. Deploy only Firestore rules and indexes using `firebase deploy --only firestore`.

Run `npm ci --prefix firebase-backend`. Give the backend Application Default Credentials scoped to the dedicated Firebase project with permissions for Firestore operations and Firebase Auth user lookup. On a self-hosted system, mount any service account credential privately and set `GOOGLE_APPLICATION_CREDENTIALS` to its path. Keep `CUSTOMER_APK_URL` and `CUSTOMER_APK_CHECKSUM` in the server environment. Start with `node firebase-backend/server.mjs`.

The API listens on loopback port 8081 by default. Put the server behind an existing HTTPS reverse proxy and direct `/rdx` to port 8081. Set the resulting HTTPS URL as `RDX_ENDPOINT` in the Android release build. Spark avoids Cloud Functions fees. Availability, HTTPS, abuse protection and the cost of the server depend on the host. [Firebase pricing plans](https://firebase.google.com/docs/projects/billing/firebase-pricing-plans)

For container hosting, use `firebase-backend` as the build context. The packaged API listens on the host's `PORT` and exposes `GET /healthz` for liveness. If the host supports secret variables instead of private files, set `RDX_FIREBASE_SERVICE_ACCOUNT_JSON` to the dedicated service account credential. Never put that value in a public repository, release variable or APK.
