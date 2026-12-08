import { db, FieldValue, Timestamp } from "../lib/firebase";
import { grantAchievements } from "../lib/achievements";
import { notify } from "../lib/notify";
import { millis } from "../lib/serialize";
import { rankEntries } from "../domain/leaderboard";
import { achievementsForWeeklyRank } from "../domain/achievements";
import {
  dailyStatsId,
  istDay,
  istDayRange,
  istWeekRange,
  previousDay,
  previousWeekAnchor,
  weeklyStatsId,
  weekPeriod,
} from "../domain/periods";

const countBetween = async (collection: string, field: string, start: number, end: number) =>
  (
    await db
      .collection(collection)
      .where(field, ">=", Timestamp.fromMillis(start))
      .where(field, "<", Timestamp.fromMillis(end))
      .count()
      .get()
  ).data().count;

/** Weekly digest for the IST ISO week that just ended (runs Monday 09:00 IST). */
export async function runWeeklyDigest(now: Date = new Date()) {
  const anchor = previousWeekAnchor(now);
  const period = weekPeriod(anchor);
  const { start, end } = istWeekRange(anchor);

  // Leaderboard ranking + Friendship Champion badges.
  const boardSnap = await db.collection("leaderboards").where("period", "==", period).orderBy("points", "desc").limit(100).get();
  const ranked = rankEntries(
    boardSnap.docs.map((d) => ({
      id: d.id,
      uid: d.get("uid") as string,
      points: (d.get("points") as number) ?? 0,
      perfectCount: (d.get("perfectCount") as number) ?? 0,
      updatedAtMs: millis(d.get("updatedAt")) ?? 0,
    })),
  );
  const champions: string[] = [];
  for (const e of ranked) {
    const isChampion = achievementsForWeeklyRank(e.rank).length > 0;
    await db.collection("leaderboards").doc(e.id).update({ rank: e.rank, ...(isChampion ? { badge: "FRIENDSHIP_CHAMPION" } : {}) });
    if (isChampion) {
      champions.push(e.uid);
      await grantAchievements(e.uid, achievementsForWeeklyRank(e.rank));
    }
    await notify({
      userId: e.uid,
      type: "weeklyLeaderboard",
      title: isChampion ? "You're a Friendship Champion! 🏆" : "Your weekly FriendTrap rank",
      message: `You finished #${e.rank} on last week's leaderboard with ${e.points} points.`,
    });
  }

  // Quiz of the Week: the top trending public quiz (not auto-hidden).
  const trending = await db
    .collection("quizzes")
    .where("visibility", "==", "public")
    .where("status", "==", "published")
    .orderBy("trendingScore", "desc")
    .limit(10)
    .get();
  const pick = trending.docs.find((d) => d.get("exploreHidden") !== true) ?? null;
  const previouslyFeatured = await db.collection("quizzes").where("featured", "==", true).get();
  const w = db.bulkWriter();
  for (const d of previouslyFeatured.docs) if (d.id !== pick?.id) void w.update(d.ref, { featured: false });
  if (pick) void w.update(pick.ref, { featured: true, featuredAt: FieldValue.serverTimestamp() });
  await w.close();

  const [newUsers, quizzesPublished, attempts] = await Promise.all([
    countBetween("users", "createdAt", start, end),
    countBetween("quizzes", "publishedAt", start, end),
    countBetween("quizAttempts", "completedAt", start, end),
  ]);
  const id = weeklyStatsId(anchor);
  const doc = {
    period,
    weekStart: Timestamp.fromMillis(start),
    weekEnd: Timestamp.fromMillis(end),
    newUsers,
    quizzesPublished,
    attempts,
    leaderboardSize: ranked.length,
    champions,
    quizOfTheWeek: pick?.id ?? null,
    generatedAt: FieldValue.serverTimestamp(),
  };
  await db.collection("stats").doc(id).set(doc);
  return { id, ...doc };
}

/** Daily KPIs for the IST day that just ended (runs 00:10 IST). */
export async function runDailyStats(now: Date = new Date()) {
  const day = previousDay(istDay(now));
  const { start, end } = istDayRange(day);
  const range = (field: string) => [Timestamp.fromMillis(start), Timestamp.fromMillis(end), field] as const;
  const [s, e] = range("");
  const [attemptsSnap, publishedSnap, starts, newUsers] = await Promise.all([
    db.collection("quizAttempts").where("completedAt", ">=", s).where("completedAt", "<", e).select("participantId", "score").get(),
    db.collection("quizzes").where("publishedAt", ">=", s).where("publishedAt", "<", e).select("ownerId").get(),
    countBetween("attemptStarts", "startedAt", start, end),
    countBetween("users", "createdAt", start, end),
  ]);
  const participants = new Set(attemptsSnap.docs.map((d) => d.get("participantId") as string));
  const active = new Set([...participants, ...publishedSnap.docs.map((d) => d.get("ownerId") as string)]);
  const attempts = attemptsSnap.size;
  const scores = attemptsSnap.docs.map((d) => (d.get("score") as number) ?? 0);
  const doc = {
    day,
    dau: active.size, // DAU proxy: distinct users who completed an attempt or published
    participants: participants.size,
    attempts,
    starts,
    completionRate: starts > 0 ? Math.round((attempts / starts) * 1000) / 1000 : null,
    quizzesPublished: publishedSnap.size,
    newUsers,
    averageScore: scores.length ? Math.round((scores.reduce((x, y) => x + y, 0) / scores.length) * 10) / 10 : null,
    generatedAt: FieldValue.serverTimestamp(),
  };
  const id = dailyStatsId(day);
  await db.collection("stats").doc(id).set(doc);
  return { id, ...doc };
}
