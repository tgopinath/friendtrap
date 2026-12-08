import { callable, requireAuth } from "../lib/callable";
import { db, FieldValue } from "../lib/firebase";
import { fail } from "../lib/errors";
import { parseCheckUsername, parseCreateProfile } from "../domain/requests";
import { istDay } from "../domain/periods";
import { normalizeUsername, usernameProblem } from "../domain/username";
import { DEFAULT_NOTIFICATION_SETTINGS } from "../domain/notifications";

export const createProfile = callable("createProfile", async (req) => {
  const caller = requireAuth(req);
  if (caller.isGuest) {
    fail("failed-precondition", "Sign in with Google or email to create a profile.", { reason: "anonymous" });
  }
  const input = parseCreateProfile(req.data, istDay(new Date()));
  const userRef = db.collection("users").doc(caller.uid);
  const nameRef = db.collection("usernames").doc(input.usernameLower);
  const settingsRef = userRef.collection("private").doc("settings");

  await db.runTransaction(async (tx) => {
    const [user, name] = await Promise.all([tx.get(userRef), tx.get(nameRef)]);
    if (user.exists) fail("already-exists", "You already have a profile.", { reason: "profile-exists" });
    if (name.exists) fail("already-exists", "That username is taken.", { reason: "username-taken" });
    const now = FieldValue.serverTimestamp();
    tx.create(nameRef, { uid: caller.uid });
    tx.create(userRef, {
      uid: caller.uid,
      username: input.username,
      displayName: input.displayName,
      photoUrl: input.photoUrl,
      bio: input.bio,
      createdAt: now,
      isActive: true,
      plan: "free",
      planExpiresAt: null,
      isAnonymousAccount: false,
      stats: { quizzesCreated: 0, activeQuizzes: 0, totalParticipants: 0, attemptsMade: 0, perfectScores: 0 },
      streak: { current: 0, best: 0, lastDay: null },
    });
    tx.set(settingsRef, {
      email: caller.email,
      dateOfBirth: input.dateOfBirth,
      acceptedTermsAt: now,
      privacySettings: { hideFromLeaderboards: false, showProfileOnQuizzes: true },
      notificationSettings: { ...DEFAULT_NOTIFICATION_SETTINGS },
    });
  });
  return { uid: caller.uid, username: input.username };
});

export const checkUsername = callable("checkUsername", async (req) => {
  requireAuth(req);
  const { username } = parseCheckUsername(req.data);
  const problem = usernameProblem(username);
  if (problem) return { available: false, reason: problem };
  const taken = (await db.collection("usernames").doc(normalizeUsername(username)).get()).exists;
  return taken ? { available: false, reason: "taken" } : { available: true };
});
