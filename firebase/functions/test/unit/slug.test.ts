import { generateAccessKey, generateSlug, isValidAccessKey, isValidSlug, quizUrl, SLUG_ALPHABET } from "../../src/domain/slug";

describe("slug", () => {
  it("has no look-alike characters", () => {
    for (const c of "01ilo") expect(SLUG_ALPHABET).not.toContain(c);
  });
  it("generates 8-char valid slugs", () => {
    for (let i = 0; i < 200; i++) {
      const s = generateSlug();
      expect(s).toHaveLength(8);
      expect(isValidSlug(s)).toBe(true);
    }
  });
  it("is deterministic with an injected random source", () => {
    expect(generateSlug(() => 0)).toBe("aaaaaaaa");
    expect(generateSlug((m) => m - 1)).toBe("99999999");
  });
  it("validates slugs", () => {
    expect(isValidSlug("abcd2345")).toBe(true);
    expect(isValidSlug("abcd234")).toBe(false);
    expect(isValidSlug("abcd2341")).toBe(false);
    expect(isValidSlug("ABCD2345")).toBe(false);
    expect(isValidSlug(42)).toBe(false);
  });
  it("generates access keys", () => {
    const k = generateAccessKey();
    expect(k).toHaveLength(16);
    expect(isValidAccessKey(k)).toBe(true);
    expect(isValidAccessKey("short")).toBe(false);
  });
  it("builds URLs", () => {
    expect(quizUrl("x.web.app", "abcd2345")).toBe("https://x.web.app/q/abcd2345");
    expect(quizUrl("x.web.app", "abcd2345", "kkkkkkkkkkkkkkkk")).toBe("https://x.web.app/q/abcd2345?k=kkkkkkkkkkkkkkkk");
  });
});
