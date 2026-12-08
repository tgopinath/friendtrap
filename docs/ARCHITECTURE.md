# FriendTrap — Architecture

> How well do your friends really know you?

FriendTrap has three clients and one backend:

| Part | Folder | Tech |
|---|---|---|
| Android app | `android/` | Kotlin, Jetpack Compose, Material 3, MVVM, Hilt, Coroutines/Flow, Navigation Compose, Coil, DataStore |
| Mobile-web quiz (no install) | `firebase/hosting/` | Static HTML/CSS/ES modules + Firebase JS SDK (modular, CDN). Served by Firebase Hosting |
| Admin dashboard | `firebase/hosting/admin/` | Same stack, role-gated by the `admin` custom claim |
| Backend | `firebase/functions/` | Cloud Functions v2 (TypeScript, Node 22), Firestore, Auth, FCM, App Check, Storage |

Shared content lives in `shared/` (quiz templates, score categories) and is copied into each client at build time
(`shared/sync.sh`).

## 1. Principles

1. **The server owns the truth.** Scores, counters, leaderboards, achievements, plan limits and moderation are
   written only by Cloud Functions (Admin SDK). Clients can write only their drafts, their own editable profile
   fields, device tokens, and the `read` flag on their notifications.
2. **Correct answers never reach a participant before submission.** Published quiz documents hold questions and
   options only. The answer key lives in `quizzes/{quizId}/secret/answerKey`, which security rules deny to every
   client. Answer review after submission is returned by a function only when the owner allows it.
3. **No install needed to play.** Every quiz has an HTTPS link `https://<LINK_HOST>/q/<slug>`. Hosting rewrites it to
   the `quizPage` function, which renders Open Graph tags (for WhatsApp/Instagram previews) and the web play app.
   Android App Links (`/.well-known/assetlinks.json`) open the native app when installed. No Firebase Dynamic Links.
4. **Guests are real users to the backend.** Web and app participants who don't register are signed in with Firebase
   Anonymous Auth, so every callable has an auth uid for duplicate prevention and rate limiting. Phone/email are never
   asked for to play.
5. **Clean architecture on Android.** `core:domain` is pure Kotlin (models + rules, unit-tested). `app/data` holds
   repositories over Firebase. ViewModels expose `StateFlow<UiState>`; composables only render state and send events.

## 2. Data model (Cloud Firestore)

`*` = written only by Cloud Functions.

### users/{uid}  — public profile (read: any signed-in user; client may update only `displayName`, `photoUrl`, `bio`)
```
uid, username, displayName, photoUrl, bio, createdAt*, isActive*, plan* ("free"|"premium"), planExpiresAt*,
isAnonymousAccount* (false for registered profiles; anonymous guests have no users doc),
stats* { quizzesCreated, activeQuizzes, totalParticipants, attemptsMade, perfectScores },
streak* { current, best, lastDay "YYYY-MM-DD" (IST) }
```
### users/{uid}/private/settings — owner read/write
```
email, dateOfBirth?, acceptedTermsAt,
privacySettings { hideFromLeaderboards: bool, showProfileOnQuizzes: bool },
notificationSettings { quizCompleted, perfectScore, milestones, achievements, weeklyLeaderboard: bool }
```
### users/{uid}/devices/{fcmToken} — owner write `{ token, platform, updatedAt }`
### users/{uid}/blocked/{blockedUid} — owner read/write `{ createdAt }`
### usernames/{usernameLower}* — `{ uid }` (uniqueness via transaction in `createProfile`)

### drafts/{draftId} — owner read/write (offline-friendly; Firestore cache)
```
ownerId, title, description, coverImage, theme, category, visibility, settings, templateId?,
questions [ { id, text, imageUrl?, category, options [ {id, text} x4 ], correctOptionId } ],
publishedQuizId?, updatedAt
```

### quizzes/{quizId}* — read: (status=="published" && visibility in [public, unlisted]) || owner
```
quizId, ownerId, owner { displayName, username, photoUrl }, slug, title, description, coverImage, theme, category,
templateId?, visibility ("public"|"unlisted"|"private"), status ("published"|"disabled"|"removed"),
settings { allowAnonymous, participantDetails ("before"|"after"), allowAnswerReview, showLeaderboard },
questions [ { id, text, imageUrl?, category, options [ {id, text} ] } ],   // NO correct answers
questionCount, createdAt, updatedAt, publishedAt,
stats { totalAttempts, starts, linkClicks, shares, sumScore, averageScore, highestScore, lowestScore, perfectScores },
reportCount, featured (Quiz of the Week), trendingScore, searchKeywords [ ... ]
```
Questions are embedded (one read per play) instead of a `quizQuestions` collection; the answer key is split out:

### quizzes/{quizId}/secret/answerKey* — denied to all clients
```
answers { questionId: optionId }, accessKey (private quizzes only)
```
### quizzes/{quizId}/leaderboard/{participantUid}* — read when quiz is readable and `settings.showLeaderboard`
Privacy-aware: anonymous or hidden participants are excluded; display name is what the participant chose.
```
participantId, displayName, photoUrl, score, correctAnswers, totalQuestions, completedAt
```

### quizAttempts/{quizId}_{participantUid}* — read: quiz owner or the participant
The deterministic id makes duplicate submissions impossible (transaction checks existence).
```
attemptId, quizId, ownerId, participantId, participantName, participantPhoto, isAnonymous,
hiddenFromLeaderboard (participant choice), hiddenByOwner, answers { qid: optionId },
correctAnswers, totalQuestions, score (0-100 int), category (score category key),
startedAt, completedAt, durationSec, vsAttemptId?, ref?
```
### attemptStarts/{quizId}_{uid}* — `{ startedAt }` (server start time → trusted duration)

### leaderboards/{period}_{uid}* — read: signed-in users
`period` = `all` | `w2026-49` (ISO week, IST) | `m2026-12`. Only registered, non-anonymous participants who did not
opt out. Ranked by `points` (sum of friendship scores), ties → `perfectCount`, then earlier `updatedAt`.
```
period, uid, displayName, username, photoUrl, points, quizzesPlayed, bestScore, perfectCount, badge?, updatedAt
```

### achievements/{uid}_{type}* — read: signed-in users `{ uid, type, unlockedAt }`
### notifications/{id}* — read: `userId == auth.uid`; client may update only `read`
`{ userId, type, title, message, quizId?, attemptId?, read, createdAt }`
### reports/{id}* — admin only `{ reporterId, targetType ("quiz"|"user"), targetId, reason, details, createdAt, status ("open"|"dismissed"|"actioned") }`
### templates/{templateId} — public read (seeded from `shared/templates.json`)
### rateLimits/{uid}* , stats/{daily-YYYY-MM-DD | weekly-YYYY-Www}* , purchases/{token}* — no client access

### Indexes (`firestore.indexes.json`)
- quizzes: visibility+status+trendingScore desc; visibility+status+category+trendingScore desc; ownerId+createdAt desc;
  visibility+status+featured+trendingScore desc; searchKeywords (array-contains)+visibility+status+trendingScore desc
- quizAttempts: quizId+score desc; quizId+completedAt desc; quizId+score asc; participantId+completedAt desc
- leaderboards: period+points desc
- notifications: userId+createdAt desc
- quizzes/leaderboard (collection group not needed): score desc

## 3. Cloud Functions API (callable, region `asia-south1`, App Check enforced in production)

Errors use `HttpsError` codes: `unauthenticated`, `invalid-argument`, `not-found`, `permission-denied`,
`already-exists`, `resource-exhausted` (rate limit / plan limit), `failed-precondition`.

| Function | Request | Response |
|---|---|---|
| `createProfile` | `{ username, displayName, photoUrl?, bio?, dateOfBirth?, acceptedTerms: true }` | `{ uid, username }` |
| `checkUsername` | `{ username }` | `{ available, reason? }` |
| `publishQuiz` | `{ draftId }` | `{ quizId, slug, url, accessKey? }` — validates, enforces plan limits, writes quiz + answerKey. Re-publishing an existing quiz updates it; questions/answers can change only while `totalAttempts == 0`. |
| `setQuizStatus` | `{ quizId, active: bool }` | `{ status }` |
| `deleteQuiz` | `{ quizId }` | `{ ok }` (deletes quiz, secret, leaderboard, attempts) |
| `getQuiz` | `{ quizId? , slug?, key? }` | `{ quiz (no answers), alreadyAttemptedId? }` — works for private quizzes with the right key |
| `startAttempt` | `{ quizId, key? }` | `{ startedAt }` (counts a "start") |
| `submitAttempt` | `{ quizId, key?, answers: {qid: optionId}, participant: { displayName, photoUrl?, isAnonymous, hideFromLeaderboard }, vsAttemptId?, ref? }` | `AttemptResult` |
| `getAttemptResult` | `{ attemptId }` | `AttemptResult` (participant or owner) |
| `compareAttempts` | `{ attemptIdA, attemptIdB }` | `{ a: Summary, b: Summary, difference, winner: "a"|"b"|"tie" }` (caller owns the quiz or one attempt) |
| `ownerModerateAttempt` | `{ attemptId, action: "delete"|"hide"|"unhide" }` | `{ ok }` — recomputes quiz stats |
| `recordShare` | `{ quizId, channel }` | `{ ok }` |
| `reportContent` | `{ targetType, targetId, reason, details? }` | `{ reportId }` (5 open reports auto-hide a public quiz from Explore) |
| `verifyPurchase` | `{ productId, purchaseToken }` | `{ plan, planExpiresAt }` (Google Play Developer API) |
| `deleteAccount` | `{}` | `{ ok }` (deletes all user data, then the Auth user) |
| `adminStats` | `{}` | KPI object (admin claim) |
| `adminListReports` | `{ status, limit, startAfter? }` | `{ reports }` |
| `adminModerate` | `{ reportId?, targetType, targetId, action: "dismiss"|"removeQuiz"|"restoreQuiz"|"disableUser"|"enableUser" }` | `{ ok }` |
| `adminSearchUsers` | `{ query }` | `{ users }` |

`AttemptResult = { attemptId, quizId, correctAnswers, totalQuestions, score, category, categoryLabel,
review?: [ { questionId, selectedOptionId, correctOptionId, isCorrect } ], quizTitle, ownerName, vs?: CompareResult }`

Other functions:
- `quizPage` (HTTPS, Hosting rewrite `/q/**`): renders OG meta + web play shell; counts `linkClicks`.
- `onAttemptCreated` (Firestore trigger): quiz leaderboard, global leaderboards, streaks, achievements, notifications (FCM + inbox), milestone checks.
- `onUserDeleted` (Auth trigger): safety-net cleanup.
- `weeklyDigest` (scheduler, Mon 09:00 IST): `stats/weekly-*`, Friendship Champion badges, Quiz of the Week (`featured`), weekly leaderboard notifications.
- `dailyStats` (scheduler, 00:10 IST): DAU proxy, attempts, completion rate into `stats/daily-*`.

### Business rules (mirrored in `android/core/domain` and `firebase/functions/src/domain`, both unit-tested)
- Quiz: 5–20 questions (free) / 5–50 (premium); each question non-blank text ≤ 200 chars, exactly 4 options,
  options non-blank, unique (case/space-insensitive), exactly one correct option. Title 3–60 chars.
- Free plan: 3 active quizzes; premium: unlimited.
- Score = round(correct / total × 100).
- Categories: 0–20 `stranger` "Do you even know me? 😂"; 21–40 `hangout` "We need to hang out more!";
  41–60 `notbad` "Not bad, friend!"; 61–80 `prettywell` "You know me pretty well!"; 81–99 `twin` "Almost my twin!";
  100 `bff` "My Ultimate BFF! 🏆".
- Rate limits: 30 submissions / hour / uid; 20 publishes / day / uid; 10 reports / day / uid.
- The owner cannot attempt their own quiz. A blocked user cannot attempt the blocker's quizzes.
- Achievements: `FIRST_QUIZ` (first publish), `FIRST_10` (10 total participants), `HUNDRED` (100 total participants),
  `ULTIMATE_BFF` (you scored 100% on a friend's quiz), `QUIZ_MASTER` (5 quizzes published),
  `PERFECT_SCORE` (a friend scored 100% on your quiz), `VIRAL_CREATOR` (one quiz reached 50 participants),
  `FRIENDSHIP_CHAMPION` (top 3 on a weekly leaderboard).
- Streak: consecutive IST days with at least one completed attempt or publish. No streak reminder pushes.

## 4. Links & sharing
- Quiz URL: `https://<LINK_HOST>/q/<slug>` (+ `?k=<accessKey>` for private quizzes, `&ref=<uid>` for attribution,
  `&vs=<attemptId>` for Versus mode). Slug = 8 chars of `[a-z0-9]` without look-alikes.
- `LINK_HOST` defaults to `<projectId>.web.app`; custom domain optional.
- Android `intent-filter autoVerify="true"` on `https://<LINK_HOST>/q/*`; `assetlinks.json` lists the signing SHA-256.
- Share text: "Think you know me? 😏\nI created a FriendTrap quiz about myself.\nLet's see how well you know me!\nTake the challenge:\n<URL>"
- Result cards are rendered on device (Android: Compose → Bitmap; web: canvas) with branding and the quiz link.

## 5. Analytics events (Firebase Analytics, both clients)
`quiz_created`, `quiz_published`, `quiz_shared {channel}`, `link_open`, `quiz_start`, `quiz_complete {score}`,
`sign_up {method}`, `participant_to_creator` (a user whose first action was an attempt publishes a quiz),
`premium_purchase`. Server counters (`stats.linkClicks`, `starts`, `totalAttempts`, `shares`) back the funnel in the
admin dashboard.

## 6. Monetization
- Google Play Billing: subscriptions `friendtrap_premium_monthly` (₹49) and `friendtrap_premium_yearly` (₹399).
  The app never trusts itself: `verifyPurchase` checks the token with the Play Developer API and sets `users.plan`.
- AdMob (test ids in debug): banners on Home and Explore only; an interstitial at most once per 3 minutes, only when
  leaving a Results screen *after* the result was displayed; rewarded ad unlocks one premium theme for a quiz.
  Never during a question, answer selection, submission, or before a result. Premium removes ads.
- UMP consent form before ads load.

## 7. Security summary
- Firestore rules: deny by default; explicit per-collection rules above; field-level update allow-lists.
- Storage rules: `users/{uid}/**` and `quizzes/{uid}/**` images, owner write, ≤ 5 MB, `image/*`.
- App Check: Play Integrity (Android), reCAPTCHA Enterprise (web); callables use `enforceAppCheck` when
  `ENFORCE_APP_CHECK=true`.
- Rate limiting in `rateLimits/{uid}` with fixed windows inside transactions.
- Admin: custom claim `admin: true` (set with `firebase/scripts/grant-admin.mjs`), checked by every admin function;
  the admin UI is only a viewer of those functions.

## 8. Folder structure
```
friendtrap/
  README.md                 overview, quick start
  docs/ARCHITECTURE.md      this file
  docs/SETUP.md             Firebase + Android + Play + AdMob setup, deployment
  shared/                   templates.json, categories.json, sync.sh
  android/
    app/                    UI (screens, navigation), data (repositories), di, services
    core/domain/            pure Kotlin models + rules + tests
    core/designsystem/      theme + reusable components
  firebase/
    firebase.json, .firebaserc, firestore.rules, firestore.indexes.json, storage.rules
    functions/              TypeScript functions + tests (Jest, emulator)
    hosting/                web play app (/q/*), landing (/), admin (/admin), .well-known/assetlinks.json
    tests/                  security-rules tests (@firebase/rules-unit-testing)
    scripts/                seed-templates.mjs, grant-admin.mjs
```
