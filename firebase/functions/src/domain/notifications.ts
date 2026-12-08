export type NotificationType =
  | "quizCompleted"
  | "perfectScore"
  | "milestone"
  | "achievement"
  | "weeklyLeaderboard";

export interface NotificationSettings {
  quizCompleted: boolean;
  perfectScore: boolean;
  milestones: boolean;
  achievements: boolean;
  weeklyLeaderboard: boolean;
}

export const DEFAULT_NOTIFICATION_SETTINGS: NotificationSettings = {
  quizCompleted: true,
  perfectScore: true,
  milestones: true,
  achievements: true,
  weeklyLeaderboard: true,
};

const SETTING_FOR_TYPE: Record<NotificationType, keyof NotificationSettings> = {
  quizCompleted: "quizCompleted",
  perfectScore: "perfectScore",
  milestone: "milestones",
  achievement: "achievements",
  weeklyLeaderboard: "weeklyLeaderboard",
};

/** Push is sent unless the user turned that category off. Missing settings default to on. */
export function shouldPush(type: NotificationType, settings: Partial<NotificationSettings> | undefined | null): boolean {
  const v = settings?.[SETTING_FOR_TYPE[type]];
  return v === undefined || v === null ? DEFAULT_NOTIFICATION_SETTINGS[SETTING_FOR_TYPE[type]] : v === true;
}

/** FCM error codes meaning the token will never work again and should be deleted. */
const PERMANENT_TOKEN_ERRORS = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
  "messaging/invalid-argument",
]);

export interface SendOutcome {
  success: boolean;
  errorCode?: string;
}

export function tokensToPrune(tokens: readonly string[], outcomes: readonly SendOutcome[]): string[] {
  return tokens.filter((_, i) => {
    const o = outcomes[i];
    return o && !o.success && o.errorCode !== undefined && PERMANENT_TOKEN_ERRORS.has(o.errorCode);
  });
}

/** Participant-count milestones that trigger a notification to the quiz owner. */
export const MILESTONES = [10, 25, 50, 100, 250, 500, 1000, 2500, 5000, 10000] as const;

/** The milestone crossed when a count goes from `prev` to `next`, if any (largest one). */
export function crossedMilestone(prev: number, next: number): number | null {
  let hit: number | null = null;
  for (const m of MILESTONES) if (prev < m && next >= m) hit = m;
  return hit;
}

export function chunk<T>(items: readonly T[], size: number): T[][] {
  const out: T[][] = [];
  for (let i = 0; i < items.length; i += size) out.push(items.slice(i, i + size));
  return out;
}
