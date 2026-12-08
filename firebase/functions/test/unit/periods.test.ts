import {
  dailyStatsId, istDay, istDayRange, istWeekRange, isNextDay, isoWeekIST, monthPeriod, periodsFor,
  previousDay, previousWeekAnchor, weekPeriod, weeklyStatsId,
} from "../../src/domain/periods";

describe("IST periods", () => {
  it("uses the IST calendar day", () => {
    expect(istDay(new Date("2026-12-07T18:29:59Z"))).toBe("2026-12-07");
    expect(istDay(new Date("2026-12-07T18:30:00Z"))).toBe("2026-12-08");
  });
  it("previousDay / isNextDay handle month and year boundaries", () => {
    expect(previousDay("2026-01-01")).toBe("2025-12-31");
    expect(previousDay("2024-03-01")).toBe("2024-02-29");
    expect(isNextDay("2026-12-31", "2027-01-01")).toBe(true);
    expect(isNextDay("2026-12-30", "2027-01-01")).toBe(false);
    expect(() => previousDay("nope")).toThrow();
  });
  it("computes ISO weeks in IST", () => {
    expect(isoWeekIST(new Date("2026-12-08T06:00:00Z"))).toEqual({ year: 2026, week: 50 });
    // 2027-01-01 is a Friday -> ISO week 53 of 2026.
    expect(isoWeekIST(new Date("2027-01-01T06:00:00Z"))).toEqual({ year: 2026, week: 53 });
    // 2024-12-30 (Mon) belongs to 2025-W01.
    expect(isoWeekIST(new Date("2024-12-30T06:00:00Z"))).toEqual({ year: 2025, week: 1 });
    // Sunday 23:00 IST is still the old week; Monday 00:30 IST is the new one.
    expect(weekPeriod(new Date("2026-12-06T17:30:00Z"))).toBe("w2026-49");
    expect(weekPeriod(new Date("2026-12-06T19:00:00Z"))).toBe("w2026-50");
  });
  it("formats period keys", () => {
    const d = new Date("2026-12-08T06:00:00Z");
    expect(monthPeriod(d)).toBe("m2026-12");
    expect(monthPeriod(new Date("2026-11-30T19:00:00Z"))).toBe("m2026-12");
    expect(periodsFor(d)).toEqual(["all", "w2026-50", "m2026-12"]);
    expect(weeklyStatsId(d)).toBe("weekly-2026-W50");
    expect(dailyStatsId("2026-12-08")).toBe("daily-2026-12-08");
  });
  it("computes UTC ranges of IST days and weeks", () => {
    const r = istDayRange("2026-12-08");
    expect(new Date(r.start).toISOString()).toBe("2026-12-07T18:30:00.000Z");
    expect(r.end - r.start).toBe(86400000);
    const w = istWeekRange(new Date("2026-12-10T06:00:00Z")); // Thursday
    expect(new Date(w.start).toISOString()).toBe("2026-12-06T18:30:00.000Z"); // Mon 00:00 IST
    expect(w.end - w.start).toBe(7 * 86400000);
  });
  it("previousWeekAnchor falls in the prior week", () => {
    const monday9am = new Date("2026-12-07T03:30:00Z");
    expect(weekPeriod(monday9am)).toBe("w2026-50");
    expect(weekPeriod(previousWeekAnchor(monday9am))).toBe("w2026-49");
  });
});
