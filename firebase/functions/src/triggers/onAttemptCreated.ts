import { onDocumentCreated } from "firebase-functions/v2/firestore";
import { logger } from "firebase-functions";
import { REGION } from "../lib/config";
import { db, FieldValue } from "../lib/firebase";
import { grantAchievements } from "../lib/achievements";
import { notify } from "../lib/notify";
import { millis } from "../lib/serialize";
import { applyAttemptToBoard, eligibleForGlobalBoards, eligibleForQuizBoard } from "../domain/leaderboard";
import { istDay, periodsFor } from "../domain/periods";
import { updateStreak } from "../domain/streak";
import { trendingScore } from "../domain/quiz";
import { achievementsForOwner, achievementsForParticipant } from "../domain/achievements";
import { crossedMilestone } from "../domain/notifications";

/**
 * Fan-out after a submission: per-quiz leaderboard, global leaderboards (all / ISO week / month, IST),
 * user stats + streak, trending score, achievements, inbox + FCM notifications and milestones.
 * Idempotent: the attempt is marked `processedAt` inside the transaction, so retries are no-ops.
 */
export const onAttemptCreated = onDocumentCreated({ document: "quizAttempts/{attemptId}", region: REGION, retry: false }, async (event) => {
  const attemptId = event.params.attemptId;
  const attemptRef = db.collection("quizAttempts").doc(attemptId);

  const ctx = await db.runTransaction(async (tx) => {
    const attempt = await tx.get(attemptRef);
    if (!attempt.exists || attempt.get("processedAt")) return null;
    const a = attempt.data()!;
    const quizRef = db.collection("quizzes").doc(a.quizId as string);
    const ownerRef = db.collection("users").doc(a.ownerId as string);
    const participantRef = db.collection("users").doc(a.participantId as string);
    const settingsRef = participantRef.collection("private").doc("settings");
    const [quiz, owner, participant, settings] = await Promise.all([
      tx.get(quizRef),
      tx.get(ownerRef),
      tx.get(participantRef),
      tx.get(settingsRef),
    ]);
    const completedAt = millis(a.completedAt) ?? Date.now();
    const completed = new Date(completedAt);
    const isRegistered = participant.exists && participant.get("isActive") !== false && a.isGuest !== true;
    const global = eligibleForGlobalBoards({
      isRegistered,
      isAnonymous: a.isAnonymous === true,
      hideFromLeaderboard: a.hiddenFromLeaderboard === true,
      hideFromLeaderboardsSetting: settings.get("privacySettings.hideFromLeaderboards") === true,
    });
    const periods = global ? periodsFor(completed) : [];
    const boardRefs = periods.map((p) => db.collection("leaderboards").doc(`${p}_${a.participantId}`));
    const boards = await Promise.all(boardRefs.map((r) => tx.get(r)));

    // ---- writes ----
    tx.update(attemptRef, { processedAt: FieldValue.serverTimestamp(), countedInLeaderboards: global, periods });

    if (quiz.exists && eligibleForQuizBoard({
      isAnonymous: a.isAnonymous === true,
      hiddenFromLeaderboard: a.hiddenFromLeaderboard === true,
      hiddenByOwner: a.hiddenByOwner === true,
    })) {
      tx.set(quizRef.collection("leaderboard").doc(a.participantId as string), {
        participantId: a.participantId,
        displayName: a.participantName,
        photoUrl: a.participantPhoto ?? null,
        score: a.score,
        correctAnswers: a.correctAnswers,
        totalQuestions: a.totalQuestions,
        completedAt: a.completedAt,
      });
    }
    if (quiz.exists && quiz.get("status") === "published" && quiz.get("exploreHidden") !== true) {
      tx.update(quizRef, {
        trendingScore: trendingScore(quiz.get("stats") ?? {}, millis(quiz.get("publishedAt")) ?? completedAt, Date.now()),
      });
    }
    let ownerTotalParticipants = 0;
    if (owner.exists) {
      ownerTotalParticipants = ((owner.get("stats.totalParticipants") as number) ?? 0) + 1;
      tx.update(ownerRef, { "stats.totalParticipants": FieldValue.increment(1) });
    }
    if (participant.exists) {
      tx.update(participantRef, {
        "stats.attemptsMade": FieldValue.increment(1),
        "stats.perfectScores": FieldValue.increment(a.score === 100 ? 1 : 0),
        streak: updateStreak(participant.get("streak"), istDay(completed)),
      });
    }
    boards.forEach((snap, i) => {
      const totals = applyAttemptToBoard(snap.data(), a.score as number);
      tx.set(boardRefs[i], {
        period: periods[i],
        uid: a.participantId,
        displayName: participant.get("displayName") ?? a.participantName,
        username: participant.get("username") ?? null,
        photoUrl: participant.get("photoUrl") ?? null,
        ...totals,
        updatedAt: FieldValue.serverTimestamp(),
      }, { merge: true });
    });
    return {
      a,
      ownerExists: owner.exists,
      participantExists: participant.exists && a.isGuest !== true,
      ownerTotalParticipants,
      quizTotalAttempts: (quiz.get("stats.totalAttempts") as number) ?? 0,
      quizTitle: (quiz.get("title") as string) ?? (a.quizTitle as string) ?? "your quiz",
    };
  });
  if (!ctx) return;

  const { a } = ctx;
  const score = a.score as number;
  const who = a.isAnonymous ? "Someone" : (a.participantName as string);
  try {
    if (ctx.ownerExists) {
      await notify({
        userId: a.ownerId,
        type: "quizCompleted",
        title: "Someone took your FriendTrap!",
        message: `${who} scored ${score}% on "${ctx.quizTitle}".`,
        quizId: a.quizId,
        attemptId,
      });
      if (score === 100) {
        await notify({
          userId: a.ownerId,
          type: "perfectScore",
          title: "Perfect score! 🏆",
          message: `${who} knows you perfectly: 100% on "${ctx.quizTitle}".`,
          quizId: a.quizId,
          attemptId,
        });
      }
      const milestone = crossedMilestone(ctx.quizTotalAttempts - 1, ctx.quizTotalAttempts);
      if (milestone) {
        await notify({
          userId: a.ownerId,
          type: "milestone",
          title: `${milestone} friends played!`,
          message: `"${ctx.quizTitle}" just reached ${milestone} participants.`,
          quizId: a.quizId,
        });
      }
      await grantAchievements(a.ownerId, achievementsForOwner({
        ownerTotalParticipants: ctx.ownerTotalParticipants,
        quizTotalAttempts: ctx.quizTotalAttempts,
        score,
      }));
    }
    if (ctx.participantExists) await grantAchievements(a.participantId, achievementsForParticipant(score));
  } catch (err) {
    logger.error("post-attempt fan-out failed", { attemptId, err: String(err) });
    throw err;
  }
});
