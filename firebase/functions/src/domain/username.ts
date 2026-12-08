/** Usernames: 3-20 chars, starts with a letter, then letters/digits/underscore/dot, no ".." and no trailing dot. */
export const USERNAME_PATTERN = /^[a-z][a-z0-9_.]{2,19}$/;

export const RESERVED_USERNAMES = new Set([
  "admin", "administrator", "root", "support", "help", "friendtrap", "official", "moderator", "mod",
  "system", "staff", "team", "null", "undefined", "anonymous", "guest", "me", "you", "api", "www", "q",
  "play", "explore", "settings", "login", "signup", "about", "privacy", "terms",
]);

export type UsernameProblem = "invalid" | "reserved";

export function normalizeUsername(raw: string): string {
  return raw.trim().toLowerCase();
}

/** Returns null when the (normalised) username is acceptable, otherwise why not. */
export function usernameProblem(raw: unknown): UsernameProblem | null {
  if (typeof raw !== "string") return "invalid";
  const u = normalizeUsername(raw);
  if (!USERNAME_PATTERN.test(u) || u.includes("..") || u.endsWith(".")) return "invalid";
  if (RESERVED_USERNAMES.has(u) || u.startsWith("friendtrap")) return "reserved";
  return null;
}
