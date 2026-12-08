import type { Query } from "firebase-admin/firestore";
import { callable, requireAdmin } from "../lib/callable";
import { db, auth, FieldValue, FieldPath, AggregateField, DocumentSnapshot } from "../lib/firebase";
import { fail } from "../lib/errors";
import { toPlain } from "../lib/serialize";
import { parseAdminListReports, parseAdminModerate, parseAdminSearchUsers, parseEmpty } from "../domain/requests";
import { normalizeUsername } from "../domain/username";
import { dailyStatsId, istDay, previousDay } from "../domain/periods";

const count = async (q: Query) => (await q.count().get()).data().count;

/** stats/daily-* for the last `n` IST days, newest first. */
async function lastDailyStats(n: number) {
  const refs = [];
  let day = istDay(new Date());
  for (let i = 0; i < n; i++) {
    refs.push(db.collection("stats").doc(dailyStatsId(day)));
    day = previousDay(day);
  }
  return db.getAll(...refs);
}

export const adminStats = callable("adminStats", async (req) => {
  requireAdmin(req);
  parseEmpty(req.data);
  const quizzes = db.collection("quizzes");
  const [usersTotal, premiumUsers, disabledUsers, quizzesTotal, published, disabled, removed, attempts, openReports, funnel, daily] =
    await Promise.all([
      count(db.collection("users")),
      count(db.collection("users").where("plan", "==", "premium")),
      count(db.collection("users").where("isActive", "==", false)),
      count(quizzes),
      count(quizzes.where("status", "==", "published")),
      count(quizzes.where("status", "==", "disabled")),
      count(quizzes.where("status", "==", "removed")),
      count(db.collection("quizAttempts")),
      count(db.collection("reports").where("status", "==", "open")),
      quizzes
        .aggregate({
          linkClicks: AggregateField.sum("stats.linkClicks"),
          starts: AggregateField.sum("stats.starts"),
          attempts: AggregateField.sum("stats.totalAttempts"),
          shares: AggregateField.sum("stats.shares"),
          averageScore: AggregateField.average("stats.averageScore"),
        })
        .get(),
      lastDailyStats(14),
    ]);
  const f = funnel.data();
  const starts = f.starts ?? 0;
  return {
    users: { total: usersTotal, premium: premiumUsers, disabled: disabledUsers },
    quizzes: { total: quizzesTotal, published, disabled, removed },
    attempts: { total: attempts },
    reports: { open: openReports },
    funnel: {
      linkClicks: f.linkClicks ?? 0,
      starts,
      attempts: f.attempts ?? 0,
      shares: f.shares ?? 0,
      completionRate: starts > 0 ? Math.round(((f.attempts ?? 0) / starts) * 1000) / 1000 : null,
      averageScore: f.averageScore ?? null,
    },
    daily: daily.filter((d) => d.exists).map((d) => ({ id: d.id, ...toPlain<Record<string, unknown>>(d.data()) })),
    generatedAt: Date.now(),
  };
});

export const adminListReports = callable("adminListReports", async (req) => {
  requireAdmin(req);
  const { status, limit, startAfter } = parseAdminListReports(req.data);
  let q: Query = db.collection("reports");
  if (status !== "all") q = q.where("status", "==", status);
  q = q.orderBy("createdAt", "desc");
  if (startAfter) {
    const cursor = await db.collection("reports").doc(startAfter).get();
    if (!cursor.exists) fail("invalid-argument", "startAfter is not a report id.", { field: "startAfter" });
    q = q.startAfter(cursor);
  }
  const snap = await q.limit(limit).get();
  return {
    reports: snap.docs.map((d) => ({ id: d.id, ...toPlain<Record<string, unknown>>(d.data()) })),
    nextCursor: snap.size === limit ? snap.docs[snap.size - 1].id : null,
  };
});

async function resolveReport(reportId: string | null, status: "dismissed" | "actioned", adminUid: string, action: string) {
  if (!reportId) return;
  const ref = db.collection("reports").doc(reportId);
  const snap = await ref.get();
  if (!snap.exists) fail("not-found", "Report not found.");
  await ref.update({ status, resolvedBy: adminUid, resolvedAt: FieldValue.serverTimestamp(), resolution: action });
}

export const adminModerate = callable("adminModerate", async (req) => {
  const admin = requireAdmin(req);
  const { action, targetId, reportId } = parseAdminModerate(req.data);

  if (action === "dismiss") {
    await resolveReport(reportId, "dismissed", admin.uid, action);
    return { ok: true };
  }

  if (action === "removeQuiz" || action === "restoreQuiz") {
    const quizRef = db.collection("quizzes").doc(targetId);
    await db.runTransaction(async (tx) => {
      const quiz = await tx.get(quizRef);
      if (!quiz.exists) fail("not-found", "Quiz not found.");
      const ownerRef = db.collection("users").doc(quiz.get("ownerId") as string);
      const owner = await tx.get(ownerRef);
      const wasPublished = quiz.get("status") === "published";
      if (action === "removeQuiz") {
        tx.update(quizRef, { status: "removed", moderatedAt: FieldValue.serverTimestamp(), moderatedBy: admin.uid });
        if (wasPublished && owner.exists) tx.update(ownerRef, { "stats.activeQuizzes": FieldValue.increment(-1) });
      } else {
        tx.update(quizRef, {
          status: "published",
          exploreHidden: false,
          trendingScore: 0,
          moderatedAt: FieldValue.serverTimestamp(),
          moderatedBy: admin.uid,
        });
        if (!wasPublished && owner.exists) tx.update(ownerRef, { "stats.activeQuizzes": FieldValue.increment(1) });
      }
    });
    await resolveReport(reportId, action === "removeQuiz" ? "actioned" : "dismissed", admin.uid, action);
    return { ok: true };
  }

  // disableUser / enableUser
  const userRef = db.collection("users").doc(targetId);
  const user = await userRef.get();
  if (!user.exists) fail("not-found", "User not found.");
  if (targetId === admin.uid && action === "disableUser") fail("invalid-argument", "You can't disable yourself.");
  const disabled = action === "disableUser";
  await userRef.update({ isActive: !disabled });
  try {
    await auth.updateUser(targetId, { disabled });
    if (disabled) await auth.revokeRefreshTokens(targetId);
  } catch (err) {
    if ((err as { code?: string }).code !== "auth/user-not-found") throw err;
  }
  await resolveReport(reportId, disabled ? "actioned" : "dismissed", admin.uid, action);
  return { ok: true };
});

async function userSummary(snap: DocumentSnapshot, email: string | null = null) {
  const d = snap.data() ?? {};
  return toPlain({
    uid: snap.id,
    username: d.username ?? null,
    displayName: d.displayName ?? null,
    photoUrl: d.photoUrl ?? null,
    plan: d.plan ?? "free",
    planExpiresAt: d.planExpiresAt ?? null,
    isActive: d.isActive !== false,
    createdAt: d.createdAt ?? null,
    stats: d.stats ?? null,
    email,
  });
}

export const adminSearchUsers = callable("adminSearchUsers", async (req) => {
  requireAdmin(req);
  const { query } = parseAdminSearchUsers(req.data);
  const found = new Map<string, { snap: DocumentSnapshot; email: string | null }>();

  if (query.includes("@")) {
    try {
      const u = await auth.getUserByEmail(query);
      const snap = await db.collection("users").doc(u.uid).get();
      if (snap.exists) found.set(u.uid, { snap, email: u.email ?? null });
    } catch {
      /* no such email */
    }
  }
  if (/^[A-Za-z0-9]{6,128}$/.test(query)) {
    const snap = await db.collection("users").doc(query).get();
    if (snap.exists) found.set(snap.id, { snap, email: null });
  }
  const prefix = normalizeUsername(query.replace(/^@/, ""));
  if (prefix) {
    const names = await db
      .collection("usernames")
      .where(FieldPath.documentId(), ">=", prefix)
      .where(FieldPath.documentId(), "<", prefix + "")
      .limit(20)
      .get();
    const snaps = await Promise.all(names.docs.map((n) => db.collection("users").doc(n.get("uid") as string).get()));
    for (const s of snaps) if (s.exists && !found.has(s.id)) found.set(s.id, { snap: s, email: null });
  }
  const users = await Promise.all([...found.values()].slice(0, 20).map((f) => userSummary(f.snap, f.email)));
  return { users };
});
