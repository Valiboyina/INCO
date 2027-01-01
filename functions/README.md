# INCO trusted-location email alerts

The Android app sends an authenticated Firebase callable request after Google Play services reports that a device exited a configured trusted-location geofence. The function verifies the user owns the saved location, sends mail to the signed-in Firebase account email using SMTP credentials stored as Firebase secrets, and enforces a 24-hour cooldown per user and location. Location coordinates are not included in the alert email.

## 2-tier link-risk evaluation

The Android evaluation screen compares the local URL heuristic with the `checkLinkRisk` Firebase callable. Both inspect only the submitted URL text; the cloud function does not fetch or open the URL. The starter `test_urls.json` contains 30 rule-oriented examples. Its expected labels measure agreement with the heuristic, not verified maliciousness. Replace or augment them with independently labeled, authorized samples before reporting threat-classification accuracy.

Deploy the evaluation endpoint from the project root:

```powershell
cd functions
npm install
npm test
cd ..
firebase deploy --only functions:checkLinkRisk
```

In the signed-in Android app, open **Security** → **Run 2-tier evaluation**. The app performs one excluded warm-up, then one paired on-device/cloud trial per dataset row. It displays mean and p95 latency, matches against the dataset labels, local/cloud agreement, and estimated serialized JSON payload sizes. Cloud latency includes the client-to-Firebase round trip; payload estimates exclude Firebase callable framing, TLS, and transport overhead. Record phone, Android version, network, Firebase region, and date with results. Cloud Functions deployment requires the Blaze plan.

## Configure and deploy

Cloud Functions deployment requires the Firebase Blaze plan. Configure an SMTP relay account (for example, a transactional email provider) and use its SMTP host, port, username, password, and verified sender address. Do not use personal credentials in Android source or check secrets into source control.

From the project root:

```powershell
npm install -g firebase-tools
firebase login
firebase use cyberguard-7273b
cd functions
npm install
cd ..
firebase functions:secrets:set SMTP_HOST
firebase functions:secrets:set SMTP_PORT
firebase functions:secrets:set SMTP_USER
firebase functions:secrets:set SMTP_PASSWORD
firebase functions:secrets:set SMTP_FROM
firebase deploy --only functions:sendTrustedLocationAlert
firebase deploy --only firestore:rules
```

The CLI prompts for each value. Keep the credentials secret. Android users must sign in, allow precise location, choose “Allow all the time,” and enable the persistent shake-protection notification. Geofences are re-registered after device reboot when the user is still signed in.

Android may delay geofence transitions, and force-stopping the app or disabling location services can prevent detection. The foreground shake service uses battery while enabled.
