import { addScoreToStats, compareSummaries, computeScore, recomputeScoreStats, scoreAttempt } from "../../src/domain/scoring";

describe("scoring", () => {
  it("rounds correct/total*100", () => {
    expect(computeScore(1, 3)).toBe(33);
    expect(computeScore(2, 3)).toBe(67);
    expect(computeScore(7, 7)).toBe(100);
    expect(computeScore(0, 5)).toBe(0);
  });
  it("rejects bad inputs", () => {
    expect(() => computeScore(1, 0)).toThrow();
    expect(() => computeScore(6, 5)).toThrow();
  });
  it("scores answers and builds review", () => {
    const r = scoreAttempt(["q1", "q2", "q3"], { q1: "a", q2: "b", q3: "c" }, { q1: "a", q2: "x" });
    expect(r.correctAnswers).toBe(1);
    expect(r.totalQuestions).toBe(3);
    expect(r.score).toBe(33);
    expect(r.category).toBe("hangout");
    expect(r.review[1]).toEqual({ questionId: "q2", selectedOptionId: "x", correctOptionId: "b", isCorrect: false });
    expect(r.review[2].selectedOptionId).toBeNull();
  });
  it("throws when the key is missing a question", () => {
    expect(() => scoreAttempt(["q1"], {}, { q1: "a" })).toThrow();
  });
  it("compares summaries", () => {
    const base = { participantName: "", participantPhoto: null, correctAnswers: 0, totalQuestions: 5, category: "", categoryLabel: "" };
    const a = { ...base, attemptId: "a", score: 80 };
    const b = { ...base, attemptId: "b", score: 60 };
    expect(compareSummaries(a, b)).toMatchObject({ winner: "a", difference: 20 });
    expect(compareSummaries(b, a)).toMatchObject({ winner: "b", difference: 20 });
    expect(compareSummaries(a, { ...a, attemptId: "c" }).winner).toBe("tie");
  });
  it("maintains running stats", () => {
    let s = addScoreToStats(undefined, 40);
    expect(s).toEqual({ totalAttempts: 1, sumScore: 40, averageScore: 40, highestScore: 40, lowestScore: 40, perfectScores: 0 });
    s = addScoreToStats(s, 100);
    s = addScoreToStats(s, 70);
    expect(s).toMatchObject({ totalAttempts: 3, sumScore: 210, averageScore: 70, highestScore: 100, lowestScore: 40, perfectScores: 1 });
    expect(recomputeScoreStats([{ score: 40 }, { score: 100 }, { score: 70 }])).toEqual(s);
    expect(recomputeScoreStats([]).totalAttempts).toBe(0);
  });
});
