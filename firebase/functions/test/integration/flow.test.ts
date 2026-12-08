import {
  answers, call, createDraft, db, expectCallError, fetchQuizPage, publish, refreshToken, registeredUser,
  signInAnonymously, signUp, waitFor, TestUser,
} from "./helpers";
import { auth } from "../../src/lib/firebase";

let alice: TestUser;
let bob: TestUser;

beforeAll(async () => {
  alice = await registeredUser("Alice");
  bob = await registeredUser("Bob");
});

describe("profiles", () => {
  test("createProfile claims a unique username; checkUsername reports availability", async () => {
    const u = await signUp("carol");
    const username = `carol${Date.now().toString(36)}`;
    expect(await call("checkUsername", { username }, u)).toEqual({ available: true });
    const r = await call("createProfile", { username, displayName: "Carol", acceptedTerms: true }, u);
    expect(r).toEqual({ uid: u.uid, username });
    expect(await call("checkUsername", { username: username.toUpperCase() }, u)).toEqual({ available: false, reason: "taken" });
    expect(await call("checkUsername", { username: "admin" }, u)).toEqual({ available: false, reason: "reserved" });
    await expectCallError(call("createProfile", { username: `${username}x`, displayName: "C", acceptedTerms: true }, u), "ALREADY_EXISTS");
    const other = await signUp("dave");
    await expectCallError(call("createProfile", { username, displayName: "Dave", acceptedTerms: true }, other), "ALREADY_EXISTS");
    const user = await db.doc(`users/${u.uid}`).get();
    expect(user.get("plan")).toBe("free");
    expect(user.get("isAnonymousAccount")).toBe(false);
    expect((await db.doc(`users/${u.uid}/private/settings`).get()).get("notificationSettings.quizCompleted")).toBe(true);
  });
  test("guests and unauthenticated callers can't create profiles; input is validated", async () => {
    const guest = await signInAnonymously();
    await expectCallError(call("createProfile", { username: "guesty", displayName: "G", acceptedTerms: true }, guest), "FAILED_PRECONDITION");
    await expectCallError(call("createProfile", { username: "nobody", displayName: "N", acceptedTerms: true }), "UNAUTHENTICATED");
    const u = await signUp("eve");
    await expectCallError(call("createProfile", { username: "e", displayName: "Eve", acceptedTerms: true }, u), "INVALID_ARGUMENT");
    await expectCallError(call("createProfile", { username: "evelyn", displayName: "Eve", acceptedTerms: false }, u), "INVALID_ARGUMENT");
  });
});

describe("publish -> play -> results", () => {
  let quizId: string;
  let slug: string;
  let bobAttemptId: string;

  test("publishQuiz validates, writes quiz without answers and a separate answer key", async () => {
    const bad = await createDraft(alice, { title: "x" });
    const err = await expectCallError(call("publishQuiz", { draftId: bad }, alice), "INVALID_ARGUMENT");
    expect(JSON.stringify(err.details)).toContain("title");
    await expectCallError(call("publishQuiz", { draftId: bad }, bob), "PERMISSION_DENIED");

    const r = await publish(alice);
    quizId = r.quizId;
    slug = r.slug;
    expect(r.slug).toMatch(/^[a-hj-km-np-z2-9]{8}$/);
    expect(r.url).toBe(`https://demo-friendtrap.web.app/q/${r.slug}`);
    expect(r.accessKey).toBeUndefined();
    const quiz = await db.doc(`quizzes/${quizId}`).get();
    expect(quiz.get("status")).toBe("published");
    expect(quiz.get("owner.displayName")).toBe("Alice");
    expect(JSON.stringify(quiz.get("questions"))).not.toContain("correctOptionId");
    const key = await db.doc(`quizzes/${quizId}/secret/answerKey`).get();
    expect(key.get("answers")).toEqual({ q1: "b", q2: "b", q3: "b", q4: "b", q5: "b" });
    expect((await db.doc(`drafts/${r.draftId}`).get()).get("publishedQuizId")).toBe(quizId);
    const user = await db.doc(`users/${alice.uid}`).get();
    expect(user.get("stats.activeQuizzes")).toBe(1);
    expect(user.get("streak.current")).toBe(1);
    expect((await db.doc(`achievements/${alice.uid}_FIRST_QUIZ`).get()).exists).toBe(true);
  });

  test("getQuiz returns no answers (by id and by slug)", async () => {
    const byId = await call("getQuiz", { quizId }, bob);
    const bySlug = await call("getQuiz", { slug }, bob);
    expect(byId.quiz.quizId).toBe(quizId);
    expect(bySlug.quiz.quizId).toBe(quizId);
    const s = JSON.stringify(byId);
    expect(s).not.toContain("correctOptionId");
    expect(s).not.toContain("answers");
    expect(byId.quiz.searchKeywords).toBeUndefined();
    expect(typeof byId.quiz.publishedAt).toBe("number");
    expect(byId.alreadyAttemptedId).toBeUndefined();
    expect(byId).not.toHaveProperty("accessKey");
    expect((await call("getQuiz", { quizId }, alice)).accessKey).toBeNull();
  });

  test("quizPage renders OG tags and counts link clicks", async () => {
    const res = await fetchQuizPage(`/q/${slug}`);
    expect(res.status).toBe(200);
    expect(res.headers.get("cache-control")).toContain("max-age=60");
    const html = await res.text();
    expect(html).toContain(`<meta property="og:title" content="Take Alice&#39;s FriendTrap!">`);
    expect(html).toContain(`data-quiz-id="${quizId}"`);
    expect(html).toContain(`data-slug="${slug}"`);
    expect(html).toContain("https://friendtrap.test/img/og-default.png");
    expect(html).toContain('<script type="module" src="/play/app.js"></script>');
    expect((await db.doc(`quizzes/${quizId}`).get()).get("stats.linkClicks")).toBe(1);
    const missing = await fetchQuizPage("/q/zzzzzzzz");
    expect(missing.status).toBe(404);
    expect(await missing.text()).toContain('data-error="not-found"');
    expect((await fetchQuizPage("/q/BAD")).status).toBe(404);
  });

  test("owner can't play their own quiz", async () => {
    await expectCallError(call("startAttempt", { quizId }, alice), "PERMISSION_DENIED");
    await expectCallError(
      call("submitAttempt", { quizId, answers: answers(5), participant: { displayName: "Me", isAnonymous: false } }, alice),
      "PERMISSION_DENIED",
    );
  });

  test("submit computes the score server-side, ignoring client-sent score", async () => {
    const start = await call("startAttempt", { quizId }, bob);
    expect(typeof start.startedAt).toBe("number");
    await expectCallError(
      call("submitAttempt", { quizId, answers: { q1: "b" }, participant: { displayName: "Bob", isAnonymous: false } }, bob),
      "INVALID_ARGUMENT",
    );
    await expectCallError(
      call("submitAttempt", { quizId, answers: { ...answers(5), q1: "zz" }, participant: { displayName: "Bob", isAnonymous: false } }, bob),
      "INVALID_ARGUMENT",
    );
    const r = await call(
      "submitAttempt",
      { quizId, answers: answers(2), participant: { displayName: "Bobby", isAnonymous: false, hideFromLeaderboard: false }, score: 100, correctAnswers: 5 },
      bob,
    );
    bobAttemptId = r.attemptId;
    expect(r.attemptId).toBe(`${quizId}_${bob.uid}`);
    expect(r).toMatchObject({ correctAnswers: 2, totalQuestions: 5, score: 40, category: "hangout", quizTitle: "How well do you know me?", ownerName: "Alice" });
    expect(r.review).toHaveLength(5); // allowAnswerReview = true
    expect(r.review[0]).toEqual({ questionId: "q1", selectedOptionId: "b", correctOptionId: "b", isCorrect: true });
    const attempt = await db.doc(`quizAttempts/${r.attemptId}`).get();
    expect(attempt.get("score")).toBe(40);
    expect(attempt.get("quizTitle")).toBe("How well do you know me?");
    expect(attempt.get("ownerName")).toBe("Alice");
    expect(attempt.get("durationSec")).toBeGreaterThanOrEqual(0);
    const quiz = await db.doc(`quizzes/${quizId}`).get();
    expect(quiz.get("stats")).toMatchObject({ totalAttempts: 1, starts: 1, sumScore: 40, averageScore: 40, highestScore: 40, lowestScore: 40 });
  });

  test("duplicate submissions are rejected", async () => {
    await expectCallError(
      call("submitAttempt", { quizId, answers: answers(5), participant: { displayName: "Bob", isAnonymous: false } }, bob),
      "ALREADY_EXISTS",
    );
    await expectCallError(call("startAttempt", { quizId }, bob), "ALREADY_EXISTS");
    expect((await call("getQuiz", { quizId }, bob)).alreadyAttemptedId).toBe(bobAttemptId);
  });

  test("owner and participant can see the result; others can't", async () => {
    const asOwner = await call("getAttemptResult", { attemptId: bobAttemptId }, alice);
    expect(asOwner.score).toBe(40);
    const asBob = await call("getAttemptResult", { attemptId: bobAttemptId }, bob);
    expect(asBob.review).toHaveLength(5);
    const carol = await registeredUser("Carol");
    await expectCallError(call("getAttemptResult", { attemptId: bobAttemptId }, carol), "PERMISSION_DENIED");
  });

  test("onAttemptCreated writes leaderboards, stats, achievements and notifications", async () => {
    const board = await waitFor(async () => {
      const s = await db.doc(`quizzes/${quizId}/leaderboard/${bob.uid}`).get();
      return s.exists ? s : null;
    });
    expect(board.get("score")).toBe(40);
    expect(board.get("displayName")).toBe("Bobby");
    const all = await waitFor(async () => {
      const s = await db.doc(`leaderboards/all_${bob.uid}`).get();
      return s.exists ? s : null;
    });
    expect(all.get("points")).toBe(40);
    expect(all.get("quizzesPlayed")).toBe(1);
    const weekly = await db.collection("leaderboards").where("uid", "==", bob.uid).get();
    expect(weekly.docs.map((d) => d.get("period")).sort()).toEqual(expect.arrayContaining(["all", expect.stringMatching(/^w\d{4}-\d{2}$/), expect.stringMatching(/^m\d{4}-\d{2}$/)]));
    await waitFor(async () => (await db.doc(`users/${alice.uid}`).get()).get("stats.totalParticipants") === 1);
    const bobUser = await db.doc(`users/${bob.uid}`).get();
    expect(bobUser.get("stats.attemptsMade")).toBe(1);
    expect(bobUser.get("streak.current")).toBe(1);
    const notes = await waitFor(async () => {
      const q = await db.collection("notifications").where("userId", "==", alice.uid).where("type", "==", "quizCompleted").get();
      return q.size > 0 ? q : null;
    });
    expect(notes.docs[0].get("message")).toContain("Bobby scored 40%");
  });

  test("perfect score unlocks ULTIMATE_BFF (participant) and PERFECT_SCORE (owner)", async () => {
    const dan = await registeredUser("Dan");
    const r = await call("submitAttempt", { quizId, answers: answers(5), participant: { displayName: "Dan", isAnonymous: false } }, dan);
    expect(r.score).toBe(100);
    expect(r.category).toBe("bff");
    await waitFor(async () => (await db.doc(`achievements/${dan.uid}_ULTIMATE_BFF`).get()).exists);
    await waitFor(async () => (await db.doc(`achievements/${alice.uid}_PERFECT_SCORE`).get()).exists);
    await waitFor(async () => {
      const q = await db.collection("notifications").where("userId", "==", dan.uid).where("type", "==", "achievement").get();
      return q.size > 0;
    });
  });

  test("compareAttempts (versus mode)", async () => {
    const eve = await registeredUser("Eve");
    const r = await call(
      "submitAttempt",
      { quizId, answers: answers(4), participant: { displayName: "Eve", isAnonymous: false }, vsAttemptId: bobAttemptId },
      eve,
    );
    expect(r.vs).toMatchObject({ winner: "a", difference: 40 });
    const cmp = await call("compareAttempts", { attemptIdA: r.attemptId, attemptIdB: bobAttemptId }, eve);
    expect(cmp).toMatchObject({ winner: "a", difference: 40 });
    expect(cmp.b.score).toBe(40);
    const stranger = await registeredUser("Frank");
    await expectCallError(call("compareAttempts", { attemptIdA: r.attemptId, attemptIdB: bobAttemptId }, stranger), "PERMISSION_DENIED");
  });

  test("owner moderation hides and deletes attempts and recomputes stats", async () => {
    await waitFor(async () => (await db.doc(`leaderboards/all_${bob.uid}`).get()).exists);
    await expectCallError(call("ownerModerateAttempt", { attemptId: bobAttemptId, action: "hide" }, bob), "PERMISSION_DENIED");
    await call("ownerModerateAttempt", { attemptId: bobAttemptId, action: "hide" }, alice);
    expect((await db.doc(`quizzes/${quizId}/leaderboard/${bob.uid}`).get()).exists).toBe(false);
    await call("ownerModerateAttempt", { attemptId: bobAttemptId, action: "unhide" }, alice);
    expect((await db.doc(`quizzes/${quizId}/leaderboard/${bob.uid}`).get()).exists).toBe(true);
    const before = (await db.doc(`quizzes/${quizId}`).get()).get("stats.totalAttempts");
    await call("ownerModerateAttempt", { attemptId: bobAttemptId, action: "delete" }, alice);
    expect((await db.doc(`quizAttempts/${bobAttemptId}`).get()).exists).toBe(false);
    const quiz = await db.doc(`quizzes/${quizId}`).get();
    expect(quiz.get("stats.totalAttempts")).toBe(before - 1);
    expect(quiz.get("stats.lowestScore")).toBe(80);
    expect((await db.doc(`leaderboards/all_${bob.uid}`).get()).get("points")).toBe(0);
  });

  test("re-publishing can't change questions once there are attempts, but can change the title", async () => {
    const draft = await db.collection("drafts").where("publishedQuizId", "==", quizId).limit(1).get();
    const ref = draft.docs[0].ref;
    await ref.update({ title: "Renamed quiz" });
    expect((await call("publishQuiz", { draftId: ref.id }, alice)).quizId).toBe(quizId);
    expect((await db.doc(`quizzes/${quizId}`).get()).get("title")).toBe("Renamed quiz");
    const qs = (await ref.get()).get("questions");
    qs[0].correctOptionId = "a";
    await ref.update({ questions: qs });
    await expectCallError(call("publishQuiz", { draftId: ref.id }, alice), "FAILED_PRECONDITION");
  });

  test("recordShare counts shares", async () => {
    await call("recordShare", { quizId, channel: "whatsapp" }, alice);
    expect((await db.doc(`quizzes/${quizId}`).get()).get("stats.shares")).toBe(1);
    await expectCallError(call("recordShare", { quizId, channel: "fax" }, alice), "INVALID_ARGUMENT");
  });
});

describe("access rules", () => {
  test("private quiz requires the access key", async () => {
    const r = await publish(alice, { visibility: "private" });
    expect(r.accessKey).toMatch(/^[a-z2-9]{16}$/);
    expect(r.url).toContain(`?k=${r.accessKey}`);
    const p = await registeredUser("Priya");
    await expectCallError(call("getQuiz", { quizId: r.quizId }, p), "PERMISSION_DENIED");
    await expectCallError(call("getQuiz", { slug: r.slug, key: "aaaaaaaaaaaaaaaa" }, p), "PERMISSION_DENIED");
    await expectCallError(
      call("submitAttempt", { quizId: r.quizId, answers: answers(3), participant: { displayName: "P", isAnonymous: false } }, p),
      "PERMISSION_DENIED",
    );
    const asGuest = await call("getQuiz", { slug: r.slug, key: r.accessKey }, p);
    expect(asGuest.quiz.quizId).toBe(r.quizId);
    expect(asGuest).not.toHaveProperty("accessKey");
    expect((await call("getQuiz", { quizId: r.quizId }, alice)).accessKey).toBe(r.accessKey);
    const res = await call(
      "submitAttempt",
      { quizId: r.quizId, key: r.accessKey, answers: answers(3), participant: { displayName: "P", isAnonymous: false } },
      p,
    );
    expect(res.score).toBe(60);
    // Link preview without key doesn't leak the title.
    const html = await (await fetchQuizPage(`/q/${r.slug}`)).text();
    expect(html).toContain("A private FriendTrap quiz");
    expect(html).not.toContain("Alice");
    expect(html).not.toContain("How well do you know me?");
    const withKey = await fetchQuizPage(`/q/${r.slug}?k=${r.accessKey}`);
    expect(withKey.headers.get("cache-control")).toContain("no-store");
    expect(await withKey.text()).toContain("Take Alice&#39;s FriendTrap!");
  });

  test("disabled, expired and deleted quizzes", async () => {
    const owner = await registeredUser("Olga");
    const player = await registeredUser("Pat");
    const submit = (qid: string) =>
      call("submitAttempt", { quizId: qid, answers: answers(3), participant: { displayName: "Pat", isAnonymous: false } }, player);

    const d = await publish(owner);
    expect(await call("setQuizStatus", { quizId: d.quizId, active: false }, owner)).toEqual({ status: "disabled" });
    await expectCallError(call("setQuizStatus", { quizId: d.quizId, active: true }, player), "PERMISSION_DENIED");
    await expectCallError(call("getQuiz", { quizId: d.quizId }, player), "FAILED_PRECONDITION");
    await expectCallError(submit(d.quizId), "FAILED_PRECONDITION");
    expect((await call("getQuiz", { quizId: d.quizId }, owner)).quiz.status).toBe("disabled");
    expect((await fetchQuizPage(`/q/${d.slug}`)).status).toBe(404);
    expect(await call("setQuizStatus", { quizId: d.quizId, active: true }, owner)).toEqual({ status: "published" });
    expect((await submit(d.quizId)).score).toBe(60);

    const e = await publish(owner, { settings: { allowAnonymous: true, expiresAt: Date.now() + 60 * 60 * 1000 } });
    await db.doc(`quizzes/${e.quizId}`).update({ expiresAt: new Date(Date.now() - 1000) });
    await expectCallError(call("getQuiz", { quizId: e.quizId }, player), "FAILED_PRECONDITION");
    await expectCallError(submit(e.quizId), "FAILED_PRECONDITION");

    const x = await publish(owner);
    await expectCallError(call("deleteQuiz", { quizId: x.quizId }, player), "PERMISSION_DENIED");
    expect(await call("deleteQuiz", { quizId: x.quizId }, owner)).toEqual({ ok: true });
    await expectCallError(call("getQuiz", { quizId: x.quizId }, player), "NOT_FOUND");
    await expectCallError(submit(x.quizId), "NOT_FOUND");
    expect((await db.doc(`quizzes/${x.quizId}/secret/answerKey`).get()).exists).toBe(false);

    // Deleting a quiz with attempts removes them too.
    await call("deleteQuiz", { quizId: d.quizId }, owner);
    expect((await db.collection("quizAttempts").where("quizId", "==", d.quizId).get()).size).toBe(0);
  });

  test("free plan: 3 active quizzes and at most 20 questions", async () => {
    const o = await registeredUser("Fiona");
    for (let i = 0; i < 3; i++) await publish(o);
    const err = await expectCallError(call("publishQuiz", { draftId: await createDraft(o) }, o), "RESOURCE_EXHAUSTED");
    expect(JSON.stringify(err.details)).toContain("plan-limit");
    const o2 = await registeredUser("Gita");
    await expectCallError(call("publishQuiz", { draftId: await createDraft(o2, {}, 21) }, o2), "INVALID_ARGUMENT");
    // Premium (emulator test token) lifts both limits.
    expect((await call("verifyPurchase", { productId: "friendtrap_premium_monthly", purchaseToken: "test-premium-fiona" }, o)).plan).toBe("premium");
    await expectCallError(
      call("verifyPurchase", { productId: "friendtrap_premium_monthly", purchaseToken: "test-premium-fiona" }, o2),
      "PERMISSION_DENIED",
    );
    const r = await publish(o, {}, 30);
    expect(r.quizId).toBeTruthy();
  });

  test("anonymous guests can play; anonymous answers stay off leaderboards", async () => {
    const host = await registeredUser("Hana");
    const q = await publish(host);
    const guest = await signInAnonymously();
    const r = await call("submitAttempt", { quizId: q.quizId, answers: answers(5), participant: { isAnonymous: true } }, guest);
    expect(r.score).toBe(100);
    const attempt = await db.doc(`quizAttempts/${r.attemptId}`).get();
    expect(attempt.get("participantName")).toBe("Anonymous");
    expect(attempt.get("isGuest")).toBe(true);
    await waitFor(async () => (await db.doc(`quizAttempts/${r.attemptId}`).get()).get("processedAt"));
    expect((await db.doc(`quizzes/${q.quizId}/leaderboard/${guest.uid}`).get()).exists).toBe(false);
    expect((await db.collection("leaderboards").where("uid", "==", guest.uid).get()).size).toBe(0);

    // Named guests appear on the quiz leaderboard but never on global boards.
    const guest2 = await signInAnonymously();
    await call("submitAttempt", { quizId: q.quizId, answers: answers(1), participant: { displayName: "Guest Gal", isAnonymous: false } }, guest2);
    await waitFor(async () => (await db.doc(`quizzes/${q.quizId}/leaderboard/${guest2.uid}`).get()).exists);
    expect((await db.collection("leaderboards").where("uid", "==", guest2.uid).get()).size).toBe(0);

    // A quiz that disallows anonymous answers rejects them.
    const strict = await publish(host, { settings: { allowAnonymous: false } });
    await expectCallError(
      call("submitAttempt", { quizId: strict.quizId, answers: answers(2), participant: { isAnonymous: true } }, guest),
      "PERMISSION_DENIED",
    );
  });

  test("blocked users can't play the blocker's quizzes", async () => {
    const blocker = await registeredUser("Bea");
    const q = await publish(blocker);
    const mallory = await registeredUser("Mallory");
    await db.doc(`users/${blocker.uid}/blocked/${mallory.uid}`).set({ createdAt: new Date(), displayName: "Mallory" });
    await expectCallError(call("getQuiz", { quizId: q.quizId }, mallory), "PERMISSION_DENIED");
    await expectCallError(
      call("submitAttempt", { quizId: q.quizId, answers: answers(2), participant: { displayName: "M", isAnonymous: false } }, mallory),
      "PERMISSION_DENIED",
    );
  });

  test("rate limit: 10 reports per day", async () => {
    const q = await publish(await registeredUser("Ugo"));
    const reporter = await registeredUser("Rita");
    let firstId = "";
    for (let i = 0; i < 10; i++) {
      const r = await call("reportContent", { targetType: "quiz", targetId: q.quizId, reason: "spam" }, reporter);
      if (i === 0) firstId = r.reportId;
      expect(r.reportId).toBe(firstId); // repeat reports are idempotent
    }
    const err = await expectCallError(call("reportContent", { targetType: "quiz", targetId: q.quizId, reason: "spam" }, reporter), "RESOURCE_EXHAUSTED");
    expect(JSON.stringify(err.details)).toContain("rate-limit");
    expect((await db.doc(`quizzes/${q.quizId}`).get()).get("reportCount")).toBe(1);
  });

  test("rate limit: 30 submissions per hour", async () => {
    const player = await registeredUser("Sam");
    const hour = Math.floor(Date.now() / 3600000) * 3600000;
    await db.doc(`rateLimits/${player.uid}`).set({ submit: { windowStart: hour, count: 30 } });
    const q = await publish(await registeredUser("Tia"));
    await expectCallError(
      call("submitAttempt", { quizId: q.quizId, answers: answers(2), participant: { displayName: "Sam", isAnonymous: false } }, player),
      "RESOURCE_EXHAUSTED",
    );
    await db.doc(`rateLimits/${player.uid}`).set({ submit: { windowStart: hour - 3600000, count: 30 } });
    expect((await call("submitAttempt", { quizId: q.quizId, answers: answers(2), participant: { displayName: "Sam", isAnonymous: false } }, player)).score).toBe(40);
  });

  test("5 open reports from different users auto-hide a public quiz from Explore", async () => {
    const q = await publish(await registeredUser("Uma"));
    for (let i = 0; i < 5; i++) {
      const r = await registeredUser(`Rep${"abcde"[i]}`);
      await call("reportContent", { targetType: "quiz", targetId: q.quizId, reason: "inappropriate" }, r);
    }
    const quiz = await db.doc(`quizzes/${q.quizId}`).get();
    expect(quiz.get("exploreHidden")).toBe(true);
    expect(quiz.get("trendingScore")).toBeUndefined();
  });
});

describe("admin", () => {
  test("admin functions require the admin claim", async () => {
    await expectCallError(call("adminStats", {}, alice), "PERMISSION_DENIED");
    const admin = await signUp("admin");
    await auth.setCustomUserClaims(admin.uid, { admin: true });
    const a = await refreshToken(admin);
    const stats = await call("adminStats", {}, a);
    expect(stats.users.total).toBeGreaterThan(0);
    expect(stats.quizzes.published).toBeGreaterThan(0);
    const reports = await call("adminListReports", { status: "open", limit: 5 }, a);
    expect(reports.reports.length).toBeGreaterThan(0);
    const rep = reports.reports[0];
    await call("adminModerate", { reportId: rep.id, targetType: rep.targetType, targetId: rep.targetId, action: "dismiss" }, a);
    expect((await db.doc(`reports/${rep.id}`).get()).get("status")).toBe("dismissed");

    const qOwner = await registeredUser("Quinn");
    const q = await publish(qOwner);
    await call("adminModerate", { targetType: "quiz", targetId: q.quizId, action: "removeQuiz" }, a);
    await expectCallError(call("getQuiz", { quizId: q.quizId }, alice), "NOT_FOUND");
    await expectCallError(call("setQuizStatus", { quizId: q.quizId, active: true }, qOwner), "PERMISSION_DENIED");
    await call("adminModerate", { targetType: "quiz", targetId: q.quizId, action: "restoreQuiz" }, a);
    expect((await call("getQuiz", { quizId: q.quizId }, alice)).quiz.status).toBe("published");

    const bobDoc = await db.doc(`users/${bob.uid}`).get();
    const found = await call("adminSearchUsers", { query: bobDoc.get("username") }, a);
    expect(found.users.map((u: { uid: string }) => u.uid)).toContain(bob.uid);
    const byEmail = await call("adminSearchUsers", { query: bob.email }, a);
    expect(byEmail.users[0].uid).toBe(bob.uid);

    const victim = await registeredUser("Vic");
    await call("adminModerate", { targetType: "user", targetId: victim.uid, action: "disableUser" }, a);
    expect((await db.doc(`users/${victim.uid}`).get()).get("isActive")).toBe(false);
    expect((await auth.getUser(victim.uid)).disabled).toBe(true);
    await call("adminModerate", { targetType: "user", targetId: victim.uid, action: "enableUser" }, a);
    expect((await auth.getUser(victim.uid)).disabled).toBe(false);
  });
});

describe("account deletion", () => {
  test("deleteAccount removes the user's data and auth user", async () => {
    const u = await registeredUser("Zed");
    const q = await publish(u);
    const fan = await registeredUser("Fan");
    await call("submitAttempt", { quizId: q.quizId, answers: answers(3), participant: { displayName: "Fan", isAnonymous: false } }, fan);
    const other = await publish(await registeredUser("Ola"));
    await call("submitAttempt", { quizId: other.quizId, answers: answers(3), participant: { displayName: "Zed", isAnonymous: false } }, u);
    await waitFor(async () => (await db.doc(`leaderboards/all_${u.uid}`).get()).exists);
    const username = (await db.doc(`users/${u.uid}`).get()).get("username") as string;

    expect(await call("deleteAccount", {}, u)).toEqual({ ok: true });
    expect((await db.doc(`users/${u.uid}`).get()).exists).toBe(false);
    expect((await db.doc(`usernames/${username.toLowerCase()}`).get()).exists).toBe(false);
    expect((await db.doc(`quizzes/${q.quizId}`).get()).exists).toBe(false);
    expect((await db.collection("quizAttempts").where("participantId", "==", u.uid).get()).size).toBe(0);
    expect((await db.collection("quizAttempts").where("quizId", "==", q.quizId).get()).size).toBe(0);
    expect((await db.collection("drafts").where("ownerId", "==", u.uid).get()).size).toBe(0);
    expect((await db.collection("leaderboards").where("uid", "==", u.uid).get()).size).toBe(0);
    expect((await db.doc(`quizzes/${other.quizId}`).get()).get("stats.totalAttempts")).toBe(0);
    await expect(auth.getUser(u.uid)).rejects.toMatchObject({ code: "auth/user-not-found" });
  });
});
