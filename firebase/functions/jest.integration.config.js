/** Integration tests: run inside `firebase emulators:exec` (auth, functions, firestore, storage). */
module.exports = {
  testEnvironment: "node",
  roots: ["<rootDir>/test/integration"],
  transform: {
    "^.+\\.ts$": ["ts-jest", { tsconfig: "tsconfig.test.json" }],
    // firebase-admin's auth module pulls in jose (ESM-only); compile it to CommonJS for Jest.
    "^.+/node_modules/jose/.+\\.js$": ["ts-jest", { tsconfig: { allowJs: true, module: "commonjs", target: "es2022", isolatedModules: true } }],
  },
  transformIgnorePatterns: ["/node_modules/(?!jose/)"],
  moduleFileExtensions: ["ts", "js", "json"],
  testTimeout: 90000,
};
