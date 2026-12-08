import { buildSearchKeywords, normalizeOptionText, questionsChanged, shouldAutoHide, trendingScore, validateDraftForPublish } from "../../src/domain/quiz";
import { makeDraft, makeQuestion } from "./fixtures";

const NOW = Date.parse("2026-12-08T00:00:00Z");
const fields = (r: ReturnType<typeof validateDraftForPublish>) => (r.ok ? [] : r.issues.map((i) => i.field));

describe("validateDraftForPublish", () => {
  it("accepts a valid draft and strips answers from questions", () => {
    const r = validateDraftForPublish(makeDraft(5), "free", NOW);
    expect(r.ok).toBe(true);
    if (!r.ok) return;
    expect(r.value.questions).toHaveLength(5);
    expect(JSON.stringify(r.value.questions)).not.toContain("correctOptionId");
    expect(r.value.answers).toEqual({ q1: "b", q2: "b", q3: "b", q4: "b", q5: "b" });
    expect(r.value.settings.allowAnswerReview).toBe(true);
    expect(r.value.expiresAtMs).toBeNull();
  });
  it("enforces question counts per plan", () => {
    expect(fields(validateDraftForPublish(makeDraft(4), "free", NOW))).toContain("questions");
    expect(validateDraftForPublish(makeDraft(20), "free", NOW).ok).toBe(true);
    const r21 = validateDraftForPublish(makeDraft(21), "free", NOW);
    expect(r21.ok).toBe(false);
    if (!r21.ok) expect(r21.issues[0].message).toMatch(/free plan/);
    expect(validateDraftForPublish(makeDraft(21), "premium", NOW).ok).toBe(true);
    expect(validateDraftForPublish(makeDraft(50), "premium", NOW).ok).toBe(true);
    expect(validateDraftForPublish(makeDraft(51), "premium", NOW).ok).toBe(false);
  });
  it("enforces title length", () => {
    expect(fields(validateDraftForPublish(makeDraft(5, { title: "ab" }), "free", NOW))).toContain("title");
    expect(fields(validateDraftForPublish(makeDraft(5, { title: "x".repeat(61) }), "free", NOW))).toContain("title");
    expect(validateDraftForPublish(makeDraft(5, { title: "  abc  " }), "free", NOW).ok).toBe(true);
  });
  it("rejects blank or long question text", () => {
    const d = makeDraft(5);
    d.questions[0] = makeQuestion(1, { text: "   " });
    d.questions[1] = makeQuestion(2, { text: "y".repeat(201) });
    expect(fields(validateDraftForPublish(d, "free", NOW))).toEqual(expect.arrayContaining(["questions[0].text", "questions[1].text"]));
  });
  it("requires exactly 4 unique non-blank options", () => {
    const d = makeDraft(5);
    d.questions[0] = makeQuestion(1, { options: [{ id: "a", text: "A" }, { id: "b", text: "B" }, { id: "c", text: "C" }] });
    d.questions[1] = makeQuestion(2, {
      options: [{ id: "a", text: "Same Text" }, { id: "b", text: "same  text" }, { id: "c", text: "C" }, { id: "d", text: "D" }],
    });
    d.questions[2] = makeQuestion(3, {
      options: [{ id: "a", text: "" }, { id: "b", text: "B" }, { id: "c", text: "C" }, { id: "d", text: "D" }],
    });
    const f = fields(validateDraftForPublish(d, "free", NOW));
    expect(f).toEqual(expect.arrayContaining(["questions[0].options", "questions[1].options[1].text", "questions[2].options[0].text"]));
  });
  it("requires exactly one correct option", () => {
    const d = makeDraft(5);
    d.questions[0] = makeQuestion(1, { correctOptionId: "z" });
    d.questions[1] = makeQuestion(2, { correctOptionId: undefined });
    expect(fields(validateDraftForPublish(d, "free", NOW))).toEqual(
      expect.arrayContaining(["questions[0].correctOptionId", "questions[1].correctOptionId"]),
    );
  });
  it("rejects duplicate ids, bad visibility, bad URLs and bad settings", () => {
    const d = makeDraft(5, {
      visibility: "secret",
      coverImage: "http://insecure.example/x.png",
      settings: { allowAnonymous: "yes", participantDetails: "during" },
    });
    d.questions[1] = makeQuestion(1);
    const f = fields(validateDraftForPublish(d, "free", NOW));
    expect(f).toEqual(expect.arrayContaining(["visibility", "coverImage", "settings.allowAnonymous", "settings.participantDetails", "questions[1].id"]));
  });
  it("supports optional expiry in the future", () => {
    const ok = validateDraftForPublish(makeDraft(5, { settings: { expiresAt: NOW + 3600000 } }), "free", NOW);
    expect(ok.ok && ok.value.expiresAtMs).toBe(NOW + 3600000);
    expect(validateDraftForPublish(makeDraft(5, { settings: { expiresAt: NOW - 1 } }), "free", NOW).ok).toBe(false);
  });
  it("rejects non-objects", () => {
    expect(validateDraftForPublish(null, "free", NOW).ok).toBe(false);
    expect(validateDraftForPublish(makeDraft(5, { questions: "nope" }), "free", NOW).ok).toBe(false);
  });
});

describe("quiz helpers", () => {
  it("normalizes option text", () => expect(normalizeOptionText(" Hello  World ")).toBe("helloworld"));
  it("detects question changes", () => {
    const r = validateDraftForPublish(makeDraft(5), "free", NOW);
    if (!r.ok) throw new Error("fixture invalid");
    const { questions, answers } = r.value;
    expect(questionsChanged(questions, answers, questions, answers)).toBe(false);
    expect(questionsChanged(questions, answers, questions, { ...answers, q1: "a" })).toBe(true);
    const edited = questions.map((q, i) => (i === 0 ? { ...q, text: "Changed?" } : q));
    expect(questionsChanged(questions, answers, edited, answers)).toBe(true);
  });
  it("builds search keyword prefixes", () => {
    const k = buildSearchKeywords("Best Friend Test", "Gopi", null);
    expect(k).toEqual(expect.arrayContaining(["be", "bes", "best", "friend", "go", "gopi", "te"]));
    expect(k).not.toContain("b");
  });
  it("trending decays with age and grows with engagement", () => {
    const fresh = trendingScore({ totalAttempts: 10 }, NOW, NOW);
    const old = trendingScore({ totalAttempts: 10 }, NOW - 48 * 3600000, NOW);
    expect(fresh).toBeGreaterThan(old);
    expect(trendingScore({ totalAttempts: 20 }, NOW, NOW)).toBeGreaterThan(fresh);
    expect(trendingScore({}, NOW, NOW)).toBe(0);
  });
  it("auto-hides public quizzes at 5 open reports", () => {
    expect(shouldAutoHide("public", 4)).toBe(false);
    expect(shouldAutoHide("public", 5)).toBe(true);
    expect(shouldAutoHide("unlisted", 9)).toBe(false);
  });
});
