import { chunk, crossedMilestone, shouldPush, tokensToPrune } from "../../src/domain/notifications";

describe("notifications", () => {
  it("defaults pushes to on and respects settings", () => {
    expect(shouldPush("quizCompleted", undefined)).toBe(true);
    expect(shouldPush("milestone", { milestones: false })).toBe(false);
    expect(shouldPush("achievement", { achievements: true })).toBe(true);
    expect(shouldPush("weeklyLeaderboard", { quizCompleted: false })).toBe(true);
  });
  it("prunes only permanently invalid tokens", () => {
    const tokens = ["t1", "t2", "t3", "t4"];
    const outcomes = [
      { success: true },
      { success: false, errorCode: "messaging/registration-token-not-registered" },
      { success: false, errorCode: "messaging/internal-error" },
      { success: false, errorCode: "messaging/invalid-registration-token" },
    ];
    expect(tokensToPrune(tokens, outcomes)).toEqual(["t2", "t4"]);
  });
  it("detects milestones", () => {
    expect(crossedMilestone(9, 10)).toBe(10);
    expect(crossedMilestone(10, 11)).toBeNull();
    expect(crossedMilestone(49, 50)).toBe(50);
    expect(crossedMilestone(0, 60)).toBe(50);
  });
  it("chunks", () => expect(chunk([1, 2, 3, 4, 5], 2)).toEqual([[1, 2], [3, 4], [5]]));
});
