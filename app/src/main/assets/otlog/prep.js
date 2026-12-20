"use strict";
/* =====================================================================
   Prepare for OT: Study (Campbell's PDF reader) + Watch video (YouTube)
   Every study / video session is timed automatically and later fills in
   the "Studied?" / "Watched video?" answers of the matching OT case.
   ===================================================================== */

const PKEY = "otlog.prep.v1", AKEY = "otlog.prepActive.v1", BKEY = "otlog.books.v1", SKEY = "otlog.settings.v1";
let prepSessions = store.get(PKEY, []);          // {id,type:'study'|'video',topic,start,minutes,source,url}
const savePrep = () => store.set(PKEY, prepSessions);
let settings = Object.assign({ytName: "Dr Vinay Kumar Singh", ytChannel: ""}, store.get(SKEY, {}));
const saveSettings = () => store.set(SKEY, settings);
let books = store.get(BKEY, []);                 // {id,uri,name,size,pages,outline:[{t,p,l}]}
const saveBooks = () => store.set(BKEY, books.map(b => Object.assign({}, b, {file: undefined})).filter(b => !b.temp));
const getActive = () => store.get(AKEY, null);  // {type,topic,start,source,url}
const setActive = a => a ? store.set(AKEY, a) : localStorage.removeItem(AKEY);
let prepTopic = "";

const PREP_WINDOW_DAYS = 30;   // study/video done up to 30 days before a case counts as preparation for it

document.head.insertAdjacentHTML("beforeend", `<style>
  .prepbtn{display:flex;align-items:center;gap:12px;width:100%;text-align:left;border:0;border-radius:14px;padding:14px;margin-top:10px;font:inherit;color:#fff;cursor:pointer}
  .prepbtn .big{font-size:28px;line-height:1}
  .prepbtn b{display:block;font-size:16px} .prepbtn span.s{font-size:12.5px;opacity:.9}
  .prepbtn.study{background:#0F5257} .prepbtn.video{background:#C4302B}
  .linkbtn{background:none;border:0;color:var(--brand-2);font:inherit;font-size:13.5px;padding:8px 0;text-decoration:underline;cursor:pointer}
  .active{border:2px solid var(--accent)}
  .res{padding:10px 0;border-top:1px solid var(--line);cursor:pointer}
  .res:first-child{border-top:0}
  .res b{display:block;overflow-wrap:anywhere} .res .lvl1{padding-left:12px} .res .lvl2{padding-left:24px}
  mark{background:#ffe08a;padding:0 1px;border-radius:2px}
  .rbar{position:sticky;top:54px;z-index:4;background:#e8f0f0;display:flex;gap:6px;align-items:center;padding:6px 10px;border-bottom:1px solid var(--line)}
  .rbar button{border:0;background:#fff;border-radius:8px;padding:7px 10px;font:inherit;font-weight:700;color:var(--brand)}
  .rbar .pgno{flex:1;font-size:13px;color:var(--muted)}
  #pagesWrap{overflow-x:auto;background:#cfd8d8;margin:0 -16px}
  #pages{padding:8px 0}
  .pg{background:#fff;margin:0 auto 8px;position:relative;box-shadow:0 1px 3px rgba(0,0,0,.2)}
  .pg canvas{display:block;width:100%;height:100%}
  .pg .no{position:absolute;top:6px;right:8px;font-size:11px;color:#999}
  .findres{max-height:45vh;overflow:auto;background:#fff;border-bottom:1px solid var(--line);margin:0 -16px;padding:0 16px}
  .prog{height:6px;background:#e8f0f0;border-radius:3px;overflow:hidden;margin:8px 0}
  .prog i{display:block;height:100%;background:var(--brand-2);width:0}
</style>`);

/* ---------------- Sessions ---------------- */
function prepToday(type){
  const k = dayKey(Date.now());
  let m = prepSessions.filter(s => s.type === type && dayKey(s.start) === k).reduce((a, s) => a + (Number(s.minutes) || 0), 0);
  const a = getActive();
  if (a && a.type === type && dayKey(a.start) === k) m += activeMs(a) / 60000;
  return m;
}
/* Time counted for a running session.
   Campbell's reading counts only while the chapter is on screen: it pauses when the app goes to the
   background and is capped at the last "heartbeat" if the app was closed without stopping it.
   Video counts from opening YouTube until you come back; a paper-book timer runs until you stop it. */
const BEAT_MS = 5000;
function activeMs(a){
  if (!a) return 0;
  const since = a.since === undefined ? a.start : a.since;   // sessions started before this version
  let run = 0;
  if (since != null){
    let end = Date.now();
    if (a.screenOnly && a.beat) end = Math.min(end, a.beat + 2 * BEAT_MS);
    run = Math.max(0, end - since);
  }
  return (a.acc || 0) + run;
}
function pauseSession(){
  const a = getActive(); if (!a || !a.screenOnly || a.since == null) return;
  a.acc = activeMs(a); a.since = null; setActive(a);
}
function resumeSession(){
  const a = getActive(); if (!a || !a.screenOnly || a.since != null) return;
  a.since = Date.now(); a.beat = Date.now(); setActive(a);
}
setInterval(() => {
  const a = getActive();
  if (a && a.screenOnly && a.since != null && !document.hidden){ a.beat = Date.now(); setActive(a); }
}, BEAT_MS);
function startSession(a){
  const cur = getActive();
  if (cur) stopSession(true, true);
  const now = Date.now();
  setActive(Object.assign({start: now, since: now, acc: 0, beat: now}, a));
}
function stopSession(save, quiet){
  const a = getActive(); if (!a) return null;
  setActive(null);
  const minutes = Math.round(activeMs(a) / 60000);
  if (!save) return null;
  if (minutes < 1){ if (!quiet) toast("Less than 1 minute — not saved"); return null; }
  const s = {id: uid(), type: a.type, topic: a.topic || "", start: a.start, minutes, source: a.source || "", url: a.watchedUrl || a.url || ""};
  prepSessions.push(s); savePrep();
  if (!quiet) toast(`${a.type === "study" ? "📖 Study" : "▶ Video"} ${fmtDur(minutes)} saved for “${s.topic || s.source}”`);
  return s;
}

/* Preparation recorded for an operation (similar topic, within 30 days before the case). */
function prepFor(op, caseStart){
  const r = {study: [], video: [], studyMin: 0, videoMin: 0, studyText: "", videoText: ""};
  if (!op || !op.trim()) return r;
  prepSessions.filter(s => (isSimilar(op, s.topic) || (s.source && isSimilar(op, s.source))) &&
      s.start <= caseStart + 60000 && caseStart - s.start <= PREP_WINDOW_DAYS * 864e5)
    .sort((a, b) => a.start - b.start)
    .forEach(s => { r[s.type].push(s); r[s.type + "Min"] += Number(s.minutes) || 0; });
  r.studyText = r.study.map(s => `${s.source || s.topic} — ${fmtDate(s.start)} ${fmtTime(s.start)}, ${fmtDur(s.minutes)}`).join("\n");
  r.videoText = [...new Set(r.video.map(s => s.url).filter(Boolean))].join("\n");
  return r;
}
function prepFoundBox(p){
  if (!p.study.length && !p.video.length) return "";
  const line = (list, icon, label) => list.length ? `<div>${icon} <b>${label} ${fmtDur(list.reduce((a, s) => a + s.minutes, 0))}</b> in ${list.length} session${list.length > 1 ? "s" : ""}
      <span class="muted">(${list.map(s => `${fmtDate(s.start)} ${fmtTime(s.start)}`).join("; ")})</span></div>` : "";
  return `<div class="similar" style="background:#e9f5ef;border-color:#bfe0cc;margin:0 0 6px">
    <b>Preparation found automatically</b>${line(p.study, "📖", "Studied")}${line(p.video, "▶", "Watched video")}</div>`;
}

/* ---------------- YouTube ---------------- */
function videoUrl(topic, everywhere){
  const t = (topic || "").trim();
  if (!everywhere && settings.ytChannel && /youtube\.com\//i.test(settings.ytChannel))
    return settings.ytChannel.replace(/\/+(videos|featured|search.*)?$/i, "") + "/search?query=" + encodeURIComponent(t);
  const q = everywhere ? t + " surgical technique" : `${settings.ytName || ""} ${t}`;
  return "https://www.youtube.com/results?search_query=" + encodeURIComponent(q.trim());
}
function openExternal(url){
  if (window.AndroidBridge) AndroidBridge.openUrl(url); else window.open(url, "_blank");
}
function watchVideo(everywhere){
  const topic = prepTopic.trim();
  if (!topic){ toast("Type the operation / topic first"); $("#prepTopic") && $("#prepTopic").focus(); return; }
  const url = videoUrl(topic, everywhere);
  startSession({type: "video", topic, url, source: everywhere ? "YouTube" : (settings.ytName || "YouTube")});
  render();
  openExternal(url);
}

/* Coming back from YouTube: show the running video timer so it can be stopped & saved. */
window.onAppResume = function(){
  const a = getActive(), top = stack[stack.length - 1];
  if (top && top.kind === "reader"){ resumeSession(); return; }
  if (a && a.type === "video"){
    // Watching time = from opening YouTube until coming back here.
    if (top) { while (stack.length) leave(stack.pop()); }
    stopSession(true);
    tab = "prep"; render();
  } else if (!top) render();
};
/* The app went to the background (or the Logbook was closed): reading pauses. */
window.onAppPause = function(){ pauseSession(); };
/* Opened again after the Logbook was closed while reading: save the reading up to when it left the screen. */
(function(){
  const a = getActive();
  if (a && a.screenOnly) stopSession(true, true);
})();
let wasHidden = false;
document.addEventListener("visibilitychange", () => {
  if (document.hidden){ wasHidden = true; pauseSession(); }
  else { const top = stack[stack.length - 1]; if (top && top.kind === "reader") resumeSession(); }
  if (document.hidden) return;
  else if (wasHidden && !window.AndroidBridge){ wasHidden = false; window.onAppResume(); }
});

/* ---------------- Prepare tab ---------------- */
function recentTopics(){
  const seen = new Set(), out = [];
  [...prepSessions.map(s => ({t: s.topic, at: s.start})), ...entries.map(e => ({t: e.op, at: e.start}))]
    .sort((a, b) => b.at - a.at)
    .forEach(x => { const k = (x.t || "").trim(); if (k && !seen.has(k.toLowerCase())){ seen.add(k.toLowerCase()); out.push(k); } });
  return out.slice(0, 8);
}
function renderPrep(){
  $("#title").textContent = "Prepare for OT";
  const a = getActive();
  if (!prepTopic){ const t = getTimer(); prepTopic = (a && a.topic) || (t && t.op) || ""; }
  const chips = recentTopics();
  const tp = prepTopic.trim();
  const topicSessions = tp ? prepSessions.filter(s => isSimilar(tp, s.topic)) : [];
  const tStudy = topicSessions.filter(s => s.type === "study").reduce((x, s) => x + s.minutes, 0);
  const tVideo = topicSessions.filter(s => s.type === "video").reduce((x, s) => x + s.minutes, 0);
  const list = [...prepSessions].sort((x, y) => y.start - x.start).slice(0, 40);

  $("#main").innerHTML = `
    ${a ? `<div class="card active">
      <h2><span class="pulse"></span> ${a.type === "study" ? "📖 Studying" : "▶ Watching video"}</h2>
      <b style="overflow-wrap:anywhere">${esc(a.topic || a.source)}</b>
      ${a.source && a.source !== a.topic ? `<div class="small muted" style="overflow-wrap:anywhere">${esc(a.source)}</div>` : ""}
      <div class="timer" id="pclock">${clock(activeMs(a))}</div>
      <div class="small muted" style="text-align:center;margin-bottom:10px">Started ${fmtTime(a.start)} · ${fmtDate(a.start)}</div>
      ${a.type === "video" ? `<input type="url" id="vlink" placeholder="Paste the video link you watched (optional)" value="${esc(a.watchedUrl || "")}">
        <button class="linkbtn" id="reopen">↗ Open YouTube again</button>` : ""}
      <div class="row" style="margin-top:8px">
        <button class="btn ghost" id="pdiscard" style="flex:0 0 auto">Discard</button>
        <button class="btn stop" id="pstop">■ Stop &amp; save</button>
      </div></div>` : ""}

    <div class="card">
      <h2>🎯 What are you preparing for?</h2>
      <input type="text" id="prepTopic" list="topicList" placeholder="e.g. Tibial plateau fracture" value="${esc(prepTopic)}" autocomplete="off">
      <datalist id="topicList">${[...new Set([...chips, ...entries.map(e => e.op)])].map(n => `<option value="${esc(n)}">`).join("")}</datalist>
      ${chips.length ? `<div class="chips">${chips.map(c => `<button data-t="${esc(c)}" class="${c === prepTopic ? "on" : ""}">${esc(c)}</button>`).join("")}</div>` : ""}

      <button class="prepbtn study" id="goStudy"><span class="big">📖</span><span><b>Study — Campbell's</b>
        <span class="s">Find the chapter for this topic and read it here. Study time is recorded automatically.</span></span></button>
      <button class="prepbtn video" id="goVideo"><span class="big">▶</span><span><b>Watch video — ${esc(settings.ytName || "YouTube")}</b>
        <span class="s">Opens YouTube for this topic. Watching time counts until you come back here, then it is saved.</span></span></button>
      <div style="display:flex;flex-wrap:wrap;gap:0 18px">
        <button class="linkbtn" id="goVideoAll">Search all of YouTube</button>
        <button class="linkbtn" id="goPaper">Study from a paper book (timer only)</button>
      </div>
    </div>

    <div class="card">
      <h2>⏳ Preparation time</h2>
      <div class="stats" style="grid-template-columns:repeat(2,1fr)">
        <div class="stat p"><b>${fmtDur(prepToday("study"))}</b><span>Study today</span></div>
        <div class="stat" style="color:#C4302B"><b>${fmtDur(prepToday("video"))}</b><span>Video today</span></div>
      </div>
      ${tp ? `<div class="small muted" style="margin-top:10px">For “${esc(tp)}” and similar topics: 📖 <b style="color:var(--ink)">${fmtDur(tStudy)}</b> · ▶ <b style="color:var(--ink)">${fmtDur(tVideo)}</b> (${topicSessions.length} sessions)</div>` : ""}
    </div>

    <div class="card">
      <h2>🗒 Study &amp; video log</h2>
      ${list.length ? list.map(s => `<div class="item" data-pid="${s.id}">
          <span class="tag" style="background:${s.type === "study" ? "var(--brand)" : "#C4302B"}">${s.type === "study" ? "📖" : "▶"}</span>
          <div class="t"><b>${esc(s.topic || s.source)}</b>
          <span class="small muted">${fmtDate(s.start)} · ${fmtTime(s.start)} · ${fmtDur(s.minutes)}${s.source && s.type === "study" ? " · " + esc(s.source) : ""}</span></div>
          <span class="muted">✎</span></div>`).join("") : `<div class="empty">No study or video sessions yet.</div>`}
      ${list.length ? `<div class="hint">Tap a session to change its minutes (enter 0 to delete it).</div>` : ""}
    </div>`;

  const inp = $("#prepTopic");
  inp.oninput = () => { prepTopic = inp.value; };
  document.querySelectorAll(".chips button[data-t]").forEach(b => b.onclick = () => { prepTopic = b.dataset.t; renderPrep(); });
  $("#goStudy").onclick = () => { prepTopic = inp.value; push({kind: "campbell", q: prepTopic}); };
  $("#goVideo").onclick = () => { prepTopic = inp.value; watchVideo(false); };
  $("#goVideoAll").onclick = () => { prepTopic = inp.value; watchVideo(true); };
  $("#goPaper").onclick = () => {
    prepTopic = inp.value;
    if (!prepTopic.trim()){ toast("Type the operation / topic first"); inp.focus(); return; }
    startSession({type: "study", topic: prepTopic.trim(), source: "Book / notes"}); renderPrep();
  };
  document.querySelectorAll(".item[data-pid]").forEach(el => el.onclick = () => {
    const s = prepSessions.find(x => x.id === el.dataset.pid); if (!s) return;
    const v = prompt(`${s.type === "study" ? "Study" : "Video"} minutes for “${s.topic || s.source}” (0 = delete)`, s.minutes);
    if (v === null) return;
    const m = Math.round(Number(v));
    if (isNaN(m) || m < 0){ toast("Enter a number of minutes"); return; }
    if (m === 0) prepSessions = prepSessions.filter(x => x !== s); else s.minutes = m;
    savePrep(); renderPrep();
  });
  if (a){
    tick = setInterval(() => { const c = $("#pclock"); if (c) c.textContent = clock(activeMs(getActive())); }, 1000);
    $("#pstop").onclick = () => {
      const v = $("#vlink");
      if (v && v.value.trim()){ const cur = getActive(); cur.url = v.value.trim(); setActive(cur); }
      stopSession(true); renderPrep();
    };
    $("#pdiscard").onclick = () => { if (confirm("Discard this session without saving the time?")){ stopSession(false); renderPrep(); } };
    if ($("#vlink")) $("#vlink").oninput = ev => { const cur = getActive(); if (cur){ cur.watchedUrl = ev.target.value; setActive(cur); } };
    if ($("#reopen")) $("#reopen").onclick = () => openExternal(a.url);
  }
}

/* =====================================================================
   PDF books (Campbell's). Big books are read on demand, piece by piece.
   ===================================================================== */
let pdfjsReady = null;
const docs = {};          // bookId -> Promise<PDFDocumentProxy>
const memFiles = {};      // browser fallback: bookId -> File (not persisted)

function loadPdfjs(){
  if (!pdfjsReady) pdfjsReady = new Promise((res, rej) => {
    const s = document.createElement("script"); s.src = "pdfjs/pdf.min.js";
    s.onload = () => { pdfjsLib.GlobalWorkerOptions.workerSrc = "pdfjs/pdf.worker.min.js"; res(pdfjsLib); };
    s.onerror = () => rej(new Error("PDF reader failed to load")); document.head.appendChild(s);
  });
  return pdfjsReady;
}
function b64ToBytes(b64){
  const bin = atob(b64), out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}
function bookSource(book){
  if (memFiles[book.id]){
    const f = memFiles[book.id];
    return {size: f.size, read: async (o, l) => new Uint8Array(await f.slice(o, o + l).arrayBuffer())};
  }
  if (!window.AndroidBridge) throw new Error("Re-link this book (files linked in a browser are not remembered)");
  const size = AndroidBridge.pdfSize(book.uri);
  if (!(size > 0)) throw new Error("Cannot open “" + book.name + "”. It may have been moved — please link it again.");
  return {size, read: async (o, l) => b64ToBytes(AndroidBridge.readChunk(book.uri, o, l))};
}
function openDoc(book){
  if (!docs[book.id]) docs[book.id] = (async () => {
    const lib = await loadPdfjs();
    const src = bookSource(book);
    const first = await src.read(0, Math.min(src.size, 262144));
    const tr = new lib.PDFDataRangeTransport(src.size, first);
    tr.requestDataRange = (begin, end) => {
      src.read(begin, end - begin).then(chunk => tr.onDataRange(begin, chunk)).catch(e => console.error(e));
    };
    return lib.getDocument({range: tr, length: src.size, rangeChunkSize: 262144, disableAutoFetch: true,
      disableStream: true, isEvalSupported: false, standardFontDataUrl: "pdfjs/standard_fonts/"}).promise;
  })().catch(e => { delete docs[book.id]; throw e; });
  return docs[book.id];
}

/* Read the PDF's bookmarks (chapter list) once and remember them. */
async function indexBook(book, progress){
  const doc = await openDoc(book);
  book.pages = doc.numPages;
  const outline = await doc.getOutline() || [];
  const flat = [];
  (function walk(items, l){ items.forEach(it => { flat.push({it, l}); if (it.items && it.items.length && l < 8) walk(it.items, l + 1); }); })(outline, 0);
  const out = [];
  for (let i = 0; i < flat.length; i++){
    const {it, l} = flat[i];
    try{
      let dest = it.dest;
      if (typeof dest === "string") dest = await doc.getDestination(dest);
      if (Array.isArray(dest) && dest[0] != null){
        const p = typeof dest[0] === "object" ? await doc.getPageIndex(dest[0]) : Number(dest[0]);
        if (!isNaN(p)) out.push({t: String(it.title || "").replace(/\s+/g, " ").trim(), p: p + 1, l});
      }
    }catch(e){ /* skip broken bookmark */ }
    if (progress && i % 20 === 0) progress(i / flat.length);
  }
  book.outline = out; book.indexed = true; book.ov = 2;
  outlineWords.clear();
  saveBooks();
  ensureTextIndex();
}

window.onPdfPicked = function(list){
  (list || []).forEach(f => {
    if (books.some(b => b.uri === f.uri)) return;
    books.push({id: uid(), uri: f.uri, name: f.name, size: f.size});
  });
  saveBooks(); render();
};
function linkBook(){
  if (window.AndroidBridge) { AndroidBridge.pickPdf(); return; }
  const i = document.createElement("input"); i.type = "file"; i.accept = "application/pdf"; i.multiple = true;
  i.onchange = () => { [...i.files].forEach(f => { const id = uid(); memFiles[id] = f; books.push({id, uri: "mem:" + id, name: f.name, size: f.size, temp: true}); }); render(); };
  i.click();
}

/* ---------------- Smart search (typo-tolerant) ----------------
   "tibial plateaue" finds "Tibial Plateau Fractures"; plurals, missing / extra letters and one or
   two typos are forgiven. Titles of every bookmark level are searched, then the pages' text. */
const fz = s => String(s || "").toLowerCase().normalize("NFD").replace(/[̀-ͯ]/g, "").replace(/[^a-z0-9]+/g, " ").trim();
const stemW = w => w.length > 4 ? w.replace(/(ies|es|s|e)$/, "") : w;
function lev(a, b, max){
  if (Math.abs(a.length - b.length) > max) return max + 1;
  let prev = Array.from({length: b.length + 1}, (_, i) => i);
  for (let i = 1; i <= a.length; i++){
    const cur = [i]; let best = i;
    for (let j = 1; j <= b.length; j++){
      cur[j] = Math.min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
      if (cur[j] < best) best = cur[j];
    }
    if (best > max) return max + 1;
    prev = cur;
  }
  return prev[b.length];
}
function qWords(q){
  const all = fz(q).split(" ").filter(Boolean);
  const ws = all.filter(w => w.length >= 3 && !STOP.has(w));
  return [...new Set((ws.length ? ws : all.filter(w => w.length >= 2)).map(stemW))];
}
/* How well query word [q] matches one of [words] (stemmed): 1 exact … 0.6 typo, 0 none. */
function wordHit(q, words){
  let best = 0;
  for (const w of words){
    if (w === q) return 1;
    if (q.length >= 3 && w.startsWith(q)) best = Math.max(best, 0.9);
    else if (q.length >= 5 && w.length >= q.length - 1 && q.startsWith(w)) best = Math.max(best, 0.8);
    else if (q.length >= 4 && w[0] === q[0]){
      const max = q.length >= 8 ? 2 : 1;
      if (lev(q, w, max) <= max) best = Math.max(best, 0.65);
    }
  }
  return best;
}
const outlineWords = new Map();   // outline entry → its stemmed words (not saved)
function titleWords(o){
  let w = outlineWords.get(o);
  if (!w){ w = fz(o.t).split(" ").filter(Boolean).map(stemW); outlineWords.set(o, w); }
  return w;
}
/* The chapter / section path above outline entry i: "Fractures of the lower extremity › Tibia". */
function crumbs(b, i){
  const out = []; let lvl = b.outline[i].l;
  for (let j = i - 1; j >= 0 && lvl > 0; j--) if (b.outline[j].l < lvl){ out.unshift(b.outline[j].t); lvl = b.outline[j].l; }
  return out;
}
/* Search bookmark titles at every level. All words must match (one may miss in 3+ word searches). */
function searchOutline(q){
  const words = qWords(q);
  if (!words.length) return [];
  const phrase = fz(q);
  const res = [];
  books.forEach(b => (b.outline || []).forEach((o, i) => {
    const tw = titleWords(o);
    let sum = 0, hits = 0;
    words.forEach(w => { const h = wordHit(w, tw); if (h){ hits++; sum += h; } });
    if (!hits || hits < words.length - (words.length >= 3 ? 1 : 0)) return;
    const exact = fz(o.t).includes(phrase);
    // More specific (deeper, shorter) titles that match everything rank first.
    const score = sum * 10 + (hits === words.length ? 25 : 0) + (exact ? 30 : 0) + Math.min(o.l, 4) * 2 - Math.min(tw.length, 20) * 0.3;
    res.push({b, i, o, score});
  }));
  return res.sort((x, y) => y.score - x.score || x.o.p - y.o.p).slice(0, 80);
}
/* Highlight words that match the query, typos included. */
function hlFuzzy(text, q){
  const words = qWords(q);
  return esc(text).replace(/[A-Za-z0-9]+/g, t => t.length >= 3 && words.some(w => wordHit(w, [stemW(fz(t))])) ? `<mark>${t}</mark>` : t);
}

/* ---------------- Page text index (IndexedDB), built once in the background ---------------- */
let tdbP = null;
function tdb(){
  return tdbP || (tdbP = new Promise((res, rej) => {
    const rq = indexedDB.open("otlog_text", 1);
    rq.onupgradeneeded = () => rq.result.createObjectStore("pages");
    rq.onsuccess = () => res(rq.result); rq.onerror = () => rej(rq.error);
  }));
}
async function tPut(rows){
  const db = await tdb();
  await new Promise((res, rej) => { const tx = db.transaction("pages", "readwrite"); rows.forEach(r => tx.objectStore("pages").put(r.t, r.k)); tx.oncomplete = res; tx.onerror = () => rej(tx.error); });
}
let textIndexing = false;
async function ensureTextIndex(){
  if (textIndexing) return;
  textIndexing = true;
  try{
    for (const b of books){
      if (!b.indexed || b.failed || b.temp || b.textDone) continue;
      let doc; try{ doc = await openDoc(b); }catch(e){ continue; }
      for (let p = (b.textUpto || 0) + 1; p <= doc.numPages; ){
        const rows = [];
        for (const end = Math.min(doc.numPages, p + 19); p <= end; p++){
          const page = await doc.getPage(p);
          const tc = await page.getTextContent();
          rows.push({k: b.id + "|" + p, t: tc.items.map(i => i.str).join(" ").replace(/\s+/g, " ")});
          page.cleanup();
        }
        await tPut(rows);
        b.textUpto = p - 1; saveBooks();
        const el = $("#tidx"); if (el) el.textContent = `Making the whole book searchable: ${b.name} · page ${b.textUpto} of ${doc.numPages}`;
      }
      b.textDone = true; saveBooks();
    }
  } finally {
    textIndexing = false;
    const el = $("#tidx"); if (el) el.textContent = books.every(b => b.textDone || b.temp || b.failed) ? "" : el.textContent;
  }
}
/* All indexed pages as [key, text, simplified text], kept in memory until more pages are indexed. */
let pageCache = null;
async function pageRows(){
  const n = books.reduce((a, b) => a + (b.textUpto || 0), 0) + ":" + books.length;
  if (pageCache && pageCache.n === n) return pageCache.rows;
  const db = await tdb();
  const rows = [];
  await new Promise(res => {
    const cur = db.transaction("pages").objectStore("pages").openCursor();
    cur.onsuccess = () => { const c = cur.result; if (!c) return res(); rows.push([c.key, c.value, fz(c.value)]); c.continue(); };
    cur.onerror = () => res();
  });
  const ids = new Set(books.map(b => b.id));   // skip pages of unlinked books
  pageCache = {n, rows: rows.filter(r => ids.has(String(r[0]).split("|")[0]))};
  return pageCache.rows;
}
/* Pages whose text mentions the search words (typos corrected against the book's own words). */
let pageSearchRun = 0;
async function pageSearch(q, box){
  const run = ++pageSearchRun, words = qWords(q);
  if (!words.length || !books.some(b => (b.textUpto || 0) > 0)) { box.innerHTML = ""; return; }
  box.innerHTML = `<div class="small muted" style="padding:8px 0">Searching inside the pages…</div>`;
  const vocab = new Map();   // words already tried for "did you mean"
  const lower = await pageRows();
  if (run !== pageSearchRun) return;
  // Correct each word to a spelling that occurs in the book.
  const fixed = words.map(w => {
    if (lower.some(x => x[2].includes(w))) return w;
    let best = null, bestD = 9;
    const max = w.length >= 8 ? 2 : 1;
    for (const x of lower){
      for (const t of x[2].split(" ")){
        if (t.length < 4 || t[0] !== w[0] || vocab.has(t)) continue;
        vocab.set(t, 1);
        const d = lev(w, stemW(t), max);
        if (d <= max && d < bestD){ best = stemW(t); bestD = d; }
      }
      if (bestD === 1 && best) break;
    }
    return best || w;
  });
  const hits = [];
  for (const [k, t, f] of lower){
    const n = fixed.filter(w => f.includes(w)).length;
    if (n < fixed.length) continue;
    const phrase = f.includes(fixed.join(" ")) ? 1 : 0;
    const count = fixed.reduce((a, w) => a + (f.split(w).length - 1), 0);
    hits.push({k, t, f, score: phrase * 100 + Math.min(count, 40)});
  }
  hits.sort((a, b) => b.score - a.score);
  if (run !== pageSearchRun) return;
  const corrected = fixed.join(" ") !== words.join(" ");
  box.innerHTML = `<div class="small muted" style="padding:10px 0 4px">${hits.length ? `Pages that mention it (${hits.length})` : "No page mentions all these words."}${corrected ? ` · showing results for <b>${esc(fixed.join(" "))}</b>` : ""}</div>`;
  hits.slice(0, 40).forEach(h => {
    const [bid, ps] = h.k.split("|"), p = Number(ps), b = books.find(x => x.id === bid);
    if (!b) return;
    const at = h.f.indexOf(fixed[0]);
    const snip = h.t.slice(Math.max(0, at - 70), at + 110);
    // Which chapter / section this page is in.
    let sec = null; (b.outline || []).forEach((o, i) => { if (o.p <= p && (!sec || o.p >= sec.o.p)) sec = {o, i}; });
    const d = document.createElement("div"); d.className = "res";
    d.innerHTML = `<b>${sec ? esc(sec.o.t) + " · " : ""}page ${p}</b><span class="small">…${hlFuzzy(snip, fixed.join(" "))}…</span><span class="small muted">${esc(b.name)}</span>`;
    d.onclick = () => push({kind: "reader", bookId: b.id, page: p, end: Math.min(b.pages || p + 30, p + 30), title: `${q} (p. ${p})`, topic: q});
    box.appendChild(d);
  });
}
function chapterEnd(b, i){
  const o = b.outline[i];
  for (let j = i + 1; j < b.outline.length; j++) if (b.outline[j].l <= o.l && b.outline[j].p > o.p) return b.outline[j].p - 1;
  return b.pages || o.p + 40;
}
function hl(text, q){
  if (qWords(q).length) return hlFuzzy(text, q);
  let h = esc(text);
  keywords(q).forEach(w => { h = h.replace(new RegExp("(" + w.replace(/[.*+?^${}()|[\]\\]/g, "\\$&") + ")", "ig"), "<mark>$1</mark>"); });
  return h;
}

/* ---------------- Campbell's search screen ---------------- */
function renderCampbell(view){
  $("#title").textContent = "Campbell's — find chapter";
  const need = books.filter(b => (!b.indexed || (b.ov || 1) < 2) && !b.failed);
  const q = view.q || "";
  const results = q.trim() ? searchOutline(q) : [];
  const chapters = !q.trim() ? books.flatMap(b => (b.outline || []).map((o, i) => ({b, i, o})).filter(x => x.o.l === 0)) : [];

  $("#main").innerHTML = `
    <input type="search" id="cq" placeholder="Search chapter, e.g. tibial plateau" value="${esc(q)}">
    ${books.length ? "" : `<div class="card" style="margin-top:12px">
      <h2>📚 Link your Campbell's Operative Orthopaedics</h2>
      <p class="small" style="margin-top:0">Choose the PDF file(s) of Campbell's on this phone — you can select all volumes at once. This is done only once; the app then finds the right chapter for each operation.</p>
      <button class="btn block" id="link1">Choose Campbell's PDF(s)</button>
      <button class="linkbtn" id="online">Or search the topic online instead</button>
    </div>`}
    <div id="idx"></div>
    ${books.length ? `<div class="card" style="margin-top:12px;padding:4px 14px" id="results">
      ${q.trim() ? (results.length ? results.map(r => `<div class="res" data-b="${r.b.id}" data-i="${r.i}">
          <b>${hl(r.o.t, q)}</b>
          <span class="small muted">${crumbs(r.b, r.i).map(esc).join(" › ") || "Chapter"} · page ${r.o.p}</span></div>`).join("")
        : `<div class="empty">${need.length ? "Reading chapter list…" : "No chapter or section title matches — see the pages below."}</div>`)
      : (chapters.length ? `<div class="small muted" style="padding:10px 0 4px">All chapters</div>` + chapters.map(r => `<div class="res" data-b="${r.b.id}" data-i="${r.i}"><b>${esc(r.o.t)}</b><span class="small muted">${esc(r.b.name)} · page ${r.o.p}</span></div>`).join("")
        : `<div class="empty">Type a topic above.</div>`)}
    </div>
    ${q.trim() ? `<button class="btn ghost block" id="full">🔎 Search the full text of the book for “${esc(q)}”</button>` : ""}
    ${q.trim() ? `<div class="card" style="margin-top:12px;padding:4px 14px" id="pageres"></div>` : ""}
    <div class="small muted" id="tidx" style="margin-top:6px"></div>
    <div id="fullres"></div>
    <div class="card" style="margin-top:12px">
      <h2>📚 Linked books</h2>
      ${books.map(b => `<div class="row" style="padding:6px 0;border-top:1px solid var(--line)">
          <div style="flex:1;min-width:0"><b style="overflow-wrap:anywhere;font-size:14px">${esc(b.name)}</b>
          <div class="small muted">${b.failed ? "⚠ " + esc(b.failed) : b.indexed ? `${b.pages} pages · ${b.outline.length} chapters/sections` : "Reading chapter list…"}</div></div>
          <button class="btn ghost" data-open="${b.id}" style="flex:0 0 auto;padding:8px 10px">Open</button>
          <button class="btn danger" data-rm="${b.id}" style="flex:0 0 auto;padding:8px 10px">✕</button></div>`).join("")}
      <button class="btn ghost block" id="link2" style="margin-top:8px">＋ Link another volume</button>
    </div>` : ""}`;

  const cq = $("#cq");
  let deb;
  cq.oninput = () => { clearTimeout(deb); deb = setTimeout(() => { view.q = cq.value; const pos = cq.selectionStart; renderCampbell(view); const n = $("#cq"); n.focus(); n.setSelectionRange(pos, pos); }, 350); };
  if ($("#link1")) $("#link1").onclick = linkBook;
  if ($("#link2")) $("#link2").onclick = linkBook;
  if ($("#online")) $("#online").onclick = () => openExternal("https://www.google.com/search?q=" + encodeURIComponent("Campbell's Operative Orthopaedics " + (cq.value || prepTopic)));
  document.querySelectorAll(".res[data-b]").forEach(el => el.onclick = () => {
    const b = books.find(x => x.id === el.dataset.b), i = Number(el.dataset.i), o = b.outline[i];
    view.scrollY = window.scrollY;
    push({kind: "reader", bookId: b.id, page: o.p, end: chapterEnd(b, i), title: o.t, topic: (view.q || prepTopic || o.t).trim()});
  });
  document.querySelectorAll("[data-rm]").forEach(el => el.onclick = () => {
    if (!confirm("Unlink this book? (The PDF file on your phone is not deleted.)")) return;
    books = books.filter(b => b.id !== el.dataset.rm); saveBooks(); renderCampbell(view);
  });
  document.querySelectorAll("[data-open]").forEach(el => el.onclick = () => {
    const b = books.find(x => x.id === el.dataset.open);
    const p = Number(prompt("Open at page number (1 – " + (b.pages || "?") + ")", "1"));
    if (!p) return;
    view.scrollY = window.scrollY;
    push({kind: "reader", bookId: b.id, page: p, end: Math.min(b.pages || p + 40, p + 40), title: b.name + " — p. " + p, topic: (view.q || prepTopic || b.name).trim()});
  });
  if ($("#full")) $("#full").onclick = () => fullTextSearch(view.q);
  if ($("#pageres")) pageSearch(q, $("#pageres"));
  if (!need.length) ensureTextIndex();

  // Read chapter lists of newly linked books (one at a time).
  if (need.length && !view.indexing){
    view.indexing = true;
    const b = need[0];
    $("#idx").innerHTML = `<div class="card small" style="margin-top:12px">Reading chapter list of <b>${esc(b.name)}</b>… <div class="prog"><i id="ip"></i></div></div>`;
    indexBook(b, f => { const i = $("#ip"); if (i) i.style.width = Math.round(f * 100) + "%"; })
      .catch(e => { b.failed = e.message; saveBooks(); })
      .finally(() => { view.indexing = false; if (stack[stack.length - 1] === view) renderCampbell(view); });
  }
}

let fullSearchRun = 0;
async function fullTextSearch(q){
  const run = ++fullSearchRun, box = $("#fullres"), needle = q.trim().toLowerCase();
  if (!needle) return;
  box.innerHTML = `<div class="card" style="margin-top:12px"><div class="small">Searching… <span id="fsp"></span> <button class="linkbtn" id="fstop">Stop</button></div><div class="prog"><i id="fsb"></i></div><div id="fsl"></div></div>`;
  $("#fstop").onclick = () => { fullSearchRun++; $("#fsp").textContent = "stopped"; };
  let found = 0;
  for (const b of books){
    let doc; try{ doc = await openDoc(b); }catch(e){ continue; }
    for (let p = 1; p <= doc.numPages; p++){
      if (run !== fullSearchRun || !document.body.contains(box)) return;
      const page = await doc.getPage(p);
      const tc = await page.getTextContent();
      const txt = tc.items.map(i => i.str).join(" ").replace(/\s+/g, " ");
      const at = txt.toLowerCase().indexOf(needle);
      page.cleanup();
      if (at >= 0){
        found++;
        const snip = txt.slice(Math.max(0, at - 60), at + needle.length + 80);
        const d = document.createElement("div"); d.className = "res";
        d.innerHTML = `<b>${esc(b.name)} · page ${p}</b><span class="small">…${hl(snip, q)}…</span>`;
        d.onclick = () => push({kind: "reader", bookId: b.id, page: p, end: Math.min(doc.numPages, p + 30), title: `${q} (p. ${p})`, topic: q});
        $("#fsl").appendChild(d);
      }
      if (p % 10 === 0){ const s = $("#fsp"); if (s) s.textContent = `${b.name}: page ${p} of ${doc.numPages} · ${found} found`; const bar = $("#fsb"); if (bar) bar.style.width = (p / doc.numPages * 100) + "%"; }
      if (found >= 80) break;
    }
  }
  const s = $("#fsp"); if (s && run === fullSearchRun) s.textContent = `done · ${found} page${found === 1 ? "" : "s"} found`;
}

/* ---------------- Reader (study timer runs while it is open) ---------------- */
function renderReader(view){
  const book = books.find(b => b.id === view.bookId);
  if (!book){ pop(); return; }
  if (!view.started){
    view.started = true;
    startSession({type: "study", topic: view.topic, source: `Campbell's: ${view.title} (p. ${view.page})`, screenOnly: true});
    view.onLeave = () => { view.closed = true; if (observer) observer.disconnect(); stopSession(true); };
  }
  view.zoom = view.zoom || 1;
  const a = getActive();
  const head = () => { const x = getActive(); $("#title").textContent = `📖 ${x ? clock(activeMs(x)) : ""} · ${view.title}`; };
  head();
  tick = setInterval(head, 1000);
  $("#main").innerHTML = `
    <div class="rbar">
      <span class="pgno" id="pgno">Page ${view.page}</span>
      <button id="zo" aria-label="Zoom out">A−</button><button id="zi" aria-label="Zoom in">A+</button>
      <button id="fnd" aria-label="Find">🔎</button>
    </div>
    <div id="findbox" class="hidden" style="margin:0 -16px;padding:8px 16px;background:#fff">
      <div class="row"><input type="search" id="fq" placeholder="Find in this chapter"><button class="btn" id="fgo" style="flex:0 0 auto;padding:10px 14px">Find</button></div>
    </div>
    <div class="findres hidden" id="flist"></div>
    <div id="pagesWrap"><div id="pages"><div class="empty">Opening book…</div></div></div>
    <div id="more" style="padding:12px 0"></div>`;
  $("#main").style.paddingBottom = "24px";

  openDoc(book).then(doc => { if (!view.closed) layoutPages(view, doc); })
    .catch(e => { $("#pages").innerHTML = `<div class="card" style="margin:12px 16px">⚠ ${esc(e.message)}</div>`; });

  $("#zi").onclick = () => setZoom(view, Math.min(3, view.zoom + 0.5));
  $("#zo").onclick = () => setZoom(view, Math.max(1, view.zoom - 0.5));
  $("#fnd").onclick = () => { $("#findbox").classList.toggle("hidden"); $("#fq").focus(); };
  const find = () => findInChapter(view, $("#fq").value);
  $("#fgo").onclick = find;
  $("#fq").onkeydown = ev => { if (ev.key === "Enter") find(); };
}

let observer = null, visible = new Set();
async function layoutPages(view, doc){
  const end = Math.min(doc.numPages, Math.max(view.page, view.end), view.page + (view.extra || 0) + 150);
  view.page = Math.min(Math.max(1, view.page), doc.numPages);
  const first = await doc.getPage(view.page);
  const vp = first.getViewport({scale: 1});
  view.ratio = vp.height / vp.width; view.doc = doc; view.last = end;
  const pages = $("#pages"); if (!pages) return;
  pages.innerHTML = "";
  pages.style.width = (view.zoom * 100) + "%";
  if (observer) observer.disconnect();
  visible = new Set();
  observer = new IntersectionObserver(ents => ents.forEach(en => {
    if (en.isIntersecting){ visible.add(en.target); drawPage(view, en.target); }
    else { visible.delete(en.target); clearPage(en.target); }
  }), {rootMargin: "1200px 0px"});
  for (let p = view.page; p <= end; p++) addPageDiv(view, p);
  const more = $("#more");
  more.innerHTML = end < doc.numPages ? `<button class="btn ghost block" id="morebtn">Continue reading (next pages from ${end + 1})</button>` : "";
  if ($("#morebtn")) $("#morebtn").onclick = () => {
    const from = view.last + 1, to = Math.min(doc.numPages, view.last + 30);
    for (let p = from; p <= to; p++) addPageDiv(view, p);
    view.last = to;
    if (to >= doc.numPages) more.innerHTML = "";
    else $("#morebtn").textContent = `Continue reading (next pages from ${to + 1})`;
  };
  window.onscroll = () => {
    if (view.closed){ window.onscroll = null; return; }
    const el = document.elementFromPoint(innerWidth / 2, innerHeight / 2);
    const pg = el && el.closest && el.closest(".pg");
    if (pg) $("#pgno").textContent = `Page ${pg.dataset.p} of ${doc.numPages}`;
  };
  $("#pgno").textContent = `Page ${view.page} of ${doc.numPages}`;
}
function addPageDiv(view, p){
  const d = document.createElement("div");
  d.className = "pg"; d.dataset.p = p; d.id = "pg" + p;
  d.style.height = ($("#pages").clientWidth * view.ratio) + "px";
  d.innerHTML = `<span class="no">${p}</span>`;
  $("#pages").appendChild(d);
  observer.observe(d);
}
async function drawPage(view, div){
  const z = String(view.zoom);
  if (div.dataset.z === z || div.dataset.busy) return;
  div.dataset.busy = "1";
  try{
    const page = await view.doc.getPage(Number(div.dataset.p));
    const vp1 = page.getViewport({scale: 1});
    const cssW = div.clientWidth || $("#pages").clientWidth;
    div.style.height = (cssW * vp1.height / vp1.width) + "px";
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const vp = page.getViewport({scale: cssW / vp1.width * dpr});
    const c = document.createElement("canvas"); c.width = Math.floor(vp.width); c.height = Math.floor(vp.height);
    await page.render({canvasContext: c.getContext("2d"), viewport: vp}).promise;
    if (!visible.has(div)) return;
    div.querySelectorAll("canvas").forEach(x => x.remove());
    div.prepend(c); div.dataset.z = z;
  }catch(e){ console.error(e); }
  finally{ delete div.dataset.busy; }
}
function clearPage(div){ div.querySelectorAll("canvas").forEach(c => { c.width = 0; c.remove(); }); delete div.dataset.z; }
function setZoom(view, z){
  if (!view.doc || z === view.zoom) return;
  const el = document.elementFromPoint(innerWidth / 2, innerHeight / 2);
  const pg = el && el.closest && el.closest(".pg");
  view.zoom = z;
  const pages = $("#pages"); pages.style.width = (z * 100) + "%";
  pages.querySelectorAll(".pg").forEach(d => { d.style.height = (pages.clientWidth * view.ratio) + "px"; if (!visible.has(d)) clearPage(d); });
  if (pg) pg.scrollIntoView();
  visible.forEach(d => drawPage(view, d));
}
async function findInChapter(view, q){
  q = (q || "").trim().toLowerCase(); const box = $("#flist");
  if (!q || !view.doc) return;
  box.classList.remove("hidden"); box.innerHTML = `<div class="small muted" style="padding:8px 0">Searching…</div>`;
  const out = [];
  for (let p = view.page; p <= view.last; p++){
    const page = await view.doc.getPage(p);
    const txt = (await page.getTextContent()).items.map(i => i.str).join(" ").replace(/\s+/g, " ");
    const at = txt.toLowerCase().indexOf(q);
    if (at >= 0) out.push({p, s: txt.slice(Math.max(0, at - 50), at + q.length + 60)});
  }
  box.innerHTML = (out.length ? out.map(r => `<div class="res" data-p="${r.p}"><b>Page ${r.p}</b><span class="small">…${hl(r.s, q)}…</span></div>`).join("")
    : `<div class="small muted" style="padding:8px 0">Not found in this chapter.</div>`) + `<button class="linkbtn" id="fclose">Close results</button>`;
  box.querySelectorAll(".res").forEach(el => el.onclick = () => { box.classList.add("hidden"); const d = $("#pg" + el.dataset.p); if (d) d.scrollIntoView(); });
  $("#fclose").onclick = () => box.classList.add("hidden");
}

/* Restore the normal bottom padding when leaving the reader. */
const _render = render;
render = function(){ $("#main").style.paddingBottom = ""; if (stack[stack.length - 1]?.kind !== "reader") window.onscroll = null; _render(); };
// Pull in OT cases recorded by the Simple Time Tracker / Progress Pal timers, now and every minute.
try{ const n0 = importStt(); if (n0) setTimeout(() => toast(`⏱ ${n0} OT case${n0 === 1 ? "" : "s"} added from the timer — add details`), 600); }catch(err){ console.error(err); }
setInterval(() => { try{ if (importStt() && !stack.length) render(); }catch(err){} }, 60000);
document.addEventListener("visibilitychange", () => { if (!document.hidden){ try{ if (importStt() && !stack.length) render(); }catch(err){} } });

render();
