import { callable, requireAuth } from "../lib/callable";
import { db, FieldValue, Timestamp, DocumentSnapshot, DocumentData } from "../lib/firebase";
import { fail } from "../lib/errors";
import { checkRateLimit, rateLimitRef } from "../lib/rateLimit";
import { assertQuizAccess } from "../lib/quizAccess";
import { recomputeQuizStats, uncountAttemptFromBoards } from "../lib/quizOps";
import { millis } from "../lib/serialize";
import {
  parseAttemptIdReq,
  parseCompareAttempts,
  parseOwnerModerateAttempt,
  parseStartAttempt,
  parseSubmitAttempt,
} from "../domain/requests";
import { addScoreToStats, compareSummaries, CompareResult, CompareSummary, scoreAttempt } from "../domain/scoring";
import { categoryForScore } from "../domain/categories";
import { eligibleForQuizBoard } from "../domain/leaderboard";
import { PublicQuestion } from "../domain/quiz";

export const attemptIdFor = (quizId: string, uid: string) => `${quizId}_${uid}`;

function summary(attemptId: string, a: DocumentData): CompareSummary {
  const cat = categoryForScore(a.score as number);
  return {
    attemptId,
    participantName: a.participantName as string,
    participantPhoto: (a.participantPhoto as string | null) ?? null,
    score: a.score as number,
    correctAnswers: a.correctAnswers as number,
    totalQuestions: a.totalQuestions as number,
    category: cat.key,
    categoryLabel: cat.label,
  };
}

interface ResultInput {
  attemptId: string;
  attempt: DocumentData;
  quiz: DocumentData;
  answerKey: Record<string, string> | null;
  vs?: CompareResult;
}

/** AttemptResult. `review` is present only when the owner allows answer review (and only after submission). */
function attemptResult({ attemptId, attempt, quiz, answerKey, vs }: ResultInput): Record<string, unknown> {
  const cat = categoryForScore(attempt.score as number);
  const out: Record<string, unknown> = {
    attemptId,
    quizId: attempt.quizId,
    correctAnswers: attempt.correctAnswers,
    totalQuestions: attempt.totalQuestions,
    score: attempt.score,
    category: cat.key,
    categoryLabel: cat.label,
    quizTitle: quiz.title ?? attempt.quizTitle ?? "",
    ownerName: quiz.owner?.displayName ?? attempt.ownerName ?? "",
  };
  if (quiz.settings?.allowAnswerReview === true && answerKey) {
    const qids = ((quiz.questions as PublicQuestion[]) ?? []).map((q) => q.id);
    out.review = scoreAttempt(qids, answerKey, (attempt.answers as Record<string, string>) ?? {}).review;
  }
  if (vs) out.vs = vs;
  return out;
}

export const startAttempt = callable("startAttempt", async (req) => {
  const caller = requireAuth(req);
  const { quizId, key } = parseStartAttempt(req.data);
  const quizRef = db.collection("quizzes").doc(quizId);
  const startRef = db.collection("attemptStarts").doc(attemptIdFor(quizId, caller.uid));
  const startedAt = await db.runTransaction(async (tx) => {
    const quiz = await tx.get(quizRef);
    if (!quiz.exists) fail("not-found", "Quiz not found.");
    const [secret, blocked, attempt, start] = await Promise.all([
      quiz.get("visibility") === "private" ? tx.get(quizRef.collection("secret").doc("answerKey")) : Promise.resolve(null),
      tx.get(db.doc(`users/${quiz.get("ownerId")}/blocked/${caller.uid}`)),
      tx.get(db.collection("quizAttempts").doc(attemptIdFor(quizId, caller.uid))),
      tx.get(startRef),
    ]);
    assertQuizAccess({ quiz, secret, uid: caller.uid, key, nowMs: Date.now(), forPlay: true });
    if (blocked.exists) fail("permission-denied", "You can't take this quiz.", { reason: "blocked" });
    if (attempt.exists) fail("already-exists", "You've already taken this quiz.", { attemptId: attempt.id });
    if (start.exists) return millis(start.get("startedAt")) ?? Date.now();
    const now = Date.now();
    tx.create(startRef, { startedAt: Timestamp.fromMillis(now), uid: caller.uid, quizId });
    tx.update(quizRef, { "stats.starts": FieldValue.increment(1) });
    return now;
  });
  return { startedAt };
});

export const submitAttempt = callable("submitAttempt", async (req) => {
  const caller = requireAuth(req);
  const input = parseSubmitAttempt(req.data);
  const nowMs = Date.now();
  const attemptId = attemptIdFor(input.quizId, caller.uid);
  const quizRef = db.collection("quizzes").doc(input.quizId);
  const secretRef = quizRef.collection("secret").doc("answerKey");
  const attemptRef = db.collection("quizAttempts").doc(attemptId);
  const startRef = db.collection("attemptStarts").doc(attemptId);
  const userRef = db.collection("users").doc(caller.uid);

  const out = await db.runTransaction(async (tx) => {
    const [quiz, secret, existing, start, rate, user] = await Promise.all([
      tx.get(quizRef),
      tx.get(secretRef),
      tx.get(attemptRef),
      tx.get(startRef),
      tx.get(rateLimitRef(caller.uid)),
      tx.get(userRef),
    ]);
    if (!quiz.exists) fail("not-found", "Quiz not found.");
    const ownerId = quiz.get("ownerId") as string;
    const [blocked, vsSnap] = await Promise.all([
      tx.get(db.doc(`users/${ownerId}/blocked/${caller.uid}`)),
      input.vsAttemptId ? tx.get(db.collection("quizAttempts").doc(input.vsAttemptId)) : Promise.resolve(null),
    ]);
    assertQuizAccess({ quiz, secret, uid: caller.uid, key: input.key, nowMs, forPlay: true });
    if (blocked.exists) fail("permission-denied", "You can't take this quiz.", { reason: "blocked" });
    if (user.exists && user.get("isActive") === false) fail("permission-denied", "This account is disabled.");
    if (existing.exists) fail("already-exists", "You've already taken this quiz.", { attemptId });
    const settings = quiz.get("settings") ?? {};
    if (input.participant.isAnonymous && settings.allowAnonymous === false) {
      fail("permission-denied", "This quiz doesn't allow anonymous answers.", { reason: "anonymous-not-allowed" });
    }

    // Answers: every question answered exactly once, with one of its own options.
    const questions = (quiz.get("questions") as PublicQuestion[]) ?? [];
    const byId = new Map(questions.map((q) => [q.id, q]));
    for (const [qid, oid] of Object.entries(input.answers)) {
      const q = byId.get(qid);
      if (!q) fail("invalid-argument", "Answers don't match this quiz.", { field: "answers", questionId: qid });
      if (!q.options.some((o) => o.id === oid)) fail("invalid-argument", "Invalid option selected.", { field: "answers", questionId: qid });
    }
    if (Object.keys(input.answers).length !== questions.length) {
      fail("invalid-argument", "Answer every question before submitting.", { field: "answers" });
    }
    let vsDoc: DocumentSnapshot | null = null;
    if (input.vsAttemptId) {
      if (!vsSnap?.exists || vsSnap.get("quizId") !== input.quizId) {
        fail("invalid-argument", "That challenge isn't for this quiz.", { field: "vsAttemptId" });
      }
      vsDoc = vsSnap;
    }
    const writeRate = checkRateLimit(rate, "submit", nowMs);

    const answerKey = (secret.get("answers") as Record<string, string>) ?? {};
    const scored = scoreAttempt(questions.map((q) => q.id), answerKey, input.answers);
    const startedAtMs = millis(start.get("startedAt"));
    const durationSec = startedAtMs ? Math.max(0, Math.round((nowMs - startedAtMs) / 1000)) : null;
    const anonymous = input.participant.isAnonymous;
    const attempt = {
      attemptId,
      quizId: input.quizId,
      ownerId,
      participantId: caller.uid,
      participantName: anonymous ? "Anonymous" : input.participant.displayName,
      participantPhoto: anonymous ? null : input.participant.photoUrl,
      isAnonymous: anonymous,
      isGuest: caller.isGuest,
      hiddenFromLeaderboard: input.participant.hideFromLeaderboard,
      hiddenByOwner: false,
      answers: input.answers,
      correctAnswers: scored.correctAnswers,
      totalQuestions: scored.totalQuestions,
      score: scored.score,
      category: scored.category,
      quizTitle: quiz.get("title") as string,
      ownerName: (quiz.get("owner.displayName") as string) ?? "",
      startedAt: startedAtMs ? Timestamp.fromMillis(startedAtMs) : null,
      completedAt: FieldValue.serverTimestamp(),
      durationSec,
      vsAttemptId: input.vsAttemptId,
      ref: input.ref,
    };
    const stats = addScoreToStats(quiz.get("stats"), scored.score);
    writeRate(tx);
    tx.create(attemptRef, attempt);
    tx.update(quizRef, {
      "stats.totalAttempts": stats.totalAttempts,
      "stats.sumScore": stats.sumScore,
      "stats.averageScore": stats.averageScore,
      "stats.highestScore": stats.highestScore,
      "stats.lowestScore": stats.lowestScore,
      "stats.perfectScores": stats.perfectScores,
    });
    let vs: CompareResult | undefined;
    if (vsDoc) vs = compareSummaries(summary(attemptId, attempt), summary(vsDoc.id, vsDoc.data()!));
    return attemptResult({ attemptId, attempt, quiz: quiz.data()!, answerKey, vs });
  });
  return out;
});

async function loadAttemptForCaller(attemptId: string, uid: string) {
  const attempt = await db.collection("quizAttempts").doc(attemptId).get();
  if (!attempt.exists) fail("not-found", "Result not found.");
  const isParticipant = attempt.get("participantId") === uid;
  const isOwner = attempt.get("ownerId") === uid;
  return { attempt, isParticipant, isOwner };
}

export const getAttemptResult = callable("getAttemptResult", async (req) => {
  const caller = requireAuth(req);
  const { attemptId } = parseAttemptIdReq(req.data);
  const { attempt, isParticipant, isOwner } = await loadAttemptForCaller(attemptId, caller.uid);
  if (!isParticipant && !isOwner) fail("permission-denied", "You can't view this result.");
  const quizRef = db.collection("quizzes").doc(attempt.get("quizId") as string);
  const [quiz, secret] = await Promise.all([quizRef.get(), quizRef.collection("secret").doc("answerKey").get()]);
  let vs: CompareResult | undefined;
  const vsId = attempt.get("vsAttemptId") as string | null;
  if (vsId) {
    const other = await db.collection("quizAttempts").doc(vsId).get();
    if (other.exists) vs = compareSummaries(summary(attempt.id, attempt.data()!), summary(other.id, other.data()!));
  }
  return attemptResult({
    attemptId: attempt.id,
    attempt: attempt.data()!,
    quiz: quiz.data() ?? {},
    answerKey: (secret.get("answers") as Record<string, string>) ?? null,
    vs,
  });
});

export const compareAttempts = callable("compareAttempts", async (req) => {
  const caller = requireAuth(req);
  const { attemptIdA, attemptIdB } = parseCompareAttempts(req.data);
  const [a, b] = await Promise.all([
    db.collection("quizAttempts").doc(attemptIdA).get(),
    db.collection("quizAttempts").doc(attemptIdB).get(),
  ]);
  if (!a.exists || !b.exists) fail("not-found", "Result not found.");
  if (a.get("quizId") !== b.get("quizId")) fail("invalid-argument", "Both results must be for the same quiz.");
  const allowed =
    a.get("ownerId") === caller.uid || a.get("participantId") === caller.uid || b.get("participantId") === caller.uid;
  if (!allowed) fail("permission-denied", "You can't compare these results.");
  return compareSummaries(summary(a.id, a.data()!), summary(b.id, b.data()!));
});

export const ownerModerateAttempt = callable("ownerModerateAttempt", async (req) => {
  const caller = requireAuth(req);
  const { attemptId, action } = parseOwnerModerateAttempt(req.data);
  const { attempt, isOwner } = await loadAttemptForCaller(attemptId, caller.uid);
  if (!isOwner) fail("permission-denied", "Only the quiz owner can do that.");
  const quizId = attempt.get("quizId") as string;
  const participantId = attempt.get("participantId") as string;
  const boardRef = db.doc(`quizzes/${quizId}/leaderboard/${participantId}`);

  if (action === "delete") {
    await attempt.ref.delete();
    await boardRef.delete();
    await uncountAttemptFromBoards(attempt);
    await recomputeQuizStats(quizId);
    return { ok: true };
  }
  const hidden = action === "hide";
  await attempt.ref.update({ hiddenByOwner: hidden });
  const a: DocumentData = { ...attempt.data()!, hiddenByOwner: hidden };
  if (eligibleForQuizBoard({ isAnonymous: a.isAnonymous, hiddenFromLeaderboard: a.hiddenFromLeaderboard, hiddenByOwner: hidden })) {
    await boardRef.set({
      participantId,
      displayName: a.participantName,
      photoUrl: a.participantPhoto ?? null,
      score: a.score,
      correctAnswers: a.correctAnswers,
      totalQuestions: a.totalQuestions,
      completedAt: a.completedAt,
    });
  } else {
    await boardRef.delete();
  }
  await recomputeQuizStats(quizId);
  return { ok: true };
});
