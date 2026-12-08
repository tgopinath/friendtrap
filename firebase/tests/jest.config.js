/** Security-rules tests; run inside `firebase emulators:exec --only firestore,storage`. */
module.exports = { rootDir: __dirname, testEnvironment: "node", testMatch: ["**/*.test.js"], testTimeout: 30000 };
