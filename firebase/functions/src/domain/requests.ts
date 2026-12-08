/**
 * Strict parsers for every callable request. Unknown keys are ignored (never trusted, never stored);
 * every known key is type- and range-checked. Score-like fields sent by clients are simply dropped.
 */
import { invalid } from "./errors";
import { isPremiumProduct, PremiumProductId } from "./plan";
import { isValidAccessKey, isValidSlug } from "./slug";
import { usernameProblem, normalizeUsername } from "./username";
import {
  ageOn,
  bool,
  docId,
  int,
  isoDate,
  isPlainObject,
  oneOf,
  optBool,
  optDocId,
  optHttpsUrl,
  optStr,
  requireObject,
  str,
} from "./validation";

export const MIN_AGE = 13;
const ID = /^[A-Za-z0-9_-]{1,128}$/;
const ATTEMPT_ID = /^[A-Za-z0-9_-]{1,260}$/;

const id = (v: unknown, field: string) => str(v, field, { min: 1, max: 128, pattern: ID, trim: false });
const attemptId = (v: unknown, field: string) => str(v, field, { min: 1, max: 260, pattern: ATTEMPT_ID, trim: false });

function optKey(v: unknown): string | null {
  if (v === undefined || v === null || v === "") return null;
  if (!isValidAccessKey(v)) throw invalid("key is not a valid access key", { field: "key" });
  return v;
}

export function displayName(v: unknown, field = "displayName"): string {
  return str(v, field, { min: 1, max: 40 });
}

// ---- profile ----
export interface CreateProfileReq {
  username: string;
  usernameLower: string;
  displayName: string;
  photoUrl: string | null;
  bio: string;
  dateOfBirth: string | null;
}

export function parseCreateProfile(data: unknown, todayIST: string): CreateProfileReq {
  const d = requireObject(data);
  const rawUsername = str(d.username, "username", { min: 1, max: 40 });
  const problem = usernameProblem(rawUsername);
  if (problem) throw invalid(problem === "reserved" ? "username is reserved" : "username is invalid", { field: "username", reason: problem });
  if (d.acceptedTerms !== true) throw invalid("acceptedTerms must be true", { field: "acceptedTerms" });
  let dateOfBirth: string | null = null;
  if (d.dateOfBirth !== undefined && d.dateOfBirth !== null && d.dateOfBirth !== "") {
    dateOfBirth = isoDate(d.dateOfBirth, "dateOfBirth");
    const age = ageOn(dateOfBirth, todayIST);
    if (age < 0 || age > 120) throw invalid("dateOfBirth is out of range", { field: "dateOfBirth" });
    if (age < MIN_AGE) throw invalid(`you must be at least ${MIN_AGE} to create a profile`, { field: "dateOfBirth", reason: "too-young" });
  }
  return {
    username: rawUsername.trim(),
    usernameLower: normalizeUsername(rawUsername),
    displayName: displayName(d.displayName),
    photoUrl: optHttpsUrl(d.photoUrl, "photoUrl"),
    bio: optStr(d.bio, "bio", { max: 160, multiline: true }) ?? "",
    dateOfBirth,
  };
}

export function parseCheckUsername(data: unknown): { username: string } {
  const d = requireObject(data);
  return { username: str(d.username, "username", { min: 1, max: 40 }) };
}

// ---- quizzes ----
export function parsePublishQuiz(data: unknown): { draftId: string } {
  const d = requireObject(data);
  return { draftId: docId(d.draftId, "draftId", 128) };
}

export function parseSetQuizStatus(data: unknown): { quizId: string; active: boolean } {
  const d = requireObject(data);
  return { quizId: id(d.quizId, "quizId"), active: bool(d.active, "active") };
}

export function parseQuizIdOnly(data: unknown): { quizId: string } {
  const d = requireObject(data);
  return { quizId: id(d.quizId, "quizId") };
}

export interface GetQuizReq {
  quizId: string | null;
  slug: string | null;
  key: string | null;
}

export function parseGetQuiz(data: unknown): GetQuizReq {
  const d = requireObject(data);
  const quizId = d.quizId === undefined || d.quizId === null || d.quizId === "" ? null : id(d.quizId, "quizId");
  let slug: string | null = null;
  if (d.slug !== undefined && d.slug !== null && d.slug !== "") {
    if (!isValidSlug(d.slug)) throw invalid("slug is invalid", { field: "slug" });
    slug = d.slug;
  }
  if ((quizId === null) === (slug === null)) throw invalid("provide exactly one of quizId or slug", { field: "quizId" });
  return { quizId, slug, key: optKey(d.key) };
}

export function parseStartAttempt(data: unknown): { quizId: string; key: string | null } {
  const d = requireObject(data);
  return { quizId: id(d.quizId, "quizId"), key: optKey(d.key) };
}

export interface ParticipantReq {
  displayName: string;
  photoUrl: string | null;
  isAnonymous: boolean;
  hideFromLeaderboard: boolean;
}

export interface SubmitAttemptReq {
  quizId: string;
  key: string | null;
  answers: Record<string, string>;
  participant: ParticipantReq;
  vsAttemptId: string | null;
  ref: string | null;
}

export function parseSubmitAttempt(data: unknown): SubmitAttemptReq {
  const d = requireObject(data);
  const quizId = id(d.quizId, "quizId");
  if (!isPlainObject(d.answers)) throw invalid("answers must be an object", { field: "answers" });
  const entries = Object.entries(d.answers);
  if (entries.length === 0 || entries.length > 50) throw invalid("answers must have 1-50 entries", { field: "answers" });
  const answers: Record<string, string> = {};
  for (const [qid, oid] of entries) {
    if (!/^[A-Za-z0-9_-]{1,64}$/.test(qid)) throw invalid("answers has an invalid question id", { field: "answers" });
    answers[qid] = str(oid, `answers.${qid}`, { min: 1, max: 64, pattern: /^[A-Za-z0-9_-]+$/, trim: false });
  }
  const p = requireObject(d.participant, "participant");
  const isAnonymous = bool(p.isAnonymous, "participant.isAnonymous");
  const participant: ParticipantReq = {
    isAnonymous,
    displayName: isAnonymous
      ? optStr(p.displayName, "participant.displayName", { max: 40 }) ?? "Anonymous"
      : displayName(p.displayName, "participant.displayName"),
    photoUrl: optHttpsUrl(p.photoUrl, "participant.photoUrl"),
    hideFromLeaderboard: optBool(p.hideFromLeaderboard, "participant.hideFromLeaderboard", false),
  };
  const vs = d.vsAttemptId === undefined || d.vsAttemptId === null || d.vsAttemptId === "" ? null : attemptId(d.vsAttemptId, "vsAttemptId");
  return { quizId, key: optKey(d.key), answers, participant, vsAttemptId: vs, ref: optDocId(d.ref, "ref", 128) };
}

export function parseAttemptIdReq(data: unknown): { attemptId: string } {
  const d = requireObject(data);
  return { attemptId: attemptId(d.attemptId, "attemptId") };
}

export function parseCompareAttempts(data: unknown): { attemptIdA: string; attemptIdB: string } {
  const d = requireObject(data);
  const a = attemptId(d.attemptIdA, "attemptIdA");
  const b = attemptId(d.attemptIdB, "attemptIdB");
  if (a === b) throw invalid("attempts must be different", { field: "attemptIdB" });
  return { attemptIdA: a, attemptIdB: b };
}

export const OWNER_ATTEMPT_ACTIONS = ["delete", "hide", "unhide"] as const;
export function parseOwnerModerateAttempt(data: unknown): { attemptId: string; action: (typeof OWNER_ATTEMPT_ACTIONS)[number] } {
  const d = requireObject(data);
  return { attemptId: attemptId(d.attemptId, "attemptId"), action: oneOf(d.action, "action", OWNER_ATTEMPT_ACTIONS) };
}

export const SHARE_CHANNELS = [
  "whatsapp", "instagram", "telegram", "facebook", "twitter", "snapchat", "sms", "copy", "system", "qr", "other",
] as const;
export function parseRecordShare(data: unknown): { quizId: string; channel: (typeof SHARE_CHANNELS)[number] } {
  const d = requireObject(data);
  return { quizId: id(d.quizId, "quizId"), channel: oneOf(d.channel, "channel", SHARE_CHANNELS) };
}

export const REPORT_TARGETS = ["quiz", "user"] as const;
export const REPORT_REASONS = ["spam", "inappropriate", "harassment", "hate", "impersonation", "privacy", "other"] as const;
export function parseReportContent(data: unknown) {
  const d = requireObject(data);
  return {
    targetType: oneOf(d.targetType, "targetType", REPORT_TARGETS),
    targetId: id(d.targetId, "targetId"),
    reason: oneOf(d.reason, "reason", REPORT_REASONS),
    details: optStr(d.details, "details", { max: 500, multiline: true }) ?? "",
  };
}

export function parseVerifyPurchase(data: unknown): { productId: PremiumProductId; purchaseToken: string } {
  const d = requireObject(data);
  if (!isPremiumProduct(d.productId)) throw invalid("productId is not a FriendTrap subscription", { field: "productId" });
  return {
    productId: d.productId,
    purchaseToken: str(d.purchaseToken, "purchaseToken", { min: 8, max: 4096, pattern: /^[A-Za-z0-9._:-]+$/, trim: false }),
  };
}

export function parseEmpty(data: unknown): Record<string, never> {
  if (data !== undefined && data !== null) requireObject(data);
  return {};
}

// ---- admin ----
export const REPORT_STATUSES = ["open", "dismissed", "actioned", "all"] as const;
export function parseAdminListReports(data: unknown) {
  const d = requireObject(data ?? {});
  return {
    status: oneOf(d.status ?? "open", "status", REPORT_STATUSES),
    limit: d.limit === undefined || d.limit === null ? 50 : int(d.limit, "limit", 1, 100),
    startAfter: optDocId(d.startAfter, "startAfter", 128),
  };
}

export const ADMIN_ACTIONS = ["dismiss", "removeQuiz", "restoreQuiz", "disableUser", "enableUser"] as const;
export function parseAdminModerate(data: unknown) {
  const d = requireObject(data);
  const action = oneOf(d.action, "action", ADMIN_ACTIONS);
  const targetType = oneOf(d.targetType, "targetType", REPORT_TARGETS);
  const reportId = optDocId(d.reportId, "reportId", 128);
  const expected = action === "removeQuiz" || action === "restoreQuiz" ? "quiz" : action === "dismiss" ? targetType : "user";
  if (targetType !== expected) throw invalid(`action ${action} requires targetType ${expected}`, { field: "targetType" });
  if (action === "dismiss" && !reportId) throw invalid("dismiss requires reportId", { field: "reportId" });
  return { action, targetType, targetId: id(d.targetId, "targetId"), reportId };
}

export function parseAdminSearchUsers(data: unknown): { query: string } {
  const d = requireObject(data);
  return { query: str(d.query, "query", { min: 1, max: 100 }) };
}
