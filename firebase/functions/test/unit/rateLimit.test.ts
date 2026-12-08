import { consume, RATE_LIMITS, windowStartFor } from "../../src/domain/rateLimit";

const HOUR = 3600000;

describe("rate limit windows", () => {
  it("computes fixed window starts", () => {
    expect(windowStartFor(0, HOUR)).toBe(0);
    expect(windowStartFor(HOUR - 1, HOUR)).toBe(0);
    expect(windowStartFor(HOUR, HOUR)).toBe(HOUR);
    expect(windowStartFor(5 * HOUR + 123, HOUR)).toBe(5 * HOUR);
    expect(() => windowStartFor(1, 0)).toThrow();
  });
  it("matches the contract limits", () => {
    expect(RATE_LIMITS.submit).toEqual({ limit: 30, windowMs: HOUR });
    expect(RATE_LIMITS.publish).toEqual({ limit: 20, windowMs: 24 * HOUR });
    expect(RATE_LIMITS.report).toEqual({ limit: 10, windowMs: 24 * HOUR });
  });
  it("allows up to the limit then denies within the window", () => {
    const rule = { limit: 3, windowMs: HOUR };
    let state = undefined as undefined | { windowStart: number; count: number };
    const now = 10 * HOUR + 5;
    for (let i = 0; i < 3; i++) {
      const d = consume(state, now + i, rule);
      expect(d.allowed).toBe(true);
      expect(d.remaining).toBe(2 - i);
      state = d.next;
    }
    const denied = consume(state, now + 10, rule);
    expect(denied.allowed).toBe(false);
    expect(denied.retryAfterMs).toBe(11 * HOUR - (now + 10));
    expect(denied.next).toEqual(state);
  });
  it("resets in the next window", () => {
    const rule = { limit: 1, windowMs: HOUR };
    const d1 = consume(null, 100, rule);
    expect(consume(d1.next, 200, rule).allowed).toBe(false);
    const d2 = consume(d1.next, HOUR + 1, rule);
    expect(d2.allowed).toBe(true);
    expect(d2.next).toEqual({ windowStart: HOUR, count: 1 });
  });
});
