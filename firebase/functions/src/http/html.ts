/** HTML rendering for quiz links (pure; no Firebase imports so it can be unit-tested). */

export function escapeHtml(s: unknown): string {
  return String(s ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

export interface ShellInput {
  title: string;
  description: string;
  imageUrl: string; // absolute
  pageUrl: string; // absolute canonical URL (without secrets)
  quizId?: string;
  slug?: string;
  error?: "not-found";
  isPrivate?: boolean;
  robots?: string;
}

export const DEFAULT_DESCRIPTION = "Think you know me? 😏 Take my FriendTrap quiz and find out how well you really know me!";

/** The web play shell: OG/Twitter meta + mount point for /play/app.js. */
export function renderShell(i: ShellInput): string {
  const t = escapeHtml(i.title);
  const d = escapeHtml(i.description);
  const img = escapeHtml(i.imageUrl);
  const url = escapeHtml(i.pageUrl);
  const attrs = [
    'id="app"',
    i.quizId ? `data-quiz-id="${escapeHtml(i.quizId)}"` : "",
    i.slug ? `data-slug="${escapeHtml(i.slug)}"` : "",
    i.error ? `data-error="${escapeHtml(i.error)}"` : "",
    i.isPrivate ? 'data-private="true"' : "",
  ]
    .filter(Boolean)
    .join(" ");
  return `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>${t}</title>
<meta name="description" content="${d}">
<meta name="robots" content="${escapeHtml(i.robots ?? "noindex")}">
<meta name="theme-color" content="#7657F6">
<link rel="canonical" href="${url}">
<meta property="og:type" content="website">
<meta property="og:site_name" content="FriendTrap">
<meta property="og:title" content="${t}">
<meta property="og:description" content="${d}">
<meta property="og:image" content="${img}">
<meta property="og:image:width" content="1200">
<meta property="og:image:height" content="630">
<meta property="og:url" content="${url}">
<meta name="twitter:card" content="summary_large_image">
<meta name="twitter:title" content="${t}">
<meta name="twitter:description" content="${d}">
<meta name="twitter:image" content="${img}">
<link rel="manifest" href="/manifest.webmanifest">
<link rel="icon" href="/favicon.ico">
<link rel="stylesheet" href="/play/app.css">
</head>
<body>
<div ${attrs}></div>
<noscript>FriendTrap needs JavaScript to play. Please enable it and reload.</noscript>
<script type="module" src="/play/app.js"></script>
</body>
</html>
`;
}

/** Extracts the slug from a /q/<slug> path (trailing slash tolerated). */
export function slugFromPath(path: string): string | null {
  const m = /^\/q\/([^/?#]+)\/?$/.exec(path);
  return m ? decodeURIComponent(m[1]) : null;
}
