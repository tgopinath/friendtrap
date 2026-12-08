import { onSchedule } from "firebase-functions/v2/scheduler";
import { logger } from "firebase-functions";
import { REGION } from "../lib/config";
import { runDailyStats, runWeeklyDigest } from "./digest";

/** Monday 09:00 IST. */
export const weeklyDigest = onSchedule(
  { schedule: "0 9 * * 1", timeZone: "Asia/Kolkata", region: REGION, timeoutSeconds: 540 },
  async () => {
    const r = await runWeeklyDigest(new Date());
    logger.info("weekly digest written", { id: r.id, champions: r.champions.length });
  },
);

/** Every day 00:10 IST. */
export const dailyStats = onSchedule({ schedule: "10 0 * * *", timeZone: "Asia/Kolkata", region: REGION }, async () => {
  const r = await runDailyStats(new Date());
  logger.info("daily stats written", { id: r.id, attempts: r.attempts });
});
