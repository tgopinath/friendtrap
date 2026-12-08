import { callable, requireAuth } from "../lib/callable";
import { db, FieldValue, Timestamp, DocumentSnapshot } from "../lib/firebase";
import { fail } from "../lib/errors";
import { checkRateLimit, rateLimitRef } from "../lib/rateLimit";
import { planOf, requireActiveProfile } from "../lib/users";
import { grantAchievements } from "../lib/achievements";
import { assertQuizAccess, publicQuiz } from "../lib/quizAccess";
import { deleteQuizCompletely } from "../lib/quizOps";
import { toPlain } from "../lib/serialize";
import { linkHost } from "../lib/config";
import { parseGetQuiz, parsePublishQuiz, parseQuizIdOnly, parseSetQuizStatus } from "../domain/requests";
import { buildSearchKeywords, PublicQuestion, questionsChanged, validateDraftForPublish } from "../domain/quiz";
import { canActivateAnotherQuiz, PLAN_LIMITS } from "../domain/plan";
import { generateAccessKey, generateSlug, quizUrl } from "../domain/slug";
import { achievementsOnPublish } from "../domain/achievements";
import { updateStreak } from "../domain/streak";
import { istDay } from "../domain/periods";

const EMPTY_STATS = {
  totalAttempts: 0, starts: 0, linkClicks: 0, shares: 0, sumScore: 0,
  averageScore: 0, highestScore: 0, lowestScore: 0, perfectScores: 0,
};

function planLimitError(plan: string): never {
  fail("resource-exhausted", `Your ${plan} plan allows ${PLAN_LIMITS.free.maxActiveQuizzes} active quizzes. Go premium for unlimited quizzes.`, {
    reason: "plan-limit",
  });
}

export const publishQuiz = callable("publishQuiz", async (req) => {
  const caller = requireAuth(req);
  const { draftId } = parsePublishQuiz(req.data);
  const nowMs = Date.now();
  const userRef = db.collection("users").doc(caller.uid);
  const draftRef = db.collection("drafts").doc(draftId);
  const settingsRef = userRef.collection("private").doc("settings");

  const result = await db.runTransaction(async (tx) => {
    const [rate, user, draft, settings] = await Promise.all([
      tx.get(rateLimitRef(caller.uid)),
      tx.get(userRef),
      tx.get(draftRef),
      tx.get(settingsRef),
    ]);
    requireActiveProfile(user);
    if (!draft.exists) fail("not-found", "Draft not found.");
    if (draft.get("ownerId") !== caller.uid) fail("permission-denied", "That draft isn't yours.");
    const writeRate = checkRateLimit(rate, "publish", nowMs);

    const plan = planOf(user, nowMs);
    const v = validateDraftForPublish(draft.data(), plan, nowMs);
    if (!v.ok) fail("invalid-argument", "Your quiz needs a few fixes before publishing.", { reason: "validation", issues: v.issues });
    const q = v.value;

    const showProfile = settings.get("privacySettings.showProfileOnQuizzes") !== false;
    const owner = {
      displayName: user.get("displayName") as string,
      username: showProfile ? (user.get("username") as string) : null,
      photoUrl: showProfile ? ((user.get("photoUrl") as string | null) ?? null) : null,
    };
    const searchKeywords = buildSearchKeywords(q.title, owner.displayName, owner.username, q.category);
    const expiresAt = q.expiresAtMs ? Timestamp.fromMillis(q.expiresAtMs) : null;
    const content = {
      title: q.title,
      description: q.description,
      coverImage: q.coverImage,
      theme: q.theme,
      category: q.category,
      templateId: q.templateId,
      visibility: q.visibility,
      settings: q.settings,
      questions: q.questions,
      questionCount: q.questions.length,
      expiresAt,
      owner,
      searchKeywords,
      updatedAt: FieldValue.serverTimestamp(),
    };

    // ---- re-publish an existing quiz ----
    const existingId = draft.get("publishedQuizId") as string | undefined;
    if (existingId) {
      const quizRef = db.collection("quizzes").doc(existingId);
      const secretRef = quizRef.collection("secret").doc("answerKey");
      const [quiz, secret] = await Promise.all([tx.get(quizRef), tx.get(secretRef)]);
      if (quiz.exists) {
        if (quiz.get("ownerId") !== caller.uid) fail("permission-denied", "That quiz isn't yours.");
        if (quiz.get("status") === "removed") {
          fail("permission-denied", "This quiz was removed by moderation.", { reason: "removed" });
        }
        const attempts = (quiz.get("stats.totalAttempts") as number) ?? 0;
        const changed = questionsChanged(
          (quiz.get("questions") as PublicQuestion[]) ?? [],
          (secret.get("answers") as Record<string, string>) ?? {},
          q.questions,
          q.answers,
        );
        if (attempts > 0 && changed) {
          fail("failed-precondition", "Questions can't change after friends have answered. Create a new quiz instead.", {
            reason: "has-attempts",
          });
        }
        const accessKey =
          q.visibility === "private" ? ((secret.get("accessKey") as string | undefined) ?? generateAccessKey()) : null;
        writeRate(tx);
        tx.update(quizRef, content);
        tx.set(secretRef, { answers: q.answers, accessKey });
        tx.update(draftRef, { publishedQuizId: existingId });
        return { quizId: existingId, slug: quiz.get("slug") as string, accessKey, isNew: false, quizzesCreated: 0 };
      }
    }

    // ---- first publish ----
    const active = (user.get("stats.activeQuizzes") as number) ?? 0;
    if (!canActivateAnotherQuiz(plan, active)) planLimitError(plan);
    let slug = "";
    for (let i = 0; i < 5 && !slug; i++) {
      const candidate = generateSlug();
      const clash = await tx.get(db.collection("quizzes").where("slug", "==", candidate).limit(1));
      if (clash.empty) slug = candidate;
    }
    if (!slug) fail("failed-precondition", "Couldn't create a link. Please try again.");
    const quizRef = db.collection("quizzes").doc();
    const accessKey = q.visibility === "private" ? generateAccessKey() : null;
    const now = FieldValue.serverTimestamp();
    writeRate(tx);
    tx.create(quizRef, {
      ...content,
      quizId: quizRef.id,
      ownerId: caller.uid,
      slug,
      status: "published",
      createdAt: now,
      publishedAt: now,
      stats: EMPTY_STATS,
      reportCount: 0,
      featured: false,
      trendingScore: 0,
      exploreHidden: false,
    });
    tx.create(quizRef.collection("secret").doc("answerKey"), { answers: q.answers, accessKey });
    tx.update(draftRef, { publishedQuizId: quizRef.id });
    const quizzesCreated = ((user.get("stats.quizzesCreated") as number) ?? 0) + 1;
    tx.update(userRef, {
      "stats.quizzesCreated": FieldValue.increment(1),
      "stats.activeQuizzes": FieldValue.increment(1),
      streak: updateStreak(user.get("streak"), istDay(new Date(nowMs))),
    });
    return { quizId: quizRef.id, slug, accessKey, isNew: true, quizzesCreated };
  });

  if (result.isNew) await grantAchievements(caller.uid, achievementsOnPublish(result.quizzesCreated));
  const out: Record<string, unknown> = {
    quizId: result.quizId,
    slug: result.slug,
    url: quizUrl(linkHost(), result.slug, result.accessKey),
  };
  if (result.accessKey) out.accessKey = result.accessKey;
  return out;
});

export const setQuizStatus = callable("setQuizStatus", async (req) => {
  const caller = requireAuth(req);
  const { quizId, active } = parseSetQuizStatus(req.data);
  const quizRef = db.collection("quizzes").doc(quizId);
  const userRef = db.collection("users").doc(caller.uid);
  const status = await db.runTransaction(async (tx) => {
    const [quiz, user] = await Promise.all([tx.get(quizRef), tx.get(userRef)]);
    if (!quiz.exists) fail("not-found", "Quiz not found.");
    if (quiz.get("ownerId") !== caller.uid) fail("permission-denied", "That quiz isn't yours.");
    const current = quiz.get("status") as string;
    if (current === "removed") fail("permission-denied", "This quiz was removed by moderation.", { reason: "removed" });
    if (active && current === "disabled") {
      requireActiveProfile(user);
      const plan = planOf(user, Date.now());
      if (!canActivateAnotherQuiz(plan, (user.get("stats.activeQuizzes") as number) ?? 0)) planLimitError(plan);
      tx.update(quizRef, { status: "published", updatedAt: FieldValue.serverTimestamp() });
      tx.update(userRef, { "stats.activeQuizzes": FieldValue.increment(1) });
      return "published";
    }
    if (!active && current === "published") {
      tx.update(quizRef, { status: "disabled", updatedAt: FieldValue.serverTimestamp() });
      if (user.exists) tx.update(userRef, { "stats.activeQuizzes": FieldValue.increment(-1) });
      return "disabled";
    }
    return current;
  });
  return { status };
});

export const deleteQuiz = callable("deleteQuiz", async (req) => {
  const caller = requireAuth(req);
  const { quizId } = parseQuizIdOnly(req.data);
  const quizRef = db.collection("quizzes").doc(quizId);
  const userRef = db.collection("users").doc(caller.uid);
  await db.runTransaction(async (tx) => {
    const [quiz, user] = await Promise.all([tx.get(quizRef), tx.get(userRef)]);
    if (!quiz.exists) fail("not-found", "Quiz not found.");
    if (quiz.get("ownerId") !== caller.uid) fail("permission-denied", "That quiz isn't yours.");
    if (quiz.get("status") === "published" && user.exists) {
      tx.update(userRef, { "stats.activeQuizzes": FieldValue.increment(-1) });
    }
    // Mark first so concurrent submissions fail while the cascade runs.
    tx.update(quizRef, { status: "removed", deletedAt: FieldValue.serverTimestamp() });
  });
  const drafts = await db.collection("drafts").where("ownerId", "==", caller.uid).where("publishedQuizId", "==", quizId).get();
  await Promise.all(drafts.docs.map((d) => d.ref.update({ publishedQuizId: FieldValue.delete() })));
  await deleteQuizCompletely(quizId);
  return { ok: true };
});

async function findQuiz(quizId: string | null, slug: string | null): Promise<DocumentSnapshot | null> {
  if (quizId) {
    const s = await db.collection("quizzes").doc(quizId).get();
    return s.exists ? s : null;
  }
  const q = await db.collection("quizzes").where("slug", "==", slug).limit(1).get();
  return q.empty ? null : q.docs[0];
}

export const getQuiz = callable("getQuiz", async (req) => {
  const caller = requireAuth(req);
  const input = parseGetQuiz(req.data);
  const quiz = await findQuiz(input.quizId, input.slug);
  if (!quiz) fail("not-found", "Quiz not found.");
  const ownerId = quiz.get("ownerId") as string;
  const [secret, blocked, attempt] = await Promise.all([
    quiz.get("visibility") === "private" ? quiz.ref.collection("secret").doc("answerKey").get() : Promise.resolve(null),
    db.doc(`users/${ownerId}/blocked/${caller.uid}`).get(),
    db.collection("quizAttempts").doc(`${quiz.id}_${caller.uid}`).get(),
  ]);
  assertQuizAccess({ quiz, secret, uid: caller.uid, key: input.key, nowMs: Date.now(), forPlay: false });
  if (blocked.exists) fail("permission-denied", "You can't take this quiz.", { reason: "blocked" });
  const out: Record<string, unknown> = { quiz: toPlain(publicQuiz(quiz)) };
  if (attempt.exists) out.alreadyAttemptedId = attempt.id;
  // Only the owner gets the private-link access key back (to re-share the link).
  if (ownerId === caller.uid) {
    const key = secret ?? (await quiz.ref.collection("secret").doc("answerKey").get());
    out.accessKey = (key.get("accessKey") as string | null | undefined) ?? null;
  }
  return out;
});
