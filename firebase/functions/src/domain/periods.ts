/**
 * Leaderboard periods and IST calendar helpers. India Standard Time is UTC+05:30 with no DST,
 * so a fixed offset is exact.
 */
export const IST_OFFSET_MS = (5 * 60 + 30) * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;

const pad = (n: number, w = 2) => String(n).padStart(w, "0");

/** A Date whose UTC fields equal the IST wall-clock fields of `d`. */
function istWall(d: Date): Date {
  return new Date(d.getTime() + IST_OFFSET_MS);
}

/** "YYYY-MM-DD" in IST. */
export function istDay(d: Date): string {
  const w = istWall(d);
  return `${w.getUTCFullYear()}-${pad(w.getUTCMonth() + 1)}-${pad(w.getUTCDate())}`;
}

/** The IST day before `day` ("YYYY-MM-DD"). */
export function previousDay(day: string): string {
  const ms = Date.parse(`${day}T00:00:00Z`);
  if (Number.isNaN(ms)) throw new RangeError(`bad day ${day}`);
  const p = new Date(ms - DAY_MS);
  return `${p.getUTCFullYear()}-${pad(p.getUTCMonth() + 1)}-${pad(p.getUTCDate())}`;
}

/** Consecutive-day check for streaks. */
export function isNextDay(prevDay: string, day: string): boolean {
  return previousDay(day) === prevDay;
}

export interface IsoWeek {
  year: number;
  week: number;
}

/** ISO-8601 week (Monday start, week 1 contains the first Thursday) of the IST calendar date of `d`. */
export function isoWeekIST(d: Date): IsoWeek {
  const w = istWall(d);
  const date = new Date(Date.UTC(w.getUTCFullYear(), w.getUTCMonth(), w.getUTCDate()));
  const dayNum = date.getUTCDay() || 7; // Mon=1..Sun=7
  date.setUTCDate(date.getUTCDate() + 4 - dayNum); // Thursday of this week
  const year = date.getUTCFullYear();
  const yearStart = Date.UTC(year, 0, 1);
  const week = Math.ceil(((date.getTime() - yearStart) / DAY_MS + 1) / 7);
  return { year, week };
}

/** Leaderboard period keys: `all`, `w2026-49`, `m2026-12`. */
export function weekPeriod(d: Date): string {
  const { year, week } = isoWeekIST(d);
  return `w${year}-${pad(week)}`;
}

export function monthPeriod(d: Date): string {
  const w = istWall(d);
  return `m${w.getUTCFullYear()}-${pad(w.getUTCMonth() + 1)}`;
}

export const ALL_TIME_PERIOD = "all";

export function periodsFor(d: Date): string[] {
  return [ALL_TIME_PERIOD, weekPeriod(d), monthPeriod(d)];
}

/** stats doc ids: `daily-YYYY-MM-DD`, `weekly-YYYY-Www`. */
export function dailyStatsId(day: string): string {
  return `daily-${day}`;
}

export function weeklyStatsId(d: Date): string {
  const { year, week } = isoWeekIST(d);
  return `weekly-${year}-W${pad(week)}`;
}

/** UTC epoch-ms range [start, end) covering the IST calendar day "YYYY-MM-DD". */
export function istDayRange(day: string): { start: number; end: number } {
  const midnightUtc = Date.parse(`${day}T00:00:00Z`);
  if (Number.isNaN(midnightUtc)) throw new RangeError(`bad day ${day}`);
  const start = midnightUtc - IST_OFFSET_MS;
  return { start, end: start + DAY_MS };
}

/** UTC epoch-ms range [start, end) of the IST ISO week (Mon 00:00 IST .. next Mon 00:00 IST) containing `d`. */
export function istWeekRange(d: Date): { start: number; end: number } {
  const w = istWall(d);
  const dayNum = w.getUTCDay() || 7;
  const mondayWall = Date.UTC(w.getUTCFullYear(), w.getUTCMonth(), w.getUTCDate()) - (dayNum - 1) * DAY_MS;
  const start = mondayWall - IST_OFFSET_MS;
  return { start, end: start + 7 * DAY_MS };
}

/** A moment inside the IST week before the one containing `d` (used by the Monday digest). */
export function previousWeekAnchor(d: Date): Date {
  return new Date(istWeekRange(d).start - DAY_MS);
}
