import { callable, requireAuth } from "../lib/callable";
import { db, FieldValue } from "../lib/firebase";
import { fail } from "../lib/errors";
import { checkRateLimit, rateLimitRef } from "../lib/rateLimit";
import { parseRecordShare, parseReportContent } from "../domain/requests";
import { shouldAutoHide } from "../domain/quiz";

export const recordShare = callable("recordShare", async (req) => {
  const caller = requireAuth(req);
  const { quizId, channel } = parseRecordShare(req.data);
  const quizRef = db.collection("quizzes").doc(quizId);
  const [quiz, attempt] = await Promise.all([
    quizRef.get(),
    db.collection("quizAttempts").doc(`${quizId}_${caller.uid}`).get(),
  ]);
  if (!quiz.exists || quiz.get("status") !== "published") fail("not-found", "Quiz not found.");
  const isOwner = quiz.get("ownerId") === caller.uid;
  // Private quizzes can be shared (and counted) only by the owner or someone who took it.
  if (quiz.get("visibility") === "private" && !isOwner && !attempt.exists) {
    fail("permission-denied", "You can't share this quiz.");
  }
  await quizRef.update({ "stats.shares": FieldValue.increment(1), [`shareChannels.${channel}`]: FieldValue.increment(1) });
  return { ok: true };
});

export const reportContent = callable("reportContent", async (req) => {
  const caller = requireAuth(req);
  const input = parseReportContent(req.data);
  if (input.targetType === "user" && input.targetId === caller.uid) fail("invalid-argument", "You can't report yourself.");
  const targetRef =
    input.targetType === "quiz" ? db.collection("quizzes").doc(input.targetId) : db.collection("users").doc(input.targetId);
  const existingQuery = db
    .collection("reports")
    .where("reporterId", "==", caller.uid)
    .where("targetType", "==", input.targetType)
    .where("targetId", "==", input.targetId)
    .where("status", "==", "open")
    .limit(1);
  const openForTarget = db
    .collection("reports")
    .where("targetType", "==", input.targetType)
    .where("targetId", "==", input.targetId)
    .where("status", "==", "open");

  const reportId = await db.runTransaction(async (tx) => {
    const [rate, target, mine, open] = await Promise.all([
      tx.get(rateLimitRef(caller.uid)),
      tx.get(targetRef),
      tx.get(existingQuery),
      tx.get(openForTarget.select()),
    ]);
    const writeRate = checkRateLimit(rate, "report", Date.now());
    if (!target.exists || (input.targetType === "quiz" && target.get("status") === "removed")) {
      fail("not-found", "That content no longer exists.");
    }
    writeRate(tx);
    // One open report per reporter per target: repeat reports are idempotent.
    if (!mine.empty) return mine.docs[0].id;
    const ref = db.collection("reports").doc();
    tx.create(ref, {
      reporterId: caller.uid,
      targetType: input.targetType,
      targetId: input.targetId,
      reason: input.reason,
      details: input.details,
      createdAt: FieldValue.serverTimestamp(),
      status: "open",
    });
    if (input.targetType === "quiz") {
      const update: Record<string, unknown> = { reportCount: FieldValue.increment(1) };
      if (shouldAutoHide(target.get("visibility") as string, open.size + 1)) {
        update.exploreHidden = true;
        update.trendingScore = FieldValue.delete(); // drops it from Explore's trendingScore-ordered queries
      }
      tx.update(targetRef, update);
    }
    return ref.id;
  });
  return { reportId };
});
