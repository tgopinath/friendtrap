import { PLAN_LIMITS, Plan } from "./plan";
import { isPlainObject } from "./validation";

export const VISIBILITIES = ["public", "unlisted", "private"] as const;
export type Visibility = (typeof VISIBILITIES)[number];
export const PARTICIPANT_DETAILS = ["before", "after"] as const;
export type QuizStatus = "published" | "disabled" | "removed";

export const LIMITS = {
  titleMin: 3,
  titleMax: 60,
  descriptionMax: 300,
  questionTextMax: 200,
  optionTextMax: 100,
  optionsPerQuestion: 4,
  idMax: 64,
  categoryMax: 40,
  themeMax: 40,
  urlMax: 2048,
  maxExpiryDays: 365,
} as const;

export interface QuizSettings {
  allowAnonymous: boolean;
  participantDetails: "before" | "after";
  allowAnswerReview: boolean;
  showLeaderboard: boolean;
}

export const DEFAULT_SETTINGS: QuizSettings = {
  allowAnonymous: true,
  participantDetails: "before",
  allowAnswerReview: true,
  showLeaderboard: true,
};

export interface PublicOption {
  id: string;
  text: string;
}

export interface PublicQuestion {
  id: string;
  text: string;
  imageUrl: string | null;
  category: string;
  options: PublicOption[];
}

export interface ValidQuiz {
  title: string;
  description: string;
  coverImage: string | null;
  theme: string;
  category: string;
  templateId: string | null;
  visibility: Visibility;
  settings: QuizSettings;
  questions: PublicQuestion[]; // no correct answers
  answers: Record<string, string>; // questionId -> optionId
  expiresAtMs: number | null;
}

export interface Issue {
  field: string;
  message: string;
}

export type ValidationResult = { ok: true; value: ValidQuiz } | { ok: false; issues: Issue[] };

// eslint-disable-next-line no-control-regex
const BAD_CHARS = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/;
const ID_PATTERN = /^[A-Za-z0-9_-]{1,64}$/;
const SLUGISH = /^[a-z0-9][a-z0-9_-]{0,39}$/;

/** Case- and whitespace-insensitive comparison key for option uniqueness. */
export function normalizeOptionText(s: string): string {
  return s.toLocaleLowerCase("en").replace(/\s+/g, "");
}

const chars = (s: string) => [...s].length;

function text(
  issues: Issue[],
  v: unknown,
  field: string,
  min: number,
  max: number,
  { required = true, multiline = false } = {},
): string {
  if (v === undefined || v === null) {
    if (required) issues.push({ field, message: "is required" });
    return "";
  }
  if (typeof v !== "string") {
    issues.push({ field, message: "must be a string" });
    return "";
  }
  const s = v.trim();
  if (chars(s) < min) issues.push({ field, message: min <= 1 ? "must not be blank" : `must be at least ${min} characters` });
  if (chars(s) > max) issues.push({ field, message: `must be at most ${max} characters` });
  if (BAD_CHARS.test(s) || (!multiline && /[\r\n]/.test(s))) issues.push({ field, message: "contains invalid characters" });
  return s;
}

function url(issues: Issue[], v: unknown, field: string): string | null {
  if (v === undefined || v === null || v === "") return null;
  if (typeof v !== "string" || v.length > LIMITS.urlMax) {
    issues.push({ field, message: "must be an https URL" });
    return null;
  }
  try {
    if (new URL(v).protocol === "https:") return v;
  } catch {
    /* fallthrough */
  }
  issues.push({ field, message: "must be an https URL" });
  return null;
}

function slugish(issues: Issue[], v: unknown, field: string, dflt: string): string {
  if (v === undefined || v === null || v === "") return dflt;
  if (typeof v !== "string" || !SLUGISH.test(v)) {
    issues.push({ field, message: "must be a short lowercase key" });
    return dflt;
  }
  return v;
}

function settings(issues: Issue[], v: unknown, nowMs: number): { settings: QuizSettings; expiresAtMs: number | null } {
  const out: QuizSettings = { ...DEFAULT_SETTINGS };
  let expiresAtMs: number | null = null;
  if (v === undefined || v === null) return { settings: out, expiresAtMs };
  if (!isPlainObject(v)) {
    issues.push({ field: "settings", message: "must be an object" });
    return { settings: out, expiresAtMs };
  }
  for (const k of ["allowAnonymous", "allowAnswerReview", "showLeaderboard"] as const) {
    if (v[k] === undefined || v[k] === null) continue;
    if (typeof v[k] !== "boolean") issues.push({ field: `settings.${k}`, message: "must be a boolean" });
    else out[k] = v[k] as boolean;
  }
  if (v.participantDetails !== undefined && v.participantDetails !== null) {
    if (v.participantDetails !== "before" && v.participantDetails !== "after") {
      issues.push({ field: "settings.participantDetails", message: "must be before or after" });
    } else out.participantDetails = v.participantDetails;
  }
  // Optional extension: settings.expiresAt (epoch ms or ISO string) closes the quiz after that moment.
  if (v.expiresAt !== undefined && v.expiresAt !== null) {
    const ms =
      typeof v.expiresAt === "number" ? v.expiresAt : typeof v.expiresAt === "string" ? Date.parse(v.expiresAt) : NaN;
    if (!Number.isFinite(ms)) issues.push({ field: "settings.expiresAt", message: "must be a date" });
    else if (ms <= nowMs) issues.push({ field: "settings.expiresAt", message: "must be in the future" });
    else if (ms > nowMs + LIMITS.maxExpiryDays * 86400000) {
      issues.push({ field: "settings.expiresAt", message: `must be within ${LIMITS.maxExpiryDays} days` });
    } else expiresAtMs = ms;
  }
  return { settings: out, expiresAtMs };
}

/**
 * Validates a draft for publishing. Rules: title 3-60; 5-20 questions (free) / 5-50 (premium);
 * question text non-blank <= 200; exactly 4 non-blank, unique options; exactly one correct option.
 */
export function validateDraftForPublish(draft: unknown, plan: Plan, nowMs: number): ValidationResult {
  const issues: Issue[] = [];
  if (!isPlainObject(draft)) return { ok: false, issues: [{ field: "draft", message: "must be an object" }] };
  const limits = PLAN_LIMITS[plan];

  const title = text(issues, draft.title, "title", LIMITS.titleMin, LIMITS.titleMax);
  const description = text(issues, draft.description ?? "", "description", 0, LIMITS.descriptionMax, {
    required: false,
    multiline: true,
  });
  const coverImage = url(issues, draft.coverImage, "coverImage");
  const theme = slugish(issues, draft.theme, "theme", "default");
  const category = slugish(issues, draft.category, "category", "general");
  let templateId: string | null = null;
  if (draft.templateId !== undefined && draft.templateId !== null && draft.templateId !== "") {
    if (typeof draft.templateId !== "string" || !ID_PATTERN.test(draft.templateId)) {
      issues.push({ field: "templateId", message: "is not a valid id" });
    } else templateId = draft.templateId;
  }
  let visibility: Visibility = "public";
  if (draft.visibility !== undefined && draft.visibility !== null) {
    if (!(VISIBILITIES as readonly unknown[]).includes(draft.visibility)) {
      issues.push({ field: "visibility", message: "must be public, unlisted or private" });
    } else visibility = draft.visibility as Visibility;
  }
  const s = settings(issues, draft.settings, nowMs);

  const questions: PublicQuestion[] = [];
  const answers: Record<string, string> = {};
  if (!Array.isArray(draft.questions)) {
    issues.push({ field: "questions", message: "must be a list" });
  } else {
    const n = draft.questions.length;
    if (n < limits.minQuestions || n > limits.maxQuestions) {
      issues.push({
        field: "questions",
        message:
          n > limits.maxQuestions && plan === "free" && n <= PLAN_LIMITS.premium.maxQuestions
            ? `free plan allows at most ${limits.maxQuestions} questions`
            : `must have ${limits.minQuestions}-${limits.maxQuestions} questions`,
      });
    }
    const seenQ = new Set<string>();
    draft.questions.slice(0, PLAN_LIMITS.premium.maxQuestions).forEach((q, i) => {
      const f = `questions[${i}]`;
      if (!isPlainObject(q)) {
        issues.push({ field: f, message: "must be an object" });
        return;
      }
      let id = "";
      if (typeof q.id !== "string" || !ID_PATTERN.test(q.id)) issues.push({ field: `${f}.id`, message: "is not a valid id" });
      else if (seenQ.has(q.id)) issues.push({ field: `${f}.id`, message: "is duplicated" });
      else {
        id = q.id;
        seenQ.add(id);
      }
      const qText = text(issues, q.text, `${f}.text`, 1, LIMITS.questionTextMax);
      const imageUrl = url(issues, q.imageUrl, `${f}.imageUrl`);
      const qCategory = slugish(issues, q.category, `${f}.category`, "general");
      const options: PublicOption[] = [];
      if (!Array.isArray(q.options) || q.options.length !== LIMITS.optionsPerQuestion) {
        issues.push({ field: `${f}.options`, message: `must have exactly ${LIMITS.optionsPerQuestion} options` });
      } else {
        const seenText = new Set<string>();
        const seenId = new Set<string>();
        q.options.forEach((o, j) => {
          const of = `${f}.options[${j}]`;
          if (!isPlainObject(o)) {
            issues.push({ field: of, message: "must be an object" });
            return;
          }
          const oid = typeof o.id === "string" && ID_PATTERN.test(o.id) ? o.id : "";
          if (!oid) issues.push({ field: `${of}.id`, message: "is not a valid id" });
          else if (seenId.has(oid)) issues.push({ field: `${of}.id`, message: "is duplicated" });
          seenId.add(oid);
          const ot = text(issues, o.text, `${of}.text`, 1, LIMITS.optionTextMax);
          const key = normalizeOptionText(ot);
          if (ot && seenText.has(key)) issues.push({ field: `${of}.text`, message: "duplicates another option" });
          seenText.add(key);
          options.push({ id: oid, text: ot });
        });
      }
      const correct = q.correctOptionId;
      const matches = options.filter((o) => o.id !== "" && o.id === correct).length;
      if (typeof correct !== "string" || matches !== 1) {
        issues.push({ field: `${f}.correctOptionId`, message: "must match exactly one option" });
      }
      questions.push({ id, text: qText, imageUrl, category: qCategory, options });
      if (id && typeof correct === "string") answers[id] = correct;
    });
  }

  if (issues.length) return { ok: false, issues };
  return {
    ok: true,
    value: {
      title,
      description,
      coverImage,
      theme,
      category,
      templateId,
      visibility,
      settings: s.settings,
      questions,
      answers,
      expiresAtMs: s.expiresAtMs,
    },
  };
}

/** True when questions, options or the answer key differ (not allowed once a quiz has attempts). */
export function questionsChanged(
  oldQuestions: readonly PublicQuestion[],
  oldAnswers: Readonly<Record<string, string>>,
  newQuestions: readonly PublicQuestion[],
  newAnswers: Readonly<Record<string, string>>,
): boolean {
  const canon = (qs: readonly PublicQuestion[], ans: Readonly<Record<string, string>>) =>
    JSON.stringify(
      qs.map((q) => [q.id, q.text, q.imageUrl ?? null, q.category, q.options.map((o) => [o.id, o.text]), ans[q.id]]),
    );
  return canon(oldQuestions, oldAnswers) !== canon(newQuestions, newAnswers);
}

/** Lowercase tokens and prefixes (>= 2 chars) for array-contains search. Capped to keep docs small. */
export function buildSearchKeywords(...texts: Array<string | null | undefined>): string[] {
  const out = new Set<string>();
  for (const t of texts) {
    if (!t) continue;
    const words = t
      .toLocaleLowerCase("en")
      .normalize("NFKD")
      .replace(/[^\p{L}\p{N}\s]/gu, " ")
      .split(/\s+/)
      .filter((w) => w.length >= 2);
    for (const w of words) {
      for (let i = 2; i <= Math.min(w.length, 15); i++) out.add(w.slice(0, i));
    }
  }
  return [...out].slice(0, 100);
}

/** Hacker-News-style decay: engagement over age. */
export function trendingScore(
  stats: { totalAttempts?: number; shares?: number; linkClicks?: number },
  publishedAtMs: number,
  nowMs: number,
): number {
  const engagement = (stats.totalAttempts ?? 0) * 3 + (stats.shares ?? 0) * 2 + (stats.linkClicks ?? 0) * 0.5;
  const ageHours = Math.max(0, (nowMs - publishedAtMs) / 3_600_000);
  return Math.round((engagement / Math.pow(ageHours + 2, 1.5)) * 10000) / 10000;
}

export const OPEN_REPORTS_TO_HIDE = 5;

export function shouldAutoHide(visibility: string, openReports: number): boolean {
  return visibility === "public" && openReports >= OPEN_REPORTS_TO_HIDE;
}
