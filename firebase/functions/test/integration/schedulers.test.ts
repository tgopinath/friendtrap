import { db, waitFor } from "./helpers";
import { runDailyStats, runWeeklyDigest } from "../../src/scheduled/digest";
import { istDay, istDayRange, previousDay, previousWeekAnchor, weekPeriod } from "../../src/domain/periods";
import { Timestamp } from "../../src/lib/firebase";

describe("scheduled jobs (run directly against the emulator)", () => {
  test("weeklyDigest ranks last week, crowns top 3 and writes stats", async () => {
    const now = new Date();
    const period = weekPeriod(previousWeekAnchor(now));
    const uids = ["wk_u1", "wk_u2", "wk_u3", "wk_u4"].map((u) => `${u}_${Date.now()}`);
    const points = [300, 500, 300, 100];
    await Promise.all(
      uids.map((uid, i) =>
        db.doc(`leaderboards/${period}_${uid}`).set({
          period, uid, displayName: uid, points: points[i], perfectCount: i === 2 ? 1 : 0, quizzesPlayed: 1, bestScore: 100,
          updatedAt: Timestamp.fromMillis(1000 + i),
        }),
      ),
    );
    const r = await runWeeklyDigest(now);
    expect(r.period).toBe(period);
    const rank = async (uid: string) => (await db.doc(`leaderboards/${period}_${uid}`).get()).data()!;
    expect((await rank(uids[1])).rank).toBe(1);
    expect((await rank(uids[2])).rank).toBe(2); // tie on points broken by perfectCount
    expect((await rank(uids[0])).rank).toBe(3);
    expect((await rank(uids[3])).badge).toBeUndefined();
    for (const uid of uids.slice(0, 3)) {
      expect((await rank(uid)).badge).toBe("FRIENDSHIP_CHAMPION");
      expect((await db.doc(`achievements/${uid}_FRIENDSHIP_CHAMPION`).get()).exists).toBe(true);
    }
    const notes = await db.collection("notifications").where("userId", "==", uids[3]).where("type", "==", "weeklyLeaderboard").get();
    expect(notes.size).toBe(1);
    expect((await db.doc(`stats/${r.id}`).get()).get("champions")).toEqual(expect.arrayContaining(uids.slice(0, 3)));
  });

  test("dailyStats aggregates yesterday (IST)", async () => {
    const now = new Date();
    const day = previousDay(istDay(now));
    const { start } = istDayRange(day);
    const at = Timestamp.fromMillis(start + 3600000);
    const tag = Date.now();
    await db.doc(`quizAttempts/ds_${tag}_1`).set({ quizId: "dsq", participantId: `p1_${tag}`, score: 80, completedAt: at });
    await db.doc(`quizAttempts/ds_${tag}_2`).set({ quizId: "dsq", participantId: `p2_${tag}`, score: 40, completedAt: at });
    await db.doc(`attemptStarts/ds_${tag}_1`).set({ uid: `p1_${tag}`, quizId: "dsq", startedAt: at });
    const r = await runDailyStats(now);
    expect(r.id).toBe(`daily-${day}`);
    expect(r.attempts).toBeGreaterThanOrEqual(2);
    expect(r.dau).toBeGreaterThanOrEqual(2);
    const doc = await waitFor(async () => {
      const s = await db.doc(`stats/daily-${day}`).get();
      return s.exists ? s : null;
    });
    expect(doc.get("starts")).toBeGreaterThanOrEqual(1);
  });
});
