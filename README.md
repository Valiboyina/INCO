# INCO — Digital Security

INCO is an Android app with tools for checking QR codes, reviewing suspicious links,
checking password exposure, and managing location protection.

## Features

- **QR Scanner:** Scans codes with CameraX and ML Kit, shows details for supported
  content types, and checks web links before offering to open them.
- **Link Scanner:** Uses local checks to flag suspicious URL characteristics.
- **Password Breach:** Checks password exposure using the Have I Been Pwned
  range API; the password itself is not sent.
- **GPS Theft Control:** Can capture and save location. Shake detection and
  trusted-location alerts require background location permission and setup.
- **Account:** Firebase email/password authentication and user profile.

## Built with

- Kotlin and Jetpack Compose
- CameraX and ML Kit
- Firebase Authentication and Cloud Firestore
- Google Play Services Location
- Kotlin Coroutines

## Requirements

- Android Studio
- Android SDK configured for this project
- A configured Firebase project and `google-services.json`

## Build

On Windows, from the project root:

```powershell
.\gradlew.bat assembleDebug

