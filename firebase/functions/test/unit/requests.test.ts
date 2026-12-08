import { DomainError } from "../../src/domain/errors";
import {
  parseAdminListReports, parseAdminModerate, parseCompareAttempts, parseCreateProfile, parseGetQuiz,
  parseRecordShare, parseReportContent, parseSubmitAttempt, parseVerifyPurchase, parseSetQuizStatus, parseEmpty,
} from "../../src/domain/requests";

const code = (fn: () => unknown) => {
  try {
    fn();
    return "ok";
  } catch (e) {
    return (e as DomainError).code;
  }
};

describe("request parsers", () => {
  it("createProfile", () => {
    const ok = parseCreateProfile({ username: "Gopi_1", displayName: " Gopi ", acceptedTerms: true, dateOfBirth: "1995-05-05" }, "2026-12-08");
    expect(ok).toMatchObject({ username: "Gopi_1", usernameLower: "gopi_1", displayName: "Gopi", bio: "", photoUrl: null });
    expect(code(() => parseCreateProfile({ username: "gopi", displayName: "G", acceptedTerms: false }, "2026-12-08"))).toBe("invalid-argument");
    expect(code(() => parseCreateProfile({ username: "admin", displayName: "G", acceptedTerms: true }, "2026-12-08"))).toBe("invalid-argument");
    expect(code(() => parseCreateProfile({ username: "kiddo", displayName: "K", acceptedTerms: true, dateOfBirth: "2020-01-01" }, "2026-12-08"))).toBe("invalid-argument");
    expect(code(() => parseCreateProfile(null, "2026-12-08"))).toBe("invalid-argument");
  });
  it("getQuiz needs exactly one of quizId / slug", () => {
    expect(parseGetQuiz({ quizId: "abc" })).toEqual({ quizId: "abc", slug: null, key: null });
    expect(parseGetQuiz({ slug: "abcd2345" }).slug).toBe("abcd2345");
    expect(code(() => parseGetQuiz({}))).toBe("invalid-argument");
    expect(code(() => parseGetQuiz({ quizId: "a", slug: "abcd2345" }))).toBe("invalid-argument");
    expect(code(() => parseGetQuiz({ slug: "BAD" }))).toBe("invalid-argument");
    expect(code(() => parseGetQuiz({ quizId: "a", key: "short" }))).toBe("invalid-argument");
  });
  it("submitAttempt drops client score fields and validates participant", () => {
    const r = parseSubmitAttempt({
      quizId: "quiz1",
      answers: { q1: "a" },
      participant: { displayName: "Ravi", isAnonymous: false },
      score: 100,
      correctAnswers: 99,
    });
    expect(r).not.toHaveProperty("score");
    expect(r.participant).toEqual({ displayName: "Ravi", photoUrl: null, isAnonymous: false, hideFromLeaderboard: false });
    expect(parseSubmitAttempt({ quizId: "q", answers: { q1: "a" }, participant: { isAnonymous: true } }).participant.displayName).toBe("Anonymous");
    expect(code(() => parseSubmitAttempt({ quizId: "q", answers: {}, participant: { isAnonymous: true } }))).toBe("invalid-argument");
    expect(code(() => parseSubmitAttempt({ quizId: "q", answers: { q1: 3 }, participant: { isAnonymous: true } }))).toBe("invalid-argument");
    expect(code(() => parseSubmitAttempt({ quizId: "q", answers: { q1: "a" }, participant: { isAnonymous: false } }))).toBe("invalid-argument");
    expect(code(() => parseSubmitAttempt({ quizId: "q/x", answers: { q1: "a" }, participant: { isAnonymous: true } }))).toBe("invalid-argument");
  });
  it("other parsers", () => {
    expect(parseSetQuizStatus({ quizId: "q", active: false })).toEqual({ quizId: "q", active: false });
    expect(code(() => parseSetQuizStatus({ quizId: "q", active: "no" }))).toBe("invalid-argument");
    expect(code(() => parseCompareAttempts({ attemptIdA: "a", attemptIdB: "a" }))).toBe("invalid-argument");
    expect(code(() => parseRecordShare({ quizId: "q", channel: "carrier-pigeon" }))).toBe("invalid-argument");
    expect(parseReportContent({ targetType: "quiz", targetId: "q", reason: "spam" }).details).toBe("");
    expect(code(() => parseReportContent({ targetType: "comment", targetId: "q", reason: "spam" }))).toBe("invalid-argument");
    expect(code(() => parseVerifyPurchase({ productId: "other", purchaseToken: "test-12345678" }))).toBe("invalid-argument");
    expect(parseVerifyPurchase({ productId: "friendtrap_premium_yearly", purchaseToken: "test-12345678" }).productId).toBe("friendtrap_premium_yearly");
    expect(parseAdminListReports({})).toEqual({ status: "open", limit: 50, startAfter: null });
    expect(code(() => parseAdminListReports({ limit: 500 }))).toBe("invalid-argument");
    expect(code(() => parseAdminModerate({ action: "removeQuiz", targetType: "user", targetId: "u" }))).toBe("invalid-argument");
    expect(code(() => parseAdminModerate({ action: "dismiss", targetType: "quiz", targetId: "q" }))).toBe("invalid-argument");
    expect(parseAdminModerate({ action: "disableUser", targetType: "user", targetId: "u" }).action).toBe("disableUser");
    expect(parseEmpty(undefined)).toEqual({});
    expect(code(() => parseEmpty("x"))).toBe("invalid-argument");
  });
});
