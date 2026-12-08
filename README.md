# FriendTrap

> How well do your friends really know you?

Create a quiz about yourself, share the link on WhatsApp / Instagram / Telegram, and see who knows you best.
Friends play in the browser with no install; the Android app opens the same links natively.

| Part | Folder | Status |
|---|---|---|
| Android app (Kotlin, Compose, M3, Hilt, MVVM) | `android/` | Builds (`assembleDebug`), 43 domain unit tests pass |
| Cloud Functions, Firestore/Storage rules, indexes | `firebase/` | 100 unit + 31 rules + 27 emulator integration tests pass |
| Mobile-web quiz, landing, Explore, Terms/Privacy | `firebase/hosting/` | Verified end to end against the emulators |
| Admin dashboard (role-gated by `admin` claim) | `firebase/hosting/admin/` | Verified against the emulators |

- Design and API contract: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- Setup, Firebase configuration, deployment and release: [docs/SETUP.md](docs/SETUP.md)

## Quick start (local, no cloud project needed)

```bash
cd firebase && npm install && npm --prefix functions install
./scripts/emu.sh emulators:start          # auth, firestore, functions, storage, hosting (project demo-friendtrap)
node scripts/seed-templates.mjs            # in a second terminal, with FIRESTORE_EMULATOR_HOST=127.0.0.1:8080
```

Web: open `http://localhost:5000` (landing), `/explore/`, `/admin/`, and `/q/<slug>` for a quiz.

Android: build and run on an emulator. Without `android/app/google-services.json` the app automatically talks to the
local emulators at `10.0.2.2`.

```bash
cd android && JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew installDebug
```

## Tests

```bash
cd android && ./gradlew test                 # domain rules: scoring, validation, leaderboard, achievements, access, links
cd firebase && npm test                      # functions unit, security rules, emulator integration
```

## Folder map

```
shared/            templates.json, categories.json (run shared/sync.sh after editing)
android/core/domain        pure Kotlin models + business rules (mirrors functions/src/domain)
android/core/designsystem  theme (Plus Jakarta Sans, light/dark) + reusable components
android/app                screens, view models, repositories, Firebase/Billing/AdMob/FCM
firebase/functions         callables, quizPage SSR, triggers, schedulers
firebase/hosting           web play app, landing, explore, admin, assetlinks.json
firebase/tests             security-rules tests
```
