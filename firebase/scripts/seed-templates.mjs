#!/usr/bin/env node
// Writes shared/templates.json into the `templates/` collection.
// Emulator:  FIRESTORE_EMULATOR_HOST=127.0.0.1:8080 node scripts/seed-templates.mjs
// Real project (needs Application Default Credentials): GCLOUD_PROJECT=<id> node scripts/seed-templates.mjs
import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";
import { initializeApp } from "firebase-admin/app";
import { getFirestore, FieldValue } from "firebase-admin/firestore";

const here = dirname(fileURLToPath(import.meta.url));
const projectId = process.env.GCLOUD_PROJECT || process.env.GOOGLE_CLOUD_PROJECT || "demo-friendtrap";
const file = process.argv[2] || join(here, "..", "..", "shared", "templates.json");

const templates = JSON.parse(await readFile(file, "utf8"));
if (!Array.isArray(templates)) throw new Error(`${file} must contain an array`);

initializeApp({ projectId });
const db = getFirestore();
const batch = db.batch();
templates.forEach((t, order) => {
  if (!t.id || !/^[A-Za-z0-9_-]{1,64}$/.test(t.id)) throw new Error(`template at index ${order} has an invalid id`);
  batch.set(db.collection("templates").doc(t.id), { ...t, order, updatedAt: FieldValue.serverTimestamp() });
});
await batch.commit();
const target = process.env.FIRESTORE_EMULATOR_HOST ? `emulator ${process.env.FIRESTORE_EMULATOR_HOST}` : `project ${projectId}`;
console.log(`Seeded ${templates.length} templates into ${target}.`);
