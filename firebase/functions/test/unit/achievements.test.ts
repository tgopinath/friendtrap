import {
  achievementDocId, achievementsForOwner, achievementsForParticipant, achievementsForWeeklyRank,
  achievementsOnPublish, ACHIEVEMENT_INFO, ACHIEVEMENT_TYPES, newlyUnlocked,
} from "../../src/domain/achievements";

describe("achievements", () => {
  it("has info for every type", () => {
    expect(ACHIEVEMENT_TYPES).toHaveLength(8);
    for (const t of ACHIEVEMENT_TYPES) expect(ACHIEVEMENT_INFO[t].title).toBeTruthy();
  });
  it("on publish", () => {
    expect(achievementsOnPublish(0)).toEqual([]);
    expect(achievementsOnPublish(1)).toEqual(["FIRST_QUIZ"]);
    expect(achievementsOnPublish(4)).toEqual(["FIRST_QUIZ"]);
    expect(achievementsOnPublish(5)).toEqual(["FIRST_QUIZ", "QUIZ_MASTER"]);
  });
  it("for owners", () => {
    expect(achievementsForOwner({ ownerTotalParticipants: 9, quizTotalAttempts: 9, score: 50 })).toEqual([]);
    expect(achievementsForOwner({ ownerTotalParticipants: 10, quizTotalAttempts: 3, score: 100 })).toEqual(["FIRST_10", "PERFECT_SCORE"]);
    expect(achievementsForOwner({ ownerTotalParticipants: 100, quizTotalAttempts: 50, score: 0 })).toEqual(["FIRST_10", "HUNDRED", "VIRAL_CREATOR"]);
  });
  it("for participants and weekly ranks", () => {
    expect(achievementsForParticipant(100)).toEqual(["ULTIMATE_BFF"]);
    expect(achievementsForParticipant(99)).toEqual([]);
    expect(achievementsForWeeklyRank(1)).toEqual(["FRIENDSHIP_CHAMPION"]);
    expect(achievementsForWeeklyRank(3)).toEqual(["FRIENDSHIP_CHAMPION"]);
    expect(achievementsForWeeklyRank(4)).toEqual([]);
    expect(achievementsForWeeklyRank(0)).toEqual([]);
  });
  it("filters already-held and duplicate achievements", () => {
    expect(newlyUnlocked(["FIRST_QUIZ", "FIRST_QUIZ", "QUIZ_MASTER"], ["FIRST_QUIZ"])).toEqual(["QUIZ_MASTER"]);
    expect(achievementDocId("u1", "HUNDRED")).toBe("u1_HUNDRED");
  });
});
