import * as functionsV1 from "firebase-functions/v1";
import { REGION } from "../lib/config";
import { purgeUserData } from "../lib/quizOps";

/** Safety net: if an Auth user is deleted outside deleteAccount (console, admin SDK), remove their data too. */
export const onUserDeleted = functionsV1
  .region(REGION)
  .auth.user()
  .onDelete(async (user) => {
    await purgeUserData(user.uid);
  });
