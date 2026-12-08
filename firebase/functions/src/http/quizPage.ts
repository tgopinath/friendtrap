import { onRequest } from "firebase-functions/v2/https";
import { logger } from "firebase-functions";
import { REGION } from "../lib/config";
import { db, FieldValue } from "../lib/firebase";
import { millis } from "../lib/serialize";
import { isValidSlug } from "../domain/slug";
import { DEFAULT_DESCRIPTION, renderShell, slugFromPath } from "./html";

const PUBLIC_CACHE = "public, max-age=60, s-maxage=60";
const NO_CACHE = "private, no-store";

/** GET /q/:slug (Hosting rewrite): Open Graph preview + web play shell; counts link clicks. */
export const quizPage = onRequest({ region: REGION, memory: "256MiB" }, async (req, res) => {
  if (req.method !== "GET" && req.method !== "HEAD") {
    res.set("Allow", "GET, HEAD").status(405).send("Method Not Allowed");
    return;
  }
  const host = (req.get("x-forwarded-host") || req.get("host") || "").split(",")[0].trim();
  const origin = `https://${host}`;
  const slug = slugFromPath(req.path);
  const defaultImage = `${origin}/img/og-default.png`;

  const notFound = () => {
    res.set("Cache-Control", NO_CACHE).set("Content-Type", "text/html; charset=utf-8").status(404).send(
      renderShell({
        title: "Quiz not found · FriendTrap",
        description: "This FriendTrap quiz doesn't exist or is no longer available. Create your own!",
        imageUrl: defaultImage,
        pageUrl: `${origin}${req.path}`,
        slug: slug && isValidSlug(slug) ? slug : undefined,
        error: "not-found",
      }),
    );
  };

  if (!slug || !isValidSlug(slug)) return notFound();
  try {
    const snap = await db.collection("quizzes").where("slug", "==", slug).limit(1).get();
    if (snap.empty) return notFound();
    const quiz = snap.docs[0];
    const status = quiz.get("status");
    const expiresAt = millis(quiz.get("expiresAt"));
    if (status !== "published" || (expiresAt !== null && expiresAt <= Date.now())) return notFound();

    await quiz.ref.update({ "stats.linkClicks": FieldValue.increment(1) }).catch((err) => {
      logger.warn("linkClicks increment failed", { slug, err: String(err) });
    });

    const visibility = quiz.get("visibility") as string;
    const pageUrl = `${origin}/q/${slug}`;
    if (visibility === "private") {
      const key = typeof req.query.k === "string" ? req.query.k : "";
      const secret = await quiz.ref.collection("secret").doc("answerKey").get();
      const accessKey = secret.get("accessKey") as string | undefined;
      if (!key || !accessKey || key !== accessKey) {
        res.set("Cache-Control", NO_CACHE).set("Content-Type", "text/html; charset=utf-8").status(200).send(
          renderShell({
            title: "A private FriendTrap quiz",
            description: "This quiz is private. Open the full link your friend shared to play.",
            imageUrl: defaultImage,
            pageUrl,
            quizId: quiz.id,
            slug,
            isPrivate: true,
          }),
        );
        return;
      }
    }
    const ownerName = (quiz.get("owner.displayName") as string) || "your friend";
    const html = renderShell({
      title: `Take ${ownerName}'s FriendTrap!`,
      description: (quiz.get("description") as string) || DEFAULT_DESCRIPTION,
      imageUrl: (quiz.get("coverImage") as string) || defaultImage,
      pageUrl,
      quizId: quiz.id,
      slug,
      isPrivate: visibility === "private",
      robots: visibility === "public" ? "index, follow" : "noindex",
    });
    res
      .set("Cache-Control", visibility === "public" ? PUBLIC_CACHE : NO_CACHE)
      .set("Content-Type", "text/html; charset=utf-8")
      .status(200)
      .send(html);
  } catch (err) {
    logger.error("quizPage failed", { slug, err: String(err) });
    res.set("Cache-Control", NO_CACHE).status(500).send("Something went wrong.");
  }
});
