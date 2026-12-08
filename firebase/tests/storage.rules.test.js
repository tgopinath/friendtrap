const fs = require("node:fs");
const path = require("node:path");
const { initializeTestEnvironment, assertFails, assertSucceeds } = require("@firebase/rules-unit-testing");
const { ref, uploadBytes, getBytes, deleteObject } = require("firebase/storage");

let env;
beforeAll(async () => {
  const [host, port] = (process.env.FIREBASE_STORAGE_EMULATOR_HOST || "127.0.0.1:9199").split(":");
  env = await initializeTestEnvironment({
    projectId: "demo-friendtrap-rules",
    storage: { host, port: Number(port), rules: fs.readFileSync(path.join(__dirname, "..", "storage.rules"), "utf8") },
  });
});
afterAll(async () => env && env.cleanup());
beforeEach(async () => env.clearStorage());

const img = new Uint8Array([0x89, 0x50, 0x4e, 0x47]);
const st = (uid) => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).storage();

describe("storage", () => {
  test.each(["avatars", "covers", "questions", "users", "quizzes"])("%s/{uid}: owner writes images, anyone reads", async (folder) => {
    await assertSucceeds(uploadBytes(ref(st("alice"), `${folder}/alice/a.jpg`), img, { contentType: "image/jpeg" }));
    await assertSucceeds(getBytes(ref(st(null), `${folder}/alice/a.jpg`)));
    await assertFails(uploadBytes(ref(st("bob"), `${folder}/alice/b.jpg`), img, { contentType: "image/jpeg" }));
    await assertFails(deleteObject(ref(st("bob"), `${folder}/alice/a.jpg`)));
    await assertSucceeds(deleteObject(ref(st("alice"), `${folder}/alice/a.jpg`)));
  });
  test("rejects non-images and files over 5 MB", async () => {
    await assertFails(uploadBytes(ref(st("alice"), "avatars/alice/x.txt"), img, { contentType: "text/plain" }));
    const big = new Uint8Array(5 * 1024 * 1024 + 1);
    await assertFails(uploadBytes(ref(st("alice"), "covers/alice/big.jpg"), big, { contentType: "image/jpeg" }));
  });
  test("other paths are denied", async () => {
    await assertFails(uploadBytes(ref(st("alice"), "misc/alice/a.jpg"), img, { contentType: "image/jpeg" }));
    await assertFails(uploadBytes(ref(st("alice"), "alice.jpg"), img, { contentType: "image/jpeg" }));
  });
});
