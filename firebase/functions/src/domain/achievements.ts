export const ACHIEVEMENT_TYPES = [
  "FIRST_QUIZ",
  "FIRST_10",
  "HUNDRED",
  "ULTIMATE_BFF",
  "QUIZ_MASTER",
  "PERFECT_SCORE",
  "VIRAL_CREATOR",
  "FRIENDSHIP_CHAMPION",
] as const;
export type AchievementType = (typeof ACHIEVEMENT_TYPES)[number];

export const ACHIEVEMENT_INFO: Readonly<Record<AchievementType, { title: string; description: string }>> = {
  FIRST_QUIZ: { title: "First Trap Set", description: "You published your first quiz." },
  FIRST_10: { title: "Squad Goals", description: "10 friends took your quizzes." },
  HUNDRED: { title: "Century Club", description: "100 friends took your quizzes." },
  ULTIMATE_BFF: { title: "Ultimate BFF", description: "You scored 100% on a friend's quiz." },
  QUIZ_MASTER: { title: "Quiz Master", description: "You published 5 quizzes." },
  PERFECT_SCORE: { title: "Perfect Match", description: "A friend scored 100% on your quiz." },
  VIRAL_CREATOR: { title: "Viral Creator", description: "One of your quizzes reached 50 participants." },
  FRIENDSHIP_CHAMPION: { title: "Friendship Champion", description: "Top 3 on a weekly leaderboard." },
};

export const THRESHOLDS = {
  FIRST_10: 10,
  HUNDRED: 100,
  QUIZ_MASTER: 5,
  VIRAL_CREATOR: 50,
  CHAMPION_RANK: 3,
} as const;

/** After a publish: owner's total published quiz count (including this one). */
export function achievementsOnPublish(quizzesCreated: number): AchievementType[] {
  const out: AchievementType[] = [];
  if (quizzesCreated >= 1) out.push("FIRST_QUIZ");
  if (quizzesCreated >= THRESHOLDS.QUIZ_MASTER) out.push("QUIZ_MASTER");
  return out;
}

export interface OwnerAttemptContext {
  ownerTotalParticipants: number; // after counting this attempt
  quizTotalAttempts: number; // after counting this attempt
  score: number;
}

/** Owner achievements unlocked by an attempt on one of their quizzes. */
export function achievementsForOwner(ctx: OwnerAttemptContext): AchievementType[] {
  const out: AchievementType[] = [];
  if (ctx.ownerTotalParticipants >= THRESHOLDS.FIRST_10) out.push("FIRST_10");
  if (ctx.ownerTotalParticipants >= THRESHOLDS.HUNDRED) out.push("HUNDRED");
  if (ctx.quizTotalAttempts >= THRESHOLDS.VIRAL_CREATOR) out.push("VIRAL_CREATOR");
  if (ctx.score === 100) out.push("PERFECT_SCORE");
  return out;
}

/** Participant achievements unlocked by their own attempt. */
export function achievementsForParticipant(score: number): AchievementType[] {
  return score === 100 ? ["ULTIMATE_BFF"] : [];
}

/** Weekly digest: 1-based rank on the weekly leaderboard. */
export function achievementsForWeeklyRank(rank: number): AchievementType[] {
  return rank >= 1 && rank <= THRESHOLDS.CHAMPION_RANK ? ["FRIENDSHIP_CHAMPION"] : [];
}

/** Filters out achievements already held. */
export function newlyUnlocked(candidates: readonly AchievementType[], held: Iterable<string>): AchievementType[] {
  const h = new Set(held);
  return [...new Set(candidates)].filter((c) => !h.has(c));
}

export function achievementDocId(uid: string, type: AchievementType): string {
  return `${uid}_${type}`;
}
