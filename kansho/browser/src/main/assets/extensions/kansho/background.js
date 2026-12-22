// Kanshō built-in extension. It only OBSERVES: it reports media requests and Cloudflare challenge pages to the app and
// forwards cookies the user earned by completing a check themselves. It never solves or alters a challenge.
const APP = "kansho";
const MEDIA_RE = /\.(m3u8|mpd|mp4)(\?|#|$)/i;
const SUBTITLE_RE = /\.(vtt|srt|ass|ssa)(\?|#|$)/i;
// url -> when it was last reported. Re-reported after a while so clearing the list and replaying still captures it.
const sent = new Map();
const RESEND_MS = 5000;
// Requests without a telling address, kept until the response says what they are.
const waiting = new Map();

function post(msg) {
  try { browser.runtime.sendNativeMessage(APP, msg); } catch (e) { /* app not listening */ }
}

// The page in the address bar, also when the request comes from a player embedded from another site.
function topPage(d) {
  const a = d.frameAncestors;
  if (a && a.length) return a[a.length - 1].url;
  return d.documentUrl || d.originUrl || "";
}

function playHeaders(d) {
  const h = {};
  for (const x of d.requestHeaders || []) {
    const n = x.name.toLowerCase();
    if (n === "referer" || n === "user-agent" || n === "origin" || n === "cookie") h[x.name] = x.value;
  }
  return h;
}

function report(type, kind, url, page, headers) {
  const now = Date.now();
  if (now - (sent.get(url) || 0) < RESEND_MS) return;
  if (sent.size > 500) sent.clear();
  sent.set(url, now);
  post({ type, kind, url, page, headers });
}

// Media (HLS / DASH / MP4) and subtitle requests with the headers a player needs to fetch them.
const MEDIA_FILTER = { urls: ["<all_urls>"], types: ["media", "xmlhttprequest", "other"] };
browser.webRequest.onSendHeaders.addListener(
  (d) => {
    const m = MEDIA_RE.exec(d.url);
    if (m) {
      report("media", { m3u8: "hls", mpd: "dash", mp4: "file" }[m[1].toLowerCase()], d.url, topPage(d), playHeaders(d));
    } else if (SUBTITLE_RE.test(d.url)) {
      report("subtitle", "", d.url, topPage(d), playHeaders(d));
    } else {
      if (waiting.size > 200) waiting.clear();
      waiting.set(d.requestId, { page: topPage(d), headers: playHeaders(d) });
    }
  },
  MEDIA_FILTER,
  ["requestHeaders"],
);

// Streams whose address doesn't end in .m3u8 and the like: the content type gives them away.
browser.webRequest.onHeadersReceived.addListener(
  (d) => {
    const w = waiting.get(d.requestId);
    if (!w || (d.statusCode >= 300 && d.statusCode < 400)) return;
    waiting.delete(d.requestId);
    const ct = (d.responseHeaders || []).find((x) => x.name.toLowerCase() === "content-type");
    const type = String((ct && ct.value) || "").toLowerCase();
    let kind = "";
    if (type.includes("mpegurl")) kind = "hls";
    else if (type.includes("dash+xml")) kind = "dash";
    else if (d.type === "media" && /^video\/(mp4|webm|x-matroska)/.test(type)) kind = "file";
    if (kind) report("media", kind, d.url, w.page, w.headers);
    else if (/^(text\/vtt|application\/x-subrip|text\/srt|text\/x-ssa)/.test(type)) report("subtitle", "", d.url, w.page, w.headers);
  },
  MEDIA_FILTER,
  ["responseHeaders"],
);
browser.webRequest.onErrorOccurred.addListener((d) => { waiting.delete(d.requestId); }, MEDIA_FILTER);

// A new page: report its streams even if the previous one just used the same address.
browser.webRequest.onBeforeRequest.addListener((d) => { sent.clear(); heldTabs.delete(d.tabId); }, { urls: ["<all_urls>"], types: ["main_frame"] });

// Kanshō started playing: pause every page until the user touches it again.
const heldTabs = new Set();
function hold(tabId, on) {
  if (on) heldTabs.add(tabId); else heldTabs.delete(tabId);
  browser.tabs.sendMessage(tabId, { type: "kansho-hold", on }).catch(() => {});
}
function connect() {
  let port;
  try { port = browser.runtime.connectNative(APP); } catch (e) { setTimeout(connect, 2000); return; }
  port.onMessage.addListener(async (msg) => {
    if (!msg || msg.type !== "pause") return;
    for (const t of await browser.tabs.query({})) hold(t.id, true);
  });
  port.onDisconnect.addListener(() => { setTimeout(connect, 2000); });
}
connect();

browser.runtime.onMessage.addListener((msg, sender) => {
  if (!msg || !sender.tab) return undefined;
  if (msg.type === "media-release") {
    hold(sender.tab.id, false);
  } else if (msg.type === "media-play" || msg.type === "media-tracks") {
    for (const t of msg.tracks || []) {
      post({
        type: "subtitle", kind: "", url: t.url, label: t.label, page: sender.tab.url || msg.from,
        headers: { Referer: msg.from, "User-Agent": navigator.userAgent },
      });
    }
    if (msg.type === "media-play") return Promise.resolve({ held: heldTabs.has(sender.tab.id) });
  }
  return undefined;
});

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
