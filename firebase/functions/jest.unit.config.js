/** Unit tests for pure domain modules (no emulators). */
module.exports = {
  testEnvironment: "node",
  roots: ["<rootDir>/test/unit"],
  transform: { "^.+\\.ts$": ["ts-jest", { tsconfig: "tsconfig.test.json" }] },
  moduleFileExtensions: ["ts", "js", "json"],
};
