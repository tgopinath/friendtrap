import { isNextDay } from "./periods";

export interface Streak {
  current: number;
  best: number;
  lastDay: string | null; // "YYYY-MM-DD" (IST)
}

/** Consecutive IST days with at least one completed attempt or publish. */
export function updateStreak(prev: Partial<Streak> | undefined | null, today: string): Streak {
  const current = prev?.current ?? 0;
  const best = prev?.best ?? 0;
  const lastDay = prev?.lastDay ?? null;
  if (lastDay === today) return { current: Math.max(current, 1), best: Math.max(best, current, 1), lastDay };
  if (lastDay && today < lastDay) return { current, best, lastDay }; // clock skew / out-of-order event
  const next = lastDay && isNextDay(lastDay, today) ? current + 1 : 1;
  return { current: next, best: Math.max(best, next), lastDay: today };
}
