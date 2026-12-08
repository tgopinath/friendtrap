import { canActivateAnotherQuiz, effectivePlan, entitlementFromPlay, isPremiumProduct, PLAN_LIMITS } from "../../src/domain/plan";

describe("plan", () => {
  it("limits", () => {
    expect(PLAN_LIMITS.free).toMatchObject({ maxActiveQuizzes: 3, minQuestions: 5, maxQuestions: 20 });
    expect(PLAN_LIMITS.premium.maxQuestions).toBe(50);
    expect(canActivateAnotherQuiz("free", 2)).toBe(true);
    expect(canActivateAnotherQuiz("free", 3)).toBe(false);
    expect(canActivateAnotherQuiz("premium", 1000)).toBe(true);
  });
  it("effective plan respects expiry", () => {
    expect(effectivePlan("premium", 2000, 1000)).toBe("premium");
    expect(effectivePlan("premium", 1000, 1000)).toBe("free");
    expect(effectivePlan("premium", null, 1000)).toBe("premium");
    expect(effectivePlan("free", 9e15, 1000)).toBe("free");
    expect(effectivePlan(undefined, null, 1000)).toBe("free");
  });
  it("products", () => {
    expect(isPremiumProduct("friendtrap_premium_monthly")).toBe(true);
    expect(isPremiumProduct("friendtrap_premium_yearly")).toBe(true);
    expect(isPremiumProduct("toString")).toBe(false);
    expect(isPremiumProduct(1)).toBe(false);
  });
  it("Play entitlement", () => {
    const now = Date.parse("2026-12-08T00:00:00Z");
    const sub = { subscriptionState: "SUBSCRIPTION_STATE_ACTIVE", lineItems: [{ productId: "friendtrap_premium_monthly", expiryTime: "2027-01-08T00:00:00Z" }] };
    expect(entitlementFromPlay(sub, "friendtrap_premium_monthly", now)).toBe(Date.parse("2027-01-08T00:00:00Z"));
    expect(entitlementFromPlay(sub, "friendtrap_premium_yearly", now)).toBeNull();
    expect(entitlementFromPlay({ ...sub, subscriptionState: "SUBSCRIPTION_STATE_EXPIRED" }, "friendtrap_premium_monthly", now)).toBeNull();
    expect(entitlementFromPlay({ ...sub, subscriptionState: "SUBSCRIPTION_STATE_CANCELED" }, "friendtrap_premium_monthly", now)).not.toBeNull();
    expect(entitlementFromPlay(sub, "friendtrap_premium_monthly", Date.parse("2027-02-01T00:00:00Z"))).toBeNull();
    expect(entitlementFromPlay({}, "friendtrap_premium_monthly", now)).toBeNull();
  });
});
