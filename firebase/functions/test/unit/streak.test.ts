import { updateStreak } from "../../src/domain/streak";

describe("streak", () => {
  it("starts at 1", () => expect(updateStreak(undefined, "2026-12-08")).toEqual({ current: 1, best: 1, lastDay: "2026-12-08" }));
  it("is unchanged on the same day", () => {
    expect(updateStreak({ current: 3, best: 5, lastDay: "2026-12-08" }, "2026-12-08")).toEqual({ current: 3, best: 5, lastDay: "2026-12-08" });
  });
  it("extends on the next day and tracks best", () => {
    expect(updateStreak({ current: 5, best: 5, lastDay: "2026-12-07" }, "2026-12-08")).toEqual({ current: 6, best: 6, lastDay: "2026-12-08" });
  });
  it("resets after a gap but keeps best", () => {
    expect(updateStreak({ current: 4, best: 9, lastDay: "2026-12-01" }, "2026-12-08")).toEqual({ current: 1, best: 9, lastDay: "2026-12-08" });
  });
  it("ignores out-of-order days", () => {
    expect(updateStreak({ current: 2, best: 2, lastDay: "2026-12-08" }, "2026-12-07")).toEqual({ current: 2, best: 2, lastDay: "2026-12-08" });
  });
});
