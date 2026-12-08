import { escapeHtml, renderShell, slugFromPath } from "../../src/http/html";

describe("quiz page HTML", () => {
  it("escapes", () => expect(escapeHtml(`<a href="x">'&'</a>`)).toBe("&lt;a href=&quot;x&quot;&gt;&#39;&amp;&#39;&lt;/a&gt;"));
  it("renders the shell contract", () => {
    const html = renderShell({
      title: `Take <script>'s FriendTrap!`,
      description: "d",
      imageUrl: "https://h/img/og-default.png",
      pageUrl: "https://h/q/abcd2345",
      quizId: "Q1",
      slug: "abcd2345",
    });
    expect(html).toContain('<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">');
    expect(html).toContain('<link rel="manifest" href="/manifest.webmanifest">');
    expect(html).toContain('<link rel="stylesheet" href="/play/app.css">');
    expect(html).toContain('<div id="app" data-quiz-id="Q1" data-slug="abcd2345"></div>');
    expect(html).toContain('<script type="module" src="/play/app.js"></script>');
    expect(html).toContain('<meta property="og:title" content="Take &lt;script&gt;&#39;s FriendTrap!">');
    expect(html).not.toContain("<script>'");
  });
  it("renders not-found", () => {
    expect(renderShell({ title: "t", description: "d", imageUrl: "i", pageUrl: "u", error: "not-found" })).toContain('data-error="not-found"');
  });
  it("parses slugs from paths", () => {
    expect(slugFromPath("/q/abcd2345")).toBe("abcd2345");
    expect(slugFromPath("/q/abcd2345/")).toBe("abcd2345");
    expect(slugFromPath("/q/")).toBeNull();
    expect(slugFromPath("/x/abcd2345")).toBeNull();
  });
});
