# INCO trusted-location email alerts

The Android app sends an authenticated Firebase callable request after Google Play services reports that a device exited a configured trusted-location geofence. The function verifies the user owns the saved location, sends mail to the signed-in Firebase account email using SMTP credentials stored as Firebase secrets, and enforces a 24-hour cooldown per user and location. Location coordinates are not included in the alert email.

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
