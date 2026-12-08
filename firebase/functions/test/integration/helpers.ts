import { randomUUID } from "node:crypto";
import { db } from "../../src/lib/firebase";

export const PROJECT = process.env.GCLOUD_PROJECT || "demo-friendtrap";
const AUTH = `http://${process.env.FIREBASE_AUTH_EMULATOR_HOST || "127.0.0.1:9099"}`;
const FUNCTIONS = `http://127.0.0.1:5001/${PROJECT}/asia-south1`;

export { db };

export interface TestUser {
  uid: string;
  idToken: string;
  email?: string;
  password?: string;
}

async function authPost(path: string, body: unknown) {
  const res = await fetch(`${AUTH}/identitytoolkit.googleapis.com/v1/${path}?key=fake-api-key`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  const json = (await res.json()) as Record<string, string>;
  if (!res.ok) throw new Error(`auth ${path} failed: ${JSON.stringify(json)}`);
  return json;
}

export async function signUp(prefix = "user"): Promise<TestUser> {
  const email = `${prefix}-${randomUUID().slice(0, 8)}@example.com`;
  const password = "test-password-123";
  const r = await authPost("accounts:signUp", { email, password, returnSecureToken: true });
  return { uid: r.localId, idToken: r.idToken, email, password };
}

export async function signInAnonymously(): Promise<TestUser> {
  const r = await authPost("accounts:signUp", { returnSecureToken: true });
  return { uid: r.localId, idToken: r.idToken };
}

export async function refreshToken(u: TestUser): Promise<TestUser> {
  const r = await authPost("accounts:signInWithPassword", { email: u.email, password: u.password, returnSecureToken: true });
  return { ...u, idToken: r.idToken };
}

export class CallError extends Error {
  constructor(public status: string, message: string, public details?: unknown) {
    super(`${status}: ${message}`);
  }
}

export async function call<T = any>(name: string, data: unknown, user?: TestUser): Promise<T> {
  const headers: Record<string, string> = { "Content-Type": "application/json" };
  if (user) headers.Authorization = `Bearer ${user.idToken}`;
  const res = await fetch(`${FUNCTIONS}/${name}`, { method: "POST", headers, body: JSON.stringify({ data }) });
  const json = (await res.json()) as { result?: T; error?: { status: string; message: string; details?: unknown } };
  if (json.error) throw new CallError(json.error.status, json.error.message, json.error.details);
  return json.result as T;
}

/** Expects a callable to fail with the given HttpsError status (e.g. "ALREADY_EXISTS"). */
export async function expectCallError(p: Promise<unknown>, status: string): Promise<CallError> {
  try {
    await p;
  } catch (e) {
    if (!(e instanceof CallError)) throw e;
    expect(e.status).toBe(status);
    return e;
  }
  throw new Error(`expected ${status} but call succeeded`);
}

export async function fetchQuizPage(path: string): Promise<Response> {
  return fetch(`${FUNCTIONS}/quizPage${path}`, { headers: { "x-forwarded-host": "friendtrap.test" } });
}

export async function waitFor<T>(fn: () => Promise<T | null | undefined | false>, timeoutMs = 20000): Promise<T> {
  const start = Date.now();
  for (;;) {
    const v = await fn();
    if (v) return v;
    if (Date.now() - start > timeoutMs) throw new Error("waitFor timed out");
    await new Promise((r) => setTimeout(r, 250));
  }
}

let counter = 0;
export async function registeredUser(displayName: string): Promise<TestUser> {
  const u = await signUp(displayName.toLowerCase());
  const username = `${displayName.toLowerCase().replace(/[^a-z]/g, "")}${Date.now().toString(36)}${counter++}`.slice(0, 20);
  await call("createProfile", { username, displayName, acceptedTerms: true }, u);
  return u;
}

export function question(i: number) {
  return {
    id: `q${i}`,
    text: `What is my favourite thing #${i}?`,
    category: "personal",
    options: [
      { id: "a", text: "Biryani" },
      { id: "b", text: "Dosa" },
      { id: "c", text: "Pizza" },
      { id: "d", text: "Noodles" },
    ],
    correctOptionId: "b",
  };
}

export async function createDraft(owner: TestUser, over: Record<string, unknown> = {}, n = 5): Promise<string> {
  const ref = db.collection("drafts").doc();
  await ref.set({
    ownerId: owner.uid,
    title: "How well do you know me?",
    description: "Prove it!",
    theme: "sunset",
    category: "bestfriends",
    visibility: "public",
    settings: { allowAnonymous: true, participantDetails: "before", allowAnswerReview: true, showLeaderboard: true },
    questions: Array.from({ length: n }, (_, i) => question(i + 1)),
    updatedAt: new Date(),
    ...over,
  });
  return ref.id;
}

export async function publish(owner: TestUser, over: Record<string, unknown> = {}, n = 5) {
  const draftId = await createDraft(owner, over, n);
  const r = await call<{ quizId: string; slug: string; url: string; accessKey?: string }>("publishQuiz", { draftId }, owner);
  return { ...r, draftId };
}

/** Answers with `correct` right answers out of 5 questions. */
export function answers(correct: number, n = 5): Record<string, string> {
  const out: Record<string, string> = {};
  for (let i = 1; i <= n; i++) out[`q${i}`] = i <= correct ? "b" : "a";
  return out;
}
