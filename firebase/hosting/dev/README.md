# FriendTrap web — local test harness

Everything under `firebase/hosting/` is static (HTML, CSS, ES modules, no build step). The Firebase JS SDK
is loaded from `https://www.gstatic.com/firebasejs/<version>/` (version pinned in `js/config.js`).

## 1. Sync shared content

```sh
sh shared/sync.sh          # copies templates.json + categories.json into hosting/shared/ (and the other clients)
```

## 2. Run with the Firebase emulators (full flow)

From the `firebase/` folder:

```sh
cd firebase
npx firebase-tools emulators:start            # add --project demo-friendtrap if no .firebaserc project is set
```

The pages detect `localhost` / `127.0.0.1` and connect to the emulators automatically:

| Emulator  | Port |
|-----------|------|
| Hosting   | 5000 |
| Auth      | 9099 |
| Firestore | 8080 |
| Functions | 5001 (region `asia-south1`) |
| Storage   | 9199 (optional — photo upload is skipped if it is not running) |

On the Hosting emulator port the project config comes from `/__/firebase/init.json`. On any other port
(e.g. `python3 -m http.server`) a demo config with project id `demo-friendtrap` (`config.devProjectId`) is used.

Open:

- `http://localhost:5050/` — landing page
- `http://localhost:5050/explore/` — public quizzes
- `http://localhost:5050/play/?s=<slug>` — play a quiz without the `quizPage` function
  (also `&k=<accessKey>` for private quizzes, `&vs=<attemptId>` for Versus mode, `&ref=<uid>`)
- `http://localhost:5050/q/<slug>` — the real link, rendered by the `quizPage` function
- `http://localhost:5050/admin/` — admin dashboard

### Getting a slug to play

Publish a quiz through the Android app pointed at the emulators, or with the backend's seed script if one
exists (`firebase/scripts/`). Then read the `slug` field of the quiz in the Emulator UI
(`http://localhost:4000/firestore`). The owner can't play their own quiz, so open the link in a private
window (it signs in as a fresh anonymous user).

### Admin access locally

1. Create a user in the Auth emulator UI (`http://localhost:4000/auth`) with email + password.
2. Set custom claims `{"admin": true}` on that user in the same UI (or run `firebase/scripts/grant-admin.mjs`
   against the emulator with `FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099`).
3. Sign in at `/admin/`. Any other account sees "No access" and no admin function is called.

### Running a second emulator suite on other ports

If the default ports are busy (e.g. backend tests are running), start another suite with different ports and
point the pages at it from the browser console (localhost only):

```js
localStorage.setItem('ft:emulators', JSON.stringify({ auth: 19099, firestore: 18080, functions: 15001, storage: 19199 }));
// remove with localStorage.removeItem('ft:emulators')
```

## 3. Static preview only (no backend)

```sh
cd firebase/hosting && python3 -m http.server 8123
```

Landing, Terms, Privacy and 404 work fully. Explore, play and admin render their offline / retry or
sign-in states because the emulators are not running. `/q/<slug>` only exists behind the Hosting
rewrite, so use `/play/?s=<slug>` here.

## Android App Links

`/.well-known/assetlinks.json` ships with the placeholder `REPLACE_WITH_RELEASE_SHA256`. Replace it with the
SHA-256 of the **Play App Signing** key (Play Console → Setup → App integrity → App signing key certificate)
and, if you also test release builds signed locally, add that fingerprint as a second entry in the array:

```sh
keytool -list -v -keystore release.jks -alias <alias> | grep SHA256
```

Format: upper-case hex pairs separated by colons, e.g. `"AB:CD:..."`. Verify after deploy with
`https://digitalassetlinks.googleapis.com/v1/statements:list?source.web.site=https://<LINK_HOST>&relation=delegate_permission/common.handle_all_urls`.

Firebase Hosting's default `ignore` list includes `**/.*`, which would skip `.well-known/`. `firebase.json`
must not ignore it (use an explicit ignore list such as `["firebase.json", "**/node_modules/**", "dev/**"]`).

## Config (`js/config.js`)

`playStoreUrl`, `appPackage`, `recaptchaSiteKey` (empty = App Check off on the web), `supportEmail`
(placeholder shown on Terms/Privacy/footer), SDK version, functions region, emulator ports.

## Local test accounts (Auth emulator only)
| Role | Email | Password |
|---|---|---|
| Quiz owner (Android run-through) | owner@friendtrap.test | ftOwner#2026 |
