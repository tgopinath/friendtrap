import { invalid } from "./errors";

/** Strict, dependency-free validators. Each throws DomainError("invalid-argument") naming the field. */

export type Obj = Record<string, unknown>;

export function isPlainObject(v: unknown): v is Obj {
  return typeof v === "object" && v !== null && !Array.isArray(v);
}

export function requireObject(v: unknown, field = "request"): Obj {
  if (!isPlainObject(v)) throw invalid(`${field} must be an object`, { field });
  return v;
}

// Control characters except tab/newline are never allowed in user text.
// eslint-disable-next-line no-control-regex
const CONTROL = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/;

export interface StrOpts {
  min?: number;
  max: number;
  pattern?: RegExp;
  trim?: boolean; // default true
  multiline?: boolean; // allow \n (default false)
}

export function str(v: unknown, field: string, opts: StrOpts): string {
  if (typeof v !== "string") throw invalid(`${field} must be a string`, { field });
  const s = opts.trim === false ? v : v.trim();
  const len = [...s].length;
  if (len < (opts.min ?? 0)) throw invalid(`${field} must be at least ${opts.min} characters`, { field });
  if (len > opts.max) throw invalid(`${field} must be at most ${opts.max} characters`, { field });
  if (CONTROL.test(s) || (!opts.multiline && /[\r\n]/.test(s))) {
    throw invalid(`${field} contains invalid characters`, { field });
  }
  if (opts.pattern && !opts.pattern.test(s)) throw invalid(`${field} has an invalid format`, { field });
  return s;
}

export function optStr(v: unknown, field: string, opts: StrOpts): string | null {
  if (v === undefined || v === null || v === "") return null;
  return str(v, field, opts);
}

export function bool(v: unknown, field: string): boolean {
  if (typeof v !== "boolean") throw invalid(`${field} must be a boolean`, { field });
  return v;
}

export function optBool(v: unknown, field: string, dflt: boolean): boolean {
  return v === undefined || v === null ? dflt : bool(v, field);
}

export function int(v: unknown, field: string, min: number, max: number): number {
  if (typeof v !== "number" || !Number.isInteger(v)) throw invalid(`${field} must be an integer`, { field });
  if (v < min || v > max) throw invalid(`${field} must be between ${min} and ${max}`, { field });
  return v;
}

export function oneOf<T extends string>(v: unknown, field: string, values: readonly T[]): T {
  if (typeof v !== "string" || !(values as readonly string[]).includes(v)) {
    throw invalid(`${field} must be one of ${values.join(", ")}`, { field });
  }
  return v as T;
}

export function optOneOf<T extends string>(v: unknown, field: string, values: readonly T[], dflt: T): T {
  return v === undefined || v === null ? dflt : oneOf(v, field, values);
}

/** https URL (Storage download URLs, profile photos). */
export function optHttpsUrl(v: unknown, field: string): string | null {
  const s = optStr(v, field, { max: 2048 });
  if (s === null) return null;
  let u: URL;
  try {
    u = new URL(s);
  } catch {
    throw invalid(`${field} must be a valid URL`, { field });
  }
  if (u.protocol !== "https:") throw invalid(`${field} must be an https URL`, { field });
  return s;
}

/** Firestore document id: non-empty, no slashes, not "." / "..", not __reserved__. */
export const DOC_ID = /^(?!\.\.?$)(?!__.*__$)[^/]{1,1500}$/;

export function docId(v: unknown, field: string, max = 200): string {
  const s = str(v, field, { min: 1, max, trim: false });
  if (!DOC_ID.test(s)) throw invalid(`${field} is not a valid id`, { field });
  return s;
}

export function optDocId(v: unknown, field: string, max = 200): string | null {
  return v === undefined || v === null || v === "" ? null : docId(v, field, max);
}

/** Calendar date "YYYY-MM-DD" that actually exists. */
export function isoDate(v: unknown, field: string): string {
  const s = str(v, field, { min: 10, max: 10, pattern: /^\d{4}-\d{2}-\d{2}$/ });
  const d = new Date(`${s}T00:00:00Z`);
  if (Number.isNaN(d.getTime()) || d.toISOString().slice(0, 10) !== s) {
    throw invalid(`${field} is not a real date`, { field });
  }
  return s;
}

/** Whole years between dob ("YYYY-MM-DD") and today ("YYYY-MM-DD"). */
export function ageOn(dob: string, today: string): number {
  const [y1, m1, d1] = dob.split("-").map(Number);
  const [y2, m2, d2] = today.split("-").map(Number);
  let age = y2 - y1;
  if (m2 < m1 || (m2 === m1 && d2 < d1)) age--;
  return age;
}
