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
    let cur = e;
    for (let i = 0; i < 7 && cur && cur !== document.body; i++) {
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
    flash(target);
    browser.runtime.sendMessage({
      type: "teach-pick", step, selector, count: n,
      sample: (target.innerText || target.alt || "").trim().slice(0, 60), url: location.href,
    }).catch(() => {});
    return true;
  }

  function flash(el) {
    const old = el.style.outline;
    el.style.outline = "3px solid #ffb300";
    setTimeout(() => { el.style.outline = old; }, 900);
  }

  // Players (video / cross-origin iframes) swallow taps, so cover each with a tappable overlay while picking one.
  function clearOverlays() { overlays.forEach((o) => o.remove()); overlays = []; }
  function addOverlays() {
    clearOverlays();
    document.querySelectorAll("video, iframe").forEach((el) => {
      const r = el.getBoundingClientRect();
      if (r.width < 120 || r.height < 80) return;
      const o = document.createElement("div");
      o.style.cssText = `position:absolute;z-index:2147483647;background:rgba(255,179,0,.25);border:3px solid #ffb300;left:${r.left + scrollX}px;top:${r.top + scrollY}px;width:${r.width}px;height:${r.height}px;`;
      o.addEventListener("click", (ev) => { ev.preventDefault(); ev.stopPropagation(); pick(el); }, true);
      document.documentElement.appendChild(o);
      overlays.push(o);
    });
  }

  document.addEventListener("click", (ev) => {
    if (!step || overlays.includes(ev.target)) return;
    ev.preventDefault();
    ev.stopPropagation();
    pick(ev.target);
  }, true);

  async function poll() {
    let next = null;
    try {
      const r = await browser.runtime.sendMessage({ type: "teach-state" });
      next = r && r.step ? r.step : null;
    } catch (e) { next = null; }
    if (next !== step) {
      step = next;
      if (step === "video") addOverlays(); else clearOverlays();
    }
  }
  poll();
  setInterval(poll, 1500);
})();
