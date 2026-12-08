export type Plan = "free" | "premium";

export interface PlanLimits {
  maxActiveQuizzes: number; // Infinity = unlimited
  minQuestions: number;
  maxQuestions: number;
}

export const PLAN_LIMITS: Readonly<Record<Plan, PlanLimits>> = {
  free: { maxActiveQuizzes: 3, minQuestions: 5, maxQuestions: 20 },
  premium: { maxActiveQuizzes: Number.POSITIVE_INFINITY, minQuestions: 5, maxQuestions: 50 },
};

/** Premium counts only while not expired. A missing expiry on a premium plan is treated as active. */
export function effectivePlan(plan: unknown, planExpiresAtMs: number | null | undefined, nowMs: number): Plan {
  if (plan !== "premium") return "free";
  if (planExpiresAtMs == null) return "premium";
  return planExpiresAtMs > nowMs ? "premium" : "free";
}

export function canActivateAnotherQuiz(plan: Plan, activeQuizzes: number): boolean {
  return activeQuizzes < PLAN_LIMITS[plan].maxActiveQuizzes;
}

export const PREMIUM_PRODUCTS = {
  friendtrap_premium_monthly: { periodDays: 30 },
  friendtrap_premium_yearly: { periodDays: 365 },
} as const;
export type PremiumProductId = keyof typeof PREMIUM_PRODUCTS;

export function isPremiumProduct(id: unknown): id is PremiumProductId {
  return typeof id === "string" && Object.prototype.hasOwnProperty.call(PREMIUM_PRODUCTS, id);
}

/** Play subscription states that grant access (canceled subscriptions remain valid until expiry). */
const ENTITLED_STATES = new Set([
  "SUBSCRIPTION_STATE_ACTIVE",
  "SUBSCRIPTION_STATE_IN_GRACE_PERIOD",
  "SUBSCRIPTION_STATE_CANCELED",
]);

export interface PlaySubscriptionLike {
  subscriptionState?: string | null;
  lineItems?: Array<{ productId?: string | null; expiryTime?: string | null }> | null;
}

/** Returns the entitlement expiry (ms) for `productId`, or null if the subscription doesn't grant premium now. */
export function entitlementFromPlay(sub: PlaySubscriptionLike, productId: string, nowMs: number): number | null {
  if (!sub.subscriptionState || !ENTITLED_STATES.has(sub.subscriptionState)) return null;
  const item = (sub.lineItems ?? []).find((li) => li.productId === productId);
  if (!item?.expiryTime) return null;
  const exp = Date.parse(item.expiryTime);
  if (Number.isNaN(exp) || exp <= nowMs) return null;
  return exp;
}
