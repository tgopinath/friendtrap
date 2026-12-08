import { logger } from "firebase-functions";
import { callable, requireAuth } from "../lib/callable";
import { auth } from "../lib/firebase";
import { purgeUserData } from "../lib/quizOps";
import { parseEmpty } from "../domain/requests";

export const deleteAccount = callable("deleteAccount", async (req) => {
  const caller = requireAuth(req);
  parseEmpty(req.data);
  await purgeUserData(caller.uid);
  try {
    await auth.deleteUser(caller.uid);
  } catch (err) {
    if ((err as { code?: string }).code !== "auth/user-not-found") throw err;
    logger.info("auth user already gone", { uid: caller.uid });
  }
  return { ok: true };
});
