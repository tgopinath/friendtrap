#!/usr/bin/env node
// Sets the `admin: true` custom claim on a user (by email or uid). Use --revoke to remove it.
// Emulator:  FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099 node scripts/grant-admin.mjs someone@example.com
// Real project (needs Application Default Credentials): GCLOUD_PROJECT=<id> node scripts/grant-admin.mjs <email|uid>
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";

const args = process.argv.slice(2);
const revoke = args.includes("--revoke");
const target = args.find((a) => !a.startsWith("--"));
if (!target) {
  console.error("Usage: node scripts/grant-admin.mjs <email|uid> [--revoke]");
  process.exit(1);
}
initializeApp({ projectId: process.env.GCLOUD_PROJECT || process.env.GOOGLE_CLOUD_PROJECT || "demo-friendtrap" });
const auth = getAuth();
const user = target.includes("@") ? await auth.getUserByEmail(target) : await auth.getUser(target);
const claims = { ...(user.customClaims || {}) };
if (revoke) delete claims.admin;
else claims.admin = true;
await auth.setCustomUserClaims(user.uid, claims);
await auth.revokeRefreshTokens(user.uid); // force a fresh ID token carrying the new claim
console.log(`${revoke ? "Revoked" : "Granted"} admin for ${user.email || user.uid} (${user.uid}). The user must sign in again.`);
