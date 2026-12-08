import { categoryForScore } from "./categories";

export interface ReviewItem {
  questionId: string;
  selectedOptionId: string | null;
  correctOptionId: string;
  isCorrect: boolean;
}

export interface ScoreResult {
  correctAnswers: number;
  totalQuestions: number;
  score: number;
  category: string;
  categoryLabel: string;
  review: ReviewItem[];
}

/** Score = round(correct / total x 100). */
export function computeScore(correct: number, total: number): number {
  if (!Number.isInteger(correct) || !Number.isInteger(total) || total <= 0 || correct < 0 || correct > total) {
    throw new RangeError(`invalid score inputs ${correct}/${total}`);
  }
  return Math.round((correct / total) * 100);
}

/**
 * Scores answers against the answer key. `questionIds` gives the canonical order (the quiz's questions).
 * Unanswered questions count as wrong.
 */
export function scoreAttempt(
  questionIds: readonly string[],
  answerKey: Readonly<Record<string, string>>,
  answers: Readonly<Record<string, string>>,
): ScoreResult {
  let correct = 0;
  const review: ReviewItem[] = questionIds.map((qid) => {
    const correctOptionId = answerKey[qid];
    if (correctOptionId === undefined) throw new Error(`answer key missing question ${qid}`);
    const selected = answers[qid] ?? null;
    const isCorrect = selected === correctOptionId;
    if (isCorrect) correct++;
    return { questionId: qid, selectedOptionId: selected, correctOptionId, isCorrect };
  });
  const total = questionIds.length;
  const score = computeScore(correct, total);
  const cat = categoryForScore(score);
  return { correctAnswers: correct, totalQuestions: total, score, category: cat.key, categoryLabel: cat.label, review };
}

export interface CompareSummary {
  attemptId: string;
  participantName: string;
  participantPhoto: string | null;
  score: number;
  correctAnswers: number;
  totalQuestions: number;
  category: string;
  categoryLabel: string;
}

export interface CompareResult {
  a: CompareSummary;
  b: CompareSummary;
  difference: number;
  winner: "a" | "b" | "tie";
}

/** Versus mode: higher score wins; equal scores tie. `difference` is the absolute score gap. */
export function compareSummaries(a: CompareSummary, b: CompareSummary): CompareResult {
  const difference = Math.abs(a.score - b.score);
  const winner = a.score === b.score ? "tie" : a.score > b.score ? "a" : "b";
  return { a, b, difference, winner };
}

export interface AttemptLike {
  score: number;
}

export interface QuizScoreStats {
  totalAttempts: number;
  sumScore: number;
  averageScore: number;
  highestScore: number;
  lowestScore: number;
  perfectScores: number;
}

export function emptyScoreStats(): QuizScoreStats {
  return { totalAttempts: 0, sumScore: 0, averageScore: 0, highestScore: 0, lowestScore: 0, perfectScores: 0 };
}

/** Adds one score to running quiz stats (used inside the submit transaction). */
export function addScoreToStats(prev: Partial<QuizScoreStats> | undefined, score: number): QuizScoreStats {
  const p = { ...emptyScoreStats(), ...(prev ?? {}) };
  const totalAttempts = p.totalAttempts + 1;
  const sumScore = p.sumScore + score;
  return {
    totalAttempts,
    sumScore,
    averageScore: Math.round((sumScore / totalAttempts) * 10) / 10,
    highestScore: p.totalAttempts === 0 ? score : Math.max(p.highestScore, score),
    lowestScore: p.totalAttempts === 0 ? score : Math.min(p.lowestScore, score),
    perfectScores: p.perfectScores + (score === 100 ? 1 : 0),
  };
}

/** Recomputes quiz stats from scratch (after owner moderation deletes an attempt). */
export function recomputeScoreStats(attempts: readonly AttemptLike[]): QuizScoreStats {
  return attempts.reduce<QuizScoreStats>((acc, a) => addScoreToStats(acc, a.score), emptyScoreStats());
}
