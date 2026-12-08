/** Fixed-window rate limiting. State lives in rateLimits/{uid}.{action} and is updated inside a transaction. */
export type RateLimitAction = "submit" | "publish" | "report";

export interface RateLimitRule {
  limit: number;
  windowMs: number;
}

const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;

export const RATE_LIMITS: Readonly<Record<RateLimitAction, RateLimitRule>> = {
  submit: { limit: 30, windowMs: HOUR }, // 30 submissions / hour / uid
  publish: { limit: 20, windowMs: DAY }, // 20 publishes / day / uid
  report: { limit: 10, windowMs: DAY }, // 10 reports / day / uid
};

export interface WindowState {
  windowStart: number; // epoch ms of the window start
  count: number;
}

/** Start of the fixed window that contains `nowMs`. */
export function windowStartFor(nowMs: number, windowMs: number): number {
  if (windowMs <= 0) throw new RangeError("windowMs must be positive");
  return Math.floor(nowMs / windowMs) * windowMs;
}

export interface RateLimitDecision {
  allowed: boolean;
  next: WindowState;
  retryAfterMs: number;
  remaining: number;
}

/**
 * Decides whether one more action is allowed. When allowed, `next` is the state to persist;
 * when denied, `next` equals the current (normalised) state.
 */
export function consume(
  prev: WindowState | undefined | null,
  nowMs: number,
  rule: RateLimitRule,
): RateLimitDecision {
  const start = windowStartFor(nowMs, rule.windowMs);
  const current: WindowState =
    prev && prev.windowStart === start && Number.isFinite(prev.count) ? { ...prev } : { windowStart: start, count: 0 };
  const retryAfterMs = start + rule.windowMs - nowMs;
  if (current.count >= rule.limit) {
    return { allowed: false, next: current, retryAfterMs, remaining: 0 };
  }
  const next = { windowStart: start, count: current.count + 1 };
  return { allowed: true, next, retryAfterMs, remaining: rule.limit - next.count };
}
