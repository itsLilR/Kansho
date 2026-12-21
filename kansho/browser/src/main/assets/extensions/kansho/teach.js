// Kanshō teach mode. Idle unless the app says a step is active. While active, the user's tap picks an element and we
// report a CSS selector for it (generalised to the repeated list item for "show" and "episode").
(() => {
  if (window !== window.top) return;
  let step = null;
  let overlays = [];

  const esc = (s) => (window.CSS && CSS.escape ? CSS.escape(s) : s.replace(/[^a-zA-Z0-9_-]/g, "\\$&"));
  const key = (e) => e.tagName.toLowerCase() + Array.from(e.classList).filter((c) => !/\d/.test(c)).sort().map((c) => "." + esc(c)).join("");

  function path(e, depth) {
    const parts = [];
    let cur = e;
    let n = 0;
    while (cur && cur !== document.body && cur !== document.documentElement && n < depth) {
      if (cur.id && !/\d{3,}|\s/.test(cur.id)) {
        parts.unshift(cur.tagName.toLowerCase() + "#" + esc(cur.id));
        break;
      }
      parts.unshift(key(cur));
      cur = cur.parentElement;
      n++;
    }
    return parts.join(" > ");
  }

  function count(sel) {
    try { return document.querySelectorAll(sel).length; } catch (e) { return 0; }
  }

  // Climb from the tapped element to the item that repeats (>= 3 same-shaped siblings).
  function repeated(e) {
    let cur = e.closest("a") || e;
    for (let i = 0; i < 10 && cur && cur !== document.body; i++) {
      const p = cur.parentElement;
      if (!p) break;
      const k = key(cur);
      const same = Array.from(p.children).filter((c) => key(c) === k);
      if (same.length >= 3) return { parent: p, k, n: same.length };
      cur = cur.parentElement;
    }
    return null;
  }

  function listSelector(e) {
    // A link whose own shape repeats across the page (poster cards) is the most reliable pick.
    const a = e.closest("a[href]");
    if (a && a.classList.length) {
      const k = key(a);
      const n = count(k);
      if (n >= 3) return { selector: k, n };
    }
    const r = repeated(e);
    if (!r) return { selector: path(e.closest("a") || e, 4), n: 1 };
    const candidates = [path(r.parent, 4) + " > " + r.k, path(r.parent, 7) + " > " + r.k, r.k];
    const sel = candidates.find((c) => { const n = count(c); return n >= r.n && n <= r.n * 2; }) || candidates[0];
    return { selector: sel, n: count(sel) };
  }

  function playerOf(e) {
    let cur = e;
    for (let i = 0; i < 6 && cur && cur !== document.body; i++) {
      if (cur.matches("video, iframe")) return cur;
      if (cur.querySelector("video, iframe")) return cur;
      cur = cur.parentElement;
    }
    return null;
  }

  function pick(target) {
    let selector, n;
    if (step === "video") {
      const p = playerOf(target);
      if (!p) return false;
      selector = path(p, 3);
      n = count(selector);
    } else {
      const r = listSelector(target);
      selector = r.selector;
      n = r.n;
    }
    if (!selector) return false;
    const sent = step;
    flash(target);
    // Stop capturing until the app has said what comes next, so one tap can't pick twice.
    step = null;
    clearOverlays();
    note("\u2713 Picked. Follow the steps in Kansh\u014d.");
    browser.runtime.sendMessage({
      type: "teach-pick", step: sent, selector, count: n,
      sample: (target.innerText || target.alt || "").trim().slice(0, 60), url: location.href,
    }).catch(() => {});
    return true;
  }

  function flash(el) {
    const old = el.style.outline;
    el.style.outline = "4px solid #ffb300";
    setTimeout(() => { el.style.outline = old; }, 1500);
  }

  // A small label on the page while picking, so it is obvious taps are being captured (and when they are not).
  let label = null;
  function note(text) {
    if (!text) { if (label) { label.remove(); label = null; } return; }
    if (!label) {
      label = document.createElement("div");
      label.style.cssText = "position:fixed;left:8px;right:8px;bottom:8px;z-index:2147483647;background:#ffb300;color:#000;font:600 14px sans-serif;padding:8px 12px;border-radius:8px;text-align:center;pointer-events:none;";
    }
    label.textContent = text;
    (document.body || document.documentElement).appendChild(label);
  }
  const WHAT = { show: "Tap one show in the list", episode: "Tap one episode in the list", video: "Tap the video player" };

  // Players (video / cross-origin iframes) swallow taps, so cover each with a tappable overlay while picking one.
  function clearOverlays() { overlays.forEach((o) => o.remove()); overlays = []; }
  function addOverlays() {
    clearOverlays();
    document.querySelectorAll("video, iframe").forEach((el) => {
      const r = el.getBoundingClientRect();
      if (r.width < 120 || r.height < 80) return;
      const o = document.createElement("div");
      o.style.cssText = `position:absolute;z-index:2147483646;background:rgba(255,179,0,.25);border:3px solid #ffb300;left:${r.left + scrollX}px;top:${r.top + scrollY}px;width:${r.width}px;height:${r.height}px;`;
      o.addEventListener("click", (ev) => { ev.preventDefault(); ev.stopPropagation(); pick(el); }, true);
      document.documentElement.appendChild(o);
      overlays.push(o);
    });
  }

  // While a step is active, a tap picks and never reaches the page. The listeners sit on window in the capture phase,
  // ahead of the site's own handlers, and cover pointer and mouse events too (some sites navigate on pointerup).
  // After a pick, keep eating the rest of that tap (the click after pointerup) so the site doesn't navigate away.
  let lastPickAt = 0;
  const justPicked = () => Date.now() - lastPickAt < 800;
  function onPick(ev) {
    if (!step && justPicked() && !overlays.includes(ev.target)) { ev.preventDefault(); ev.stopImmediatePropagation(); return; }
    if (!step || overlays.includes(ev.target) || ev.target === label) return;
    ev.preventDefault();
    ev.stopImmediatePropagation();
    const now = Date.now();
    if (now - lastPickAt < 600) return;
    lastPickAt = now;
    pick(ev.target);
  }
  function swallow(ev) {
    if (justPicked() && !step) { ev.stopImmediatePropagation(); return; }
    if (!step || overlays.includes(ev.target)) return;
    ev.stopImmediatePropagation();
  }
  window.addEventListener("click", onPick, true);
  window.addEventListener("pointerup", onPick, true);
  ["pointerdown", "mousedown", "mouseup", "touchstart", "touchend", "auxclick"].forEach((t) => window.addEventListener(t, swallow, true));

  async function poll() {
    let next = null;
    try {
      const r = await browser.runtime.sendMessage({ type: "teach-state" });
      const v = typeof r === "string" ? r : r && r.step;
      next = v || null;
    } catch (e) { next = null; }
    if (next !== step) {
      step = next;
      if (step === "video") addOverlays(); else clearOverlays();
      note(step ? WHAT[step] : "");
    } else if (step === "video") {
      addOverlays();
    }
  }
  poll();
  setInterval(poll, 500);
  window.addEventListener("pageshow", poll);
  document.addEventListener("visibilitychange", poll);

  // ---- Learn while browsing: passive. Nothing here captures, swallows or cancels a tap. ----
  // The app decides whether learning is on (never in private tabs, switchable in the browser settings).
  let learnOn = false;
  const incognito = !!(browser.extension && browser.extension.inIncognitoContext);
  async function learnState() {
    try { learnOn = !incognito && (await browser.runtime.sendMessage({ type: "learn-state" })) === "1"; } catch (e) { learnOn = false; }
  }
  learnState();
  setInterval(learnState, 5000);

  // A click on a link: remember which repeated card it was and where it leads. The next page reports what it is.
  window.addEventListener("click", (ev) => {
    if (!learnOn || step || !ev.target || !ev.target.closest) return;
    const a = ev.target.closest("a[href]");
    if (!a || !/^https?:/i.test(a.href)) return;
    const r = listSelector(ev.target);
    if (!r.selector) return;
    browser.runtime.sendMessage({ type: "learn-click", selector: r.selector, count: r.n, href: a.href, from: location.href }).catch(() => {});
  }, true);

  const EP_RE = /(\bep(isode)?\.?\s*-?\d+|\bs\d{1,2}\s*e\d{1,3}|\b\d{1,2}x\d{1,3}\b|episode-\d+|\/ep-?\d+)/i;
  function pageSignals() {
    const eps = Array.from(document.querySelectorAll("a[href]")).filter((a) => /^https?:/i.test(a.href) && (EP_RE.test(a.textContent || "") || EP_RE.test(a.getAttribute("href") || "")));
    let episodeSelector = null, episodeSelectorCount = 0;
    if (eps.length >= 3) { const r = listSelector(eps[0]); if (r.n >= 3) { episodeSelector = r.selector; episodeSelectorCount = r.n; } }
    let player = null;
    for (const el of document.querySelectorAll("video, iframe")) {
      const b = el.getBoundingClientRect();
      if (b.width >= 200 && b.height >= 110) { player = el; break; }
    }
    return {
      type: "learn-page", url: location.href, episodeLinks: eps.length, episodeSelector, episodeSelectorCount,
      hasPlayer: !!player, videoSelector: player ? path(player, 3) : null,
    };
  }
  let lastSig = "";
  function report() {
    if (!learnOn || step) return;
    const sig = pageSignals();
    const key = location.href + "|" + sig.episodeLinks + "|" + sig.hasPlayer;
    if (key === lastSig) return;
    lastSig = key;
    browser.runtime.sendMessage(sig).catch(() => {});
  }
  // After load, and again a bit later for pages that build their lists with script.
  let lastUrl = "";
  function schedule() { setTimeout(report, 1500); setTimeout(report, 4500); }
  window.addEventListener("load", schedule);
  setInterval(() => { if (location.href !== lastUrl) { lastUrl = location.href; lastSig = ""; if (document.readyState === "complete") schedule(); } }, 1000);
})();
