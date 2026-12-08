import { categoryForScore, categoriesAreContiguous, CATEGORIES } from "../../src/domain/categories";

describe("categories", () => {
  it("covers 0..100 contiguously", () => expect(categoriesAreContiguous()).toBe(true));
  it("detects gaps", () => expect(categoriesAreContiguous([{ key: "a", min: 0, max: 50, label: "" }])).toBe(false));
  it.each([
    [0, "stranger"], [20, "stranger"], [21, "hangout"], [40, "hangout"], [41, "notbad"], [60, "notbad"],
    [61, "prettywell"], [80, "prettywell"], [81, "twin"], [99, "twin"], [100, "bff"],
  ])("score %i -> %s", (score, key) => expect(categoryForScore(score).key).toBe(key));
  it("has labels from shared content", () => expect(categoryForScore(100).label).toBe("My Ultimate BFF! 🏆"));
  it("rejects out of range", () => {
    expect(() => categoryForScore(-1)).toThrow();
    expect(() => categoryForScore(101)).toThrow();
    expect(() => categoryForScore(50.5)).toThrow();
  });
  it("has six categories", () => expect(CATEGORIES).toHaveLength(6));
});
