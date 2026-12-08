# FriendTrap — Setup, configuration and deployment

Everything runs locally on the Firebase Emulator Suite (project `demo-friendtrap`) with no cloud account.
This guide covers moving to a real Firebase project and Google Play.

## 1. Prerequisites
- Android Studio (its bundled JBR is used as `JAVA_HOME`; system Java 8 is too old).
- Node 22+ and npm. Firebase CLI via `npx firebase-tools` (or `firebase/scripts/emu.sh`, which picks a suitable Java).

## 2. Create the Firebase project
1. Console → Add project (e.g. `friendtrap-prod`). Upgrade to **Blaze**: Cloud Functions need it.
2. Enable **Authentication**: Email/Password, Google, Anonymous.
3. Create **Firestore** (Native, region `asia-south1`) and **Storage** (same region).
4. Enable **App Check**: Play Integrity for Android, reCAPTCHA Enterprise for web (put the site key in
   `firebase/hosting/js/config.js` → `recaptchaSiteKey`).
5. `cd firebase && npx firebase-tools use --add` → choose the project (replaces `demo-friendtrap` in `.firebaserc`).

## 3. Android configuration
1. Console → Project settings → Add Android app, package `com.gopinath.friendtrap` (and `com.gopinath.friendtrap.debug`
   for debug builds). Add the SHA-1 and SHA-256 of your debug and release keys.
2. Download `google-services.json` to `android/app/`. With it present, the build applies the google-services and
   Crashlytics plugins and stops using the emulators.
3. Put secrets in `~/.gradle/gradle.properties` (never in the repo):
   ```properties
   friendtrap.googleWebClientId=<OAuth web client id from Firebase Auth → Google>
   friendtrap.linkHost=<project-id>.web.app        # or your custom domain
   friendtrap.supportEmail=<support address>
   friendtrap.admobAppId=ca-app-pub-...~...
   friendtrap.admobBannerId=ca-app-pub-.../...
   friendtrap.admobInterstitialId=ca-app-pub-.../...
   friendtrap.admobRewardedId=ca-app-pub-.../...
   release.storeFile=/path/to/release.jks
   release.storePassword=...
   release.keyAlias=...
   release.keyPassword=...
   ```
   Debug builds always use Google's AdMob test ids. The Google button is hidden until `googleWebClientId` is set.
4. Physical device against emulators: set `friendtrap.emulatorHost=<your Mac's LAN IP>` and start the emulators with
   `--host 0.0.0.0` (see `firebase.json`).

## 4. App Links (open quiz links in the app)
1. Get the release signing SHA-256 (Play Console → App integrity → App signing key certificate).
2. Replace `REPLACE_WITH_RELEASE_SHA256` in `firebase/hosting/.well-known/assetlinks.json` (add the upload/debug key
   too if you want links verified for those builds).
3. Deploy hosting, then check with `adb shell pm get-app-links com.gopinath.friendtrap`.

## 5. Backend environment
`firebase/functions/.env.<project-id>`:
```
ENFORCE_APP_CHECK=true
ANDROID_PACKAGE_NAME=com.gopinath.friendtrap
LINK_HOST=<project-id>.web.app
```
Play subscription verification: in Play Console → Setup → API access, link the Google Cloud project and grant the
Cloud Functions runtime service account "View financial data" + "Manage orders and subscriptions".

## 6. Deploy
```bash
cd firebase
npx firebase-tools deploy --only firestore:rules,firestore:indexes,storage
npx firebase-tools deploy --only functions
npx firebase-tools deploy --only hosting
node scripts/seed-templates.mjs            # with GOOGLE_APPLICATION_CREDENTIALS pointing at a service account
node scripts/grant-admin.mjs you@example.com   # admin dashboard access; the user signs out and in again
```

## 7. Google Play release
1. Create subscriptions `friendtrap_premium_monthly` (₹49/month) and `friendtrap_premium_yearly` (₹399/year), each
   with one base plan.
2. Create AdMob app + ad units (banner, interstitial, rewarded); configure the UMP consent message in AdMob → Privacy & messaging.
3. `cd android && ./gradlew bundleRelease` → upload `app/build/outputs/bundle/release/app-release.aab` to internal testing.
4. Data safety form: email (account), name/photo (profile), quiz content, app interactions; no contacts, no location.
   Deletion: in-app Settings → Delete account (calls `deleteAccount`).
5. Content rating: user-generated content with reporting and moderation (Explore → Report, admin Reports queue).

## 8. Localization
English is the default; `values-ta/strings.xml` and `locales_config.xml` are in place for Tamil. Navigation labels and
system strings are resourced; screen copy is still inline Kotlin and should move into `strings.xml` screen by screen
before a Tamil release.

## 9. Known gaps / next steps
- Real FCM delivery and Play purchase verification can only be checked on a real project (both are emulator-safe).
- Android instrumentation/UI tests (onboarding, login, create, play, results, profile) are not written yet; unit and
  backend integration tests are.
- Terms and Privacy text in `firebase/hosting/terms` and `/privacy` need a legal review before launch.
