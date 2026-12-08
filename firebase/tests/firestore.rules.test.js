const fs = require("node:fs");
const path = require("node:path");
const { initializeTestEnvironment, assertFails, assertSucceeds } = require("@firebase/rules-unit-testing");
const {
  doc, getDoc, setDoc, updateDoc, deleteDoc, collection, query, where, getDocs, orderBy, serverTimestamp,
} = require("firebase/firestore");

const PROJECT = "demo-friendtrap-rules";
let env;

const quiz = (over = {}) => ({
  quizId: "q1", ownerId: "alice", status: "published", visibility: "public", title: "Quiz",
  settings: { allowAnonymous: true, participantDetails: "before", allowAnswerReview: true, showLeaderboard: true },
  questions: [], ...over,
});

beforeAll(async () => {
  const [host, port] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8080").split(":");
  env = await initializeTestEnvironment({
    projectId: PROJECT,
    firestore: { host, port: Number(port), rules: fs.readFileSync(path.join(__dirname, "..", "firestore.rules"), "utf8") },
  });
});
afterAll(async () => env && env.cleanup());

beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await setDoc(doc(db, "users/alice"), {
      uid: "alice", username: "alice", displayName: "Alice", photoUrl: null, bio: "", plan: "free", isActive: true,
      stats: { quizzesCreated: 1, activeQuizzes: 1, totalParticipants: 0, attemptsMade: 0, perfectScores: 0 },
    });
    await setDoc(doc(db, "users/alice/private/settings"), { email: "a@x.com", privacySettings: { hideFromLeaderboards: false } });
    await setDoc(doc(db, "quizzes/q1"), quiz());
    await setDoc(doc(db, "quizzes/q1/secret/answerKey"), { answers: { a: "b" }, accessKey: null });
    await setDoc(doc(db, "quizzes/q1/leaderboard/bob"), { participantId: "bob", score: 80 });
    await setDoc(doc(db, "quizzes/qp"), quiz({ quizId: "qp", visibility: "private" }));
    await setDoc(doc(db, "quizzes/qd"), quiz({ quizId: "qd", status: "disabled" }));
    await setDoc(doc(db, "quizzes/qnl"), quiz({ quizId: "qnl", settings: { showLeaderboard: false } }));
    await setDoc(doc(db, "quizzes/qnl/leaderboard/bob"), { participantId: "bob", score: 80 });
    await setDoc(doc(db, "quizAttempts/q1_bob"), { quizId: "q1", ownerId: "alice", participantId: "bob", score: 80 });
    await setDoc(doc(db, "drafts/d1"), { ownerId: "alice", title: "Draft", publishedQuizId: "q1" });
    await setDoc(doc(db, "notifications/n1"), { userId: "alice", type: "quizCompleted", title: "t", message: "m", read: false });
    await setDoc(doc(db, "reports/r1"), { reporterId: "bob", status: "open" });
    await setDoc(doc(db, "templates/t1"), { title: "Template" });
    await setDoc(doc(db, "leaderboards/all_bob"), { period: "all", uid: "bob", points: 80 });
    await setDoc(doc(db, "achievements/bob_FIRST_QUIZ"), { uid: "bob", type: "FIRST_QUIZ" });
    await setDoc(doc(db, "usernames/alice"), { uid: "alice" });
  });
});

const as = (uid, claims) => env.authenticatedContext(uid, claims).firestore();
const anon = () => env.unauthenticatedContext().firestore();

describe("users", () => {
  test("signed-in users can read profiles; anonymous visitors cannot", async () => {
    await assertSucceeds(getDoc(doc(as("bob"), "users/alice")));
    await assertFails(getDoc(doc(anon(), "users/alice")));
  });
  test("owner can update only displayName/photoUrl/bio", async () => {
    const db = as("alice");
    await assertSucceeds(updateDoc(doc(db, "users/alice"), { displayName: "Alice B", bio: "hi", photoUrl: "https://x.y/p.png" }));
    await assertFails(updateDoc(doc(db, "users/alice"), { plan: "premium" }));
    await assertFails(updateDoc(doc(db, "users/alice"), { "stats.totalParticipants": 999 }));
    await assertFails(updateDoc(doc(db, "users/alice"), { username: "boss" }));
    await assertFails(updateDoc(doc(db, "users/alice"), { displayName: "" }));
    await assertFails(updateDoc(doc(db, "users/alice"), { photoUrl: "javascript:alert(1)" }));
  });
  test("others cannot update; nobody can create or delete profiles", async () => {
    await assertFails(updateDoc(doc(as("bob"), "users/alice"), { displayName: "pwned" }));
    await assertFails(setDoc(doc(as("bob"), "users/bob"), { uid: "bob", displayName: "Bob" }));
    await assertFails(deleteDoc(doc(as("alice"), "users/alice")));
  });
  test("private settings are owner-only and validated", async () => {
    await assertSucceeds(getDoc(doc(as("alice"), "users/alice/private/settings")));
    await assertFails(getDoc(doc(as("bob"), "users/alice/private/settings")));
    await assertSucceeds(updateDoc(doc(as("alice"), "users/alice/private/settings"), {
      notificationSettings: { quizCompleted: false, perfectScore: true, milestones: true, achievements: true, weeklyLeaderboard: false },
    }));
    await assertFails(updateDoc(doc(as("alice"), "users/alice/private/settings"), { notificationSettings: { quizCompleted: "no" } }));
    await assertFails(updateDoc(doc(as("alice"), "users/alice/private/settings"), { email: "evil@x.com" }));
    await assertFails(updateDoc(doc(as("alice"), "users/alice/private/settings"), { isAdmin: true }));
  });
  test("device tokens and block list are owner-only", async () => {
    await assertSucceeds(setDoc(doc(as("alice"), "users/alice/devices/tok1"), { token: "tok1", platform: "android", updatedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(as("alice"), "users/alice/devices/tok2"), { token: "other", platform: "android", updatedAt: serverTimestamp() }));
    await assertFails(setDoc(doc(as("bob"), "users/alice/devices/tok3"), { token: "tok3", platform: "web", updatedAt: serverTimestamp() }));
    await assertSucceeds(setDoc(doc(as("alice"), "users/alice/blocked/bob"), { createdAt: serverTimestamp(), displayName: "Bob" }));
    await assertFails(setDoc(doc(as("alice"), "users/alice/blocked/alice"), { createdAt: serverTimestamp() }));
    await assertFails(getDoc(doc(as("bob"), "users/alice/blocked/bob")));
  });
  test("usernames are server-only", async () => {
    await assertFails(getDoc(doc(as("bob"), "usernames/alice")));
    await assertFails(setDoc(doc(as("bob"), "usernames/bob"), { uid: "bob" }));
  });
});

describe("drafts", () => {
  test("owner can create, read, update, list and delete their drafts", async () => {
    const db = as("alice");
    await assertSucceeds(setDoc(doc(db, "drafts/d2"), { ownerId: "alice", title: "New", questions: [], updatedAt: serverTimestamp() }));
    await assertSucceeds(getDoc(doc(db, "drafts/d1")));
    await assertSucceeds(updateDoc(doc(db, "drafts/d1"), { title: "Renamed" }));
    await assertSucceeds(getDocs(query(collection(db, "drafts"), where("ownerId", "==", "alice"))));
    await assertSucceeds(getDocs(query(collection(db, "drafts"), where("ownerId", "==", "alice"), where("publishedQuizId", "==", "q1"))));
    await assertSucceeds(deleteDoc(doc(db, "drafts/d2")));
  });
  test("ownerId must be the caller and cannot be changed", async () => {
    await assertFails(setDoc(doc(as("bob"), "drafts/d3"), { ownerId: "alice", title: "Spoof" }));
    await assertFails(updateDoc(doc(as("alice"), "drafts/d1"), { ownerId: "bob" }));
  });
  test("others cannot read, list or edit drafts", async () => {
    await assertFails(getDoc(doc(as("bob"), "drafts/d1")));
    await assertFails(getDocs(query(collection(as("bob"), "drafts"), where("ownerId", "==", "alice"))));
    await assertFails(updateDoc(doc(as("bob"), "drafts/d1"), { title: "x" }));
    await assertFails(deleteDoc(doc(as("bob"), "drafts/d1")));
  });
  test("publishedQuizId is server-managed and unknown fields are rejected", async () => {
    await assertFails(updateDoc(doc(as("alice"), "drafts/d1"), { publishedQuizId: "other" }));
    await assertFails(setDoc(doc(as("alice"), "drafts/d4"), { ownerId: "alice", publishedQuizId: "q1" }));
    await assertFails(setDoc(doc(as("alice"), "drafts/d5"), { ownerId: "alice", score: 100 }));
  });
});

describe("quizzes", () => {
  test("published public quizzes are readable by anyone; nobody writes", async () => {
    await assertSucceeds(getDoc(doc(anon(), "quizzes/q1")));
    await assertFails(setDoc(doc(as("alice"), "quizzes/q9"), quiz({ quizId: "q9" })));
    await assertFails(updateDoc(doc(as("alice"), "quizzes/q1"), { title: "x" }));
  });
  test("answerKey is denied to every client including the owner", async () => {
    await assertFails(getDoc(doc(as("alice"), "quizzes/q1/secret/answerKey")));
    await assertFails(getDoc(doc(as("bob"), "quizzes/q1/secret/answerKey")));
    await assertFails(getDoc(doc(as("admin", { admin: true }), "quizzes/q1/secret/answerKey")));
    await assertFails(setDoc(doc(as("alice"), "quizzes/q1/secret/answerKey"), { answers: {} }));
  });
  test("private quizzes are owner-only", async () => {
    await assertSucceeds(getDoc(doc(as("alice"), "quizzes/qp")));
    await assertFails(getDoc(doc(as("bob"), "quizzes/qp")));
    await assertFails(getDoc(doc(anon(), "quizzes/qp")));
  });
  test("disabled quizzes are owner-only", async () => {
    await assertSucceeds(getDoc(doc(as("alice"), "quizzes/qd")));
    await assertFails(getDoc(doc(as("bob"), "quizzes/qd")));
  });
  test("Explore query on public+published is allowed; unfiltered listing is not", async () => {
    await assertSucceeds(getDocs(query(collection(as("bob"), "quizzes"), where("visibility", "==", "public"), where("status", "==", "published"))));
    await assertFails(getDocs(collection(as("bob"), "quizzes")));
  });
  test("quiz leaderboard needs showLeaderboard (owner always)", async () => {
    await assertSucceeds(getDoc(doc(as("bob"), "quizzes/q1/leaderboard/bob")));
    await assertFails(getDoc(doc(as("bob"), "quizzes/qnl/leaderboard/bob")));
    await assertSucceeds(getDoc(doc(as("alice"), "quizzes/qnl/leaderboard/bob")));
    await assertFails(setDoc(doc(as("bob"), "quizzes/q1/leaderboard/bob"), { score: 100 }));
  });
});

describe("attempts", () => {
  test("readable only by the quiz owner or the participant", async () => {
    await assertSucceeds(getDoc(doc(as("alice"), "quizAttempts/q1_bob")));
    await assertSucceeds(getDoc(doc(as("bob"), "quizAttempts/q1_bob")));
    await assertFails(getDoc(doc(as("carol"), "quizAttempts/q1_bob")));
    await assertFails(getDoc(doc(anon(), "quizAttempts/q1_bob")));
  });
  test("owner and participant list queries are allowed; broad ones are not", async () => {
    await assertSucceeds(getDocs(query(collection(as("alice"), "quizAttempts"), where("quizId", "==", "q1"), where("ownerId", "==", "alice"), orderBy("score", "desc"))));
    await assertSucceeds(getDocs(query(collection(as("bob"), "quizAttempts"), where("participantId", "==", "bob"), orderBy("completedAt", "desc"))));
    await assertFails(getDocs(query(collection(as("carol"), "quizAttempts"), where("quizId", "==", "q1"))));
  });
  test("clients can never write attempts (scores are server-computed)", async () => {
    await assertFails(setDoc(doc(as("bob"), "quizAttempts/q1_carol"), { quizId: "q1", ownerId: "alice", participantId: "bob", score: 100 }));
    await assertFails(updateDoc(doc(as("bob"), "quizAttempts/q1_bob"), { score: 100 }));
    await assertFails(deleteDoc(doc(as("alice"), "quizAttempts/q1_bob")));
  });
});

describe("notifications", () => {
  test("only the recipient reads them and may flip only `read`", async () => {
    await assertSucceeds(getDoc(doc(as("alice"), "notifications/n1")));
    await assertFails(getDoc(doc(as("bob"), "notifications/n1")));
    await assertSucceeds(updateDoc(doc(as("alice"), "notifications/n1"), { read: true }));
    await assertFails(updateDoc(doc(as("alice"), "notifications/n1"), { read: "yes" }));
    await assertFails(updateDoc(doc(as("alice"), "notifications/n1"), { title: "edited" }));
    await assertFails(updateDoc(doc(as("alice"), "notifications/n1"), { read: true, userId: "bob" }));
    await assertFails(updateDoc(doc(as("bob"), "notifications/n1"), { read: true }));
    await assertFails(setDoc(doc(as("alice"), "notifications/n2"), { userId: "alice", read: false }));
    await assertFails(deleteDoc(doc(as("alice"), "notifications/n1")));
  });
});

describe("other collections", () => {
  test("reports are admin-read only", async () => {
    await assertSucceeds(getDoc(doc(as("admin", { admin: true }), "reports/r1")));
    await assertFails(getDoc(doc(as("bob"), "reports/r1")));
    await assertFails(setDoc(doc(as("bob"), "reports/r2"), { reporterId: "bob" }));
  });
  test("templates are public read-only", async () => {
    await assertSucceeds(getDoc(doc(anon(), "templates/t1")));
    await assertFails(setDoc(doc(as("alice"), "templates/t2"), { title: "x" }));
  });
  test("leaderboards and achievements are signed-in read-only", async () => {
    await assertSucceeds(getDoc(doc(as("carol"), "leaderboards/all_bob")));
    await assertFails(getDoc(doc(anon(), "leaderboards/all_bob")));
    await assertFails(setDoc(doc(as("bob"), "leaderboards/all_bob"), { points: 9999 }));
    await assertSucceeds(getDoc(doc(as("carol"), "achievements/bob_FIRST_QUIZ")));
    await assertFails(setDoc(doc(as("bob"), "achievements/bob_HUNDRED"), { uid: "bob", type: "HUNDRED" }));
  });
  test("server-only collections deny everything", async () => {
    for (const p of ["rateLimits/bob", "stats/daily-2026-12-08", "purchases/x", "attemptStarts/q1_bob"]) {
      await assertFails(getDoc(doc(as("bob"), p)));
      await assertFails(setDoc(doc(as("bob"), p), { x: 1 }));
    }
  });
});
