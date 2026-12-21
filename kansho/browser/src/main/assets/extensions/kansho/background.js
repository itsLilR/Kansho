// Kanshō built-in extension. It only OBSERVES: it reports media requests and Cloudflare challenge pages to the app and
// forwards cookies the user earned by completing a check themselves. It never solves or alters a challenge.
const APP = "kansho";
const MEDIA_RE = /\.(m3u8|mpd|mp4)(\?|#|$)/i;
// url -> when it was last reported. Re-reported after a while so clearing the list and replaying still captures it.
const sent = new Map();
const RESEND_MS = 30000;

function post(msg) {
  try { browser.runtime.sendNativeMessage(APP, msg); } catch (e) { /* app not listening */ }
}

// Media requests (HLS / DASH / MP4) with the headers a player needs to fetch them.
browser.webRequest.onSendHeaders.addListener(
  (d) => {
    if (!MEDIA_RE.test(d.url)) return;
    const now = Date.now();
    if (now - (sent.get(d.url) || 0) < RESEND_MS) return;
    sent.set(d.url, now);
    if (sent.size > 500) sent.clear();
    const h = {};
    for (const x of d.requestHeaders || []) {
      const n = x.name.toLowerCase();
      if (n === "referer" || n === "user-agent" || n === "origin" || n === "cookie") h[x.name] = x.value;
    }
    post({ type: "media", url: d.url, page: d.documentUrl || d.originUrl || "", headers: h });
  },
  { urls: ["<all_urls>"], types: ["media", "xmlhttprequest", "other"] },
  ["requestHeaders"],
);

// Cloudflare challenge detection (official signal: cf-mitigated: challenge).
browser.webRequest.onHeadersReceived.addListener(
  (d) => {
    const h = (d.responseHeaders || []).find((x) => x.name.toLowerCase() === "cf-mitigated");
    if (h && String(h.value).toLowerCase() === "challenge") {
      post({ type: "cloudflare", url: d.url });
    }
  },
  { urls: ["<all_urls>"], types: ["main_frame", "sub_frame"] },
  ["responseHeaders"],
);

// Once the user has passed a check, hand the clearance cookie to the app so extensions' requests can reuse it.
browser.cookies.onChanged.addListener((c) => {
  if (c.removed || c.cookie.name !== "cf_clearance") return;
  // Never carry anything out of a private tab into the app's shared cookie jar.
  if (String(c.cookie.storeId || "").includes("private")) return;
  const k = c.cookie;
  post({
    type: "cookie",
    name: k.name, value: k.value, domain: k.domain, path: k.path, secure: k.secure,
    expires: k.expirationDate || 0,
    ua: navigator.userAgent,
  });
});

// Teach mode: the page script asks the app which step is active and reports what the user tapped. It only reads the
// page structure the user points at; it never touches challenges, captchas or DRM.
browser.runtime.onMessage.addListener((msg) => {
  if (msg && (msg.type === "teach-state" || msg.type === "teach-pick" || msg.type === "learn-state" || msg.type === "learn-click" || msg.type === "learn-page")) {
    return browser.runtime.sendNativeMessage(APP, msg);
  }
  return undefined;
});
