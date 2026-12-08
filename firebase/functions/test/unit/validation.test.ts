import { DomainError } from "../../src/domain/errors";
import { ageOn, docId, int, isoDate, oneOf, optHttpsUrl, str } from "../../src/domain/validation";
import { usernameProblem, normalizeUsername } from "../../src/domain/username";

const expectInvalid = (fn: () => unknown, field?: string) => {
  try {
    fn();
  } catch (e) {
    expect(e).toBeInstanceOf(DomainError);
    expect((e as DomainError).code).toBe("invalid-argument");
    if (field) expect((e as DomainError).details).toMatchObject({ field });
    return;
  }
  throw new Error("expected invalid-argument");
};

describe("primitive validators", () => {
  it("str trims and bounds length (by code points)", () => {
    expect(str("  hi ", "f", { min: 1, max: 5 })).toBe("hi");
    expect(str("😀😀", "f", { max: 2 })).toBe("😀😀");
    expectInvalid(() => str("", "f", { min: 1, max: 5 }), "f");
    expectInvalid(() => str("abcdef", "f", { max: 5 }), "f");
    expectInvalid(() => str(5, "f", { max: 5 }), "f");
    expectInvalid(() => str("a\u0001", "f", { max: 5 }), "f");
    expectInvalid(() => str("a\nb", "f", { max: 5 }), "f");
    expect(str("a\nb", "f", { max: 5, multiline: true })).toBe("a\nb");
  });
  it("int / oneOf / docId", () => {
    expect(int(5, "n", 1, 10)).toBe(5);
    expectInvalid(() => int(5.5, "n", 1, 10));
    expectInvalid(() => int(11, "n", 1, 10));
    expect(oneOf("a", "o", ["a", "b"] as const)).toBe("a");
    expectInvalid(() => oneOf("c", "o", ["a", "b"] as const));
    expect(docId("abc", "id")).toBe("abc");
    expectInvalid(() => docId("a/b", "id"));
    expectInvalid(() => docId("..", "id"));
    expectInvalid(() => docId("__x__", "id"));
  });
  it("https URLs only", () => {
    expect(optHttpsUrl(undefined, "u")).toBeNull();
    expect(optHttpsUrl("https://x.y/z.png", "u")).toBe("https://x.y/z.png");
    expectInvalid(() => optHttpsUrl("http://x.y", "u"));
    expectInvalid(() => optHttpsUrl("javascript:alert(1)", "u"));
    expectInvalid(() => optHttpsUrl("not a url", "u"));
  });
  it("dates and ages", () => {
    expect(isoDate("2000-02-29", "d")).toBe("2000-02-29");
    expectInvalid(() => isoDate("2001-02-29", "d"));
    expectInvalid(() => isoDate("2001-2-3", "d"));
    expect(ageOn("2000-12-09", "2026-12-08")).toBe(25);
    expect(ageOn("2000-12-08", "2026-12-08")).toBe(26);
  });
});

describe("usernames", () => {
  it.each(["gopi", "Gopi_99", "a.b.c", "abc"])("accepts %s", (u) => expect(usernameProblem(u)).toBeNull());
  it.each(["ab", "9lives", "has space", "a..b", "dot.", "x".repeat(21), "émile"])("rejects %s", (u) =>
    expect(usernameProblem(u)).toBe("invalid"),
  );
  it("flags reserved names", () => {
    expect(usernameProblem("admin")).toBe("reserved");
    expect(usernameProblem("FriendTrapHQ")).toBe("reserved");
  });
  it("normalizes", () => expect(normalizeUsername("  GoPi ")).toBe("gopi"));
  it("rejects non-strings", () => expect(usernameProblem(42)).toBe("invalid"));
});
