import { applyAttemptToBoard, eligibleForGlobalBoards, eligibleForQuizBoard, rankEntries, removeAttemptFromBoard } from "../../src/domain/leaderboard";

describe("leaderboard", () => {
  it("ranks by points, then perfectCount, then earlier updatedAt", () => {
    const ranked = rankEntries([
      { uid: "a", points: 100, perfectCount: 0, updatedAtMs: 5 },
      { uid: "b", points: 200, perfectCount: 0, updatedAtMs: 9 },
      { uid: "c", points: 100, perfectCount: 1, updatedAtMs: 9 },
      { uid: "d", points: 100, perfectCount: 0, updatedAtMs: 1 },
    ]);
    expect(ranked.map((r) => [r.uid, r.rank])).toEqual([["b", 1], ["c", 2], ["d", 3], ["a", 4]]);
  });
  it("applies and removes attempts", () => {
    let t = applyAttemptToBoard(undefined, 80);
    t = applyAttemptToBoard(t, 100);
    expect(t).toEqual({ points: 180, quizzesPlayed: 2, bestScore: 100, perfectCount: 1 });
    expect(removeAttemptFromBoard(t, 100)).toEqual({ points: 80, quizzesPlayed: 1, bestScore: 100, perfectCount: 0 });
    expect(removeAttemptFromBoard(undefined, 50)).toEqual({ points: 0, quizzesPlayed: 0, bestScore: 0, perfectCount: 0 });
  });
  it("global eligibility: registered, not anonymous, not opted out", () => {
    const ok = { isRegistered: true, isAnonymous: false, hideFromLeaderboard: false, hideFromLeaderboardsSetting: false };
    expect(eligibleForGlobalBoards(ok)).toBe(true);
    expect(eligibleForGlobalBoards({ ...ok, isRegistered: false })).toBe(false);
    expect(eligibleForGlobalBoards({ ...ok, isAnonymous: true })).toBe(false);
    expect(eligibleForGlobalBoards({ ...ok, hideFromLeaderboard: true })).toBe(false);
    expect(eligibleForGlobalBoards({ ...ok, hideFromLeaderboardsSetting: true })).toBe(false);
  });
  it("quiz board eligibility", () => {
    expect(eligibleForQuizBoard({ isAnonymous: false, hiddenFromLeaderboard: false, hiddenByOwner: false })).toBe(true);
    expect(eligibleForQuizBoard({ isAnonymous: true, hiddenFromLeaderboard: false, hiddenByOwner: false })).toBe(false);
    expect(eligibleForQuizBoard({ isAnonymous: false, hiddenFromLeaderboard: false, hiddenByOwner: true })).toBe(false);
  });
});
