import categoriesJson from "../shared/categories.json";

export interface ScoreCategory {
  key: string;
  min: number;
  max: number;
  label: string;
}

export const CATEGORIES: readonly ScoreCategory[] = (categoriesJson as ScoreCategory[])
  .slice()
  .sort((a, b) => a.min - b.min);

/** Returns the score category for a 0-100 integer score. Throws on out-of-range input. */
export function categoryForScore(score: number): ScoreCategory {
  if (!Number.isInteger(score) || score < 0 || score > 100) {
    throw new RangeError(`score must be an integer 0-100, got ${score}`);
  }
  const found = CATEGORIES.find((c) => score >= c.min && score <= c.max);
  if (!found) throw new RangeError(`no category covers score ${score}`);
  return found;
}

/** Checks that the categories cover 0..100 exactly once, with no gaps or overlaps. */
export function categoriesAreContiguous(cats: readonly ScoreCategory[] = CATEGORIES): boolean {
  let expected = 0;
  for (const c of [...cats].sort((a, b) => a.min - b.min)) {
    if (c.min !== expected || c.max < c.min) return false;
    expected = c.max + 1;
  }
  return expected === 101;
}
