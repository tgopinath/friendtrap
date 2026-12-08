import { createHash } from "node:crypto";
import { logger } from "firebase-functions";
import { callable, requireAuth } from "../lib/callable";
import { db, FieldValue, Timestamp } from "../lib/firebase";
import { fail } from "../lib/errors";
import { ANDROID_PACKAGE_NAME, isEmulator } from "../lib/config";
import { parseVerifyPurchase } from "../domain/requests";
import { entitlementFromPlay, PREMIUM_PRODUCTS, PremiumProductId, PlaySubscriptionLike } from "../domain/plan";

/** Queries the Google Play Developer API (purchases.subscriptionsv2.get) with Application Default Credentials. */
async function fetchPlaySubscription(token: string): Promise<PlaySubscriptionLike> {
  const { androidpublisher, auth } = await import("@googleapis/androidpublisher");
  const client = androidpublisher({
    version: "v3",
    auth: new auth.GoogleAuth({ scopes: ["https://www.googleapis.com/auth/androidpublisher"] }),
  });
  const res = await client.purchases.subscriptionsv2.get({ packageName: ANDROID_PACKAGE_NAME, token });
  return res.data as PlaySubscriptionLike;
}

async function entitlementExpiry(productId: PremiumProductId, token: string, nowMs: number): Promise<{ expiresAtMs: number; source: string }> {
  if (isEmulator() && token.startsWith("test-")) {
    return { expiresAtMs: nowMs + PREMIUM_PRODUCTS[productId].periodDays * 86400000, source: "emulator-test" };
  }
  let sub: PlaySubscriptionLike;
  try {
    sub = await fetchPlaySubscription(token);
  } catch (err) {
    logger.warn("Play verification failed", { err: String(err) });
    fail("invalid-argument", "We couldn't verify this purchase.", { reason: "play-verification-failed" });
  }
  const exp = entitlementFromPlay(sub, productId, nowMs);
  if (exp === null) fail("failed-precondition", "This subscription isn't active.", { reason: "not-entitled" });
  return { expiresAtMs: exp, source: "play" };
}

export const verifyPurchase = callable("verifyPurchase", async (req) => {
  const caller = requireAuth(req);
  if (caller.isGuest) fail("failed-precondition", "Sign in to go premium.", { reason: "anonymous" });
  const { productId, purchaseToken } = parseVerifyPurchase(req.data);
  const nowMs = Date.now();
  const { expiresAtMs, source } = await entitlementExpiry(productId, purchaseToken, nowMs);
  // Tokens can be long and contain arbitrary characters, so the purchases doc id is the token's SHA-256.
  const tokenHash = createHash("sha256").update(purchaseToken).digest("hex");
  const purchaseRef = db.collection("purchases").doc(tokenHash);
  const userRef = db.collection("users").doc(caller.uid);
  await db.runTransaction(async (tx) => {
    const [purchase, user] = await Promise.all([tx.get(purchaseRef), tx.get(userRef)]);
    if (!user.exists) fail("failed-precondition", "Create your profile first.", { reason: "no-profile" });
    if (purchase.exists && purchase.get("uid") !== caller.uid) {
      fail("permission-denied", "This purchase belongs to another account.", { reason: "token-reused" });
    }
    const expiresAt = Timestamp.fromMillis(expiresAtMs);
    tx.set(purchaseRef, {
      uid: caller.uid,
      productId,
      expiresAt,
      source,
      verifiedAt: FieldValue.serverTimestamp(),
      ...(purchase.exists ? {} : { createdAt: FieldValue.serverTimestamp() }),
    }, { merge: true });
    tx.update(userRef, { plan: "premium", planExpiresAt: expiresAt });
  });
  return { plan: "premium", planExpiresAt: expiresAtMs };
});
