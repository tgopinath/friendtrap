import { randomInt } from "node:crypto";

/** Lowercase letters and digits without look-alikes (0/o, 1/l/i). */
export const SLUG_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
export const SLUG_LENGTH = 8;
export const ACCESS_KEY_LENGTH = 16;
export const SLUG_PATTERN = new RegExp(`^[${SLUG_ALPHABET}]{${SLUG_LENGTH}}$`);
export const ACCESS_KEY_PATTERN = new RegExp(`^[${SLUG_ALPHABET}]{${ACCESS_KEY_LENGTH}}$`);

export type RandomIntFn = (maxExclusive: number) => number;

const secureRandom: RandomIntFn = (max) => randomInt(max);

function randomString(length: number, rand: RandomIntFn): string {
  let out = "";
  for (let i = 0; i < length; i++) out += SLUG_ALPHABET[rand(SLUG_ALPHABET.length)];
  return out;
}

export function generateSlug(rand: RandomIntFn = secureRandom): string {
  return randomString(SLUG_LENGTH, rand);
}

/** Secret for private quiz links (`?k=`). */
export function generateAccessKey(rand: RandomIntFn = secureRandom): string {
  return randomString(ACCESS_KEY_LENGTH, rand);
}

export function isValidSlug(s: unknown): s is string {
  return typeof s === "string" && SLUG_PATTERN.test(s);
}

export function isValidAccessKey(s: unknown): s is string {
  return typeof s === "string" && ACCESS_KEY_PATTERN.test(s);
}

/** Builds the public quiz URL. */
export function quizUrl(linkHost: string, slug: string, accessKey?: string | null): string {
  const base = `https://${linkHost}/q/${slug}`;
  return accessKey ? `${base}?k=${encodeURIComponent(accessKey)}` : base;
}
