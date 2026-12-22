// Pauses the page's own players while Kanshō plays the video, and reports the subtitle tracks a player lists.
(() => {
  let held = false;
  const known = new Set();

  // Players inside open or closed shadow roots count too.
  function players(root, out) {
    for (const e of root.querySelectorAll("*")) {
      if (e instanceof HTMLMediaElement) out.push(e);
      const inner = e.openOrClosedShadowRoot || e.shadowRoot;
      if (inner) players(inner, out);
    }
    return out;
  }

  function pauseAll() {
    for (const m of players(document, [])) { try { m.pause(); } catch (e) { /* gone */ } }
  }

  function tracks(media) {
    const list = [];
    for (const t of media.querySelectorAll("track[src]")) {
      if (!/^(subtitles|captions)$/.test(t.kind) || !/^https?:/.test(t.src) || known.has(t.src)) continue;
      known.add(t.src);
      list.push({ url: t.src, label: t.label || t.srclang || "" });
    }
    return list;
  }

  browser.runtime.onMessage.addListener((msg) => {
    if (!msg || msg.type !== "kansho-hold") return undefined;
    held = !!msg.on;
    if (held) {
      pauseAll();
      setTimeout(() => { if (held) pauseAll(); }, 700); // a player that restarts itself
    }
    return undefined;
  });

  // Capturing, because media events don't bubble.
  document.addEventListener("play", (e) => {
    const media = e.target;
    if (!(media instanceof HTMLMediaElement)) return;
    if (held) { media.pause(); return; }
    browser.runtime.sendMessage({ type: "media-play", tracks: tracks(media), from: location.href })
      .then((r) => { if (r && r.held) { held = true; media.pause(); } })
      .catch(() => {});
  }, true);
  document.addEventListener("loadedmetadata", (e) => {
    if (!(e.target instanceof HTMLMediaElement)) return;
    const list = tracks(e.target);
    if (list.length) browser.runtime.sendMessage({ type: "media-tracks", tracks: list, from: location.href }).catch(() => {});
  }, true);

  // Back on the page and touching it: the page may play again.
  for (const type of ["pointerdown", "touchstart", "keydown"]) {
    window.addEventListener(type, (e) => {
      if (!held || !e.isTrusted) return;
      held = false;
      browser.runtime.sendMessage({ type: "media-release" }).catch(() => {});
    }, true);
  }
})();
