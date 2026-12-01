"use strict";
/* =====================================================================
   Documents of an OT case (optional): photos of the OT note, consent,
   X-rays, implant stickers… Taken with the camera or picked from the
   gallery, kept in IndexedDB on this phone and included in backups.
   ===================================================================== */
document.head.insertAdjacentHTML("beforeend", `<style>
  .thumbs{display:grid;grid-template-columns:repeat(auto-fill,minmax(88px,1fr));gap:8px;margin:6px 0 10px}
  .thumb{position:relative;aspect-ratio:1;border-radius:10px;overflow:hidden;background:#e8f0f0;border:1px solid var(--line)}
  .thumb img{width:100%;height:100%;object-fit:cover;display:block}
  .thumb .x{position:absolute;top:3px;right:3px;width:26px;height:26px;border-radius:13px;border:0;background:rgba(0,0,0,.6);color:#fff;font-weight:700}
  .docview{position:fixed;inset:0;z-index:50;background:#000;display:flex;flex-direction:column}
  .docview .bar{display:flex;justify-content:space-between;align-items:center;color:#fff;padding:10px 14px;font-size:14px}
  .docview .bar button{background:none;border:0;color:#fff;font-size:15px;font-weight:700;padding:6px 10px}
  .docview .img{flex:1;overflow:auto;display:flex;align-items:center;justify-content:center}
  .docview img{max-width:100%;max-height:100%;touch-action:pinch-zoom}
</style>`);

let docDbP = null;
function docDb(){
  return docDbP || (docDbP = new Promise((res, rej) => {
    const rq = indexedDB.open("otlog_docs", 1);
    rq.onupgradeneeded = () => rq.result.createObjectStore("imgs");
    rq.onsuccess = () => res(rq.result); rq.onerror = () => rej(rq.error);
  }));
}
async function docPut(id, dataUrl){
  const db = await docDb();
  return new Promise((res, rej) => { const tx = db.transaction("imgs", "readwrite"); tx.objectStore("imgs").put(dataUrl, id); tx.oncomplete = res; tx.onerror = () => rej(tx.error); });
}
async function docGet(id){
  const db = await docDb();
  return new Promise(res => { const rq = db.transaction("imgs").objectStore("imgs").get(id); rq.onsuccess = () => res(rq.result || null); rq.onerror = () => res(null); });
}
async function docDel(ids){
  if (!ids || !ids.length) return;
  const db = await docDb();
  return new Promise(res => { const tx = db.transaction("imgs", "readwrite"); ids.forEach(id => tx.objectStore("imgs").delete(id)); tx.oncomplete = res; tx.onerror = res; });
}

/* Photos arrive here (data: URLs, already shrunk) from the camera / gallery. */
let docSink = null;
window.onDocImages = function(list){ if (docSink) docSink(list || []); };
function pickDocImages(camera){
  if (window.AndroidBridge && AndroidBridge.pickImages){ AndroidBridge.pickImages(!!camera); return; }
  const i = document.createElement("input"); i.type = "file"; i.accept = "image/*"; i.multiple = !camera; if (camera) i.capture = "environment";
  i.onchange = () => Promise.all([...i.files].map(f => new Promise(r => { const fr = new FileReader(); fr.onload = () => r(fr.result); fr.readAsDataURL(f); }))).then(l => window.onDocImages(l));
  i.click();
}

function thumbHTML(id, removable){
  return `<div class="thumb" data-doc="${id}"><img alt="">${removable ? `<button class="x" data-rmdoc="${id}" type="button">✕</button>` : ""}</div>`;
}
async function fillThumbs(box){
  for (const t of box.querySelectorAll(".thumb[data-doc]")){
    const src = await docGet(t.dataset.doc);
    if (src) t.querySelector("img").src = src; else t.remove();
  }
}
function openDocViewer(ids, start){
  let i = Math.max(0, ids.indexOf(start));
  const v = document.createElement("div"); v.className = "docview";
  const show = async () => {
    v.innerHTML = `<div class="bar"><button id="dvClose">✕ Close</button><span>${i + 1} / ${ids.length}</span>
      <span><button id="dvPrev">‹</button><button id="dvNext">›</button></span></div><div class="img"><img id="dvImg" alt=""></div>`;
    v.querySelector("#dvImg").src = await docGet(ids[i]) || "";
    v.querySelector("#dvClose").onclick = close;
    v.querySelector("#dvPrev").onclick = () => { i = (i - 1 + ids.length) % ids.length; show(); };
    v.querySelector("#dvNext").onclick = () => { i = (i + 1) % ids.length; show(); };
  };
  const prevBack = window.handleBack;
  const close = () => { v.remove(); window.handleBack = prevBack; };
  window.handleBack = () => { close(); return true; };
  document.body.appendChild(v); show();
}

/* The Documents card of the case form. */
function docsForm(view, e){
  if (!Array.isArray(e.docs)) e.docs = [];
  view.addedDocs = view.addedDocs || [];
  const box = $("#docThumbs");
  const draw = () => {
    box.innerHTML = e.docs.length ? e.docs.map(id => thumbHTML(id, true)).join("") : `<div class="small muted" style="grid-column:1/-1">No documents added.</div>`;
    fillThumbs(box);
    box.querySelectorAll(".thumb[data-doc] img").forEach(img => img.onclick = () => openDocViewer(e.docs, img.parentElement.dataset.doc));
    box.querySelectorAll("[data-rmdoc]").forEach(b => b.onclick = () => {
      if (!confirm("Remove this document from the case?")) return;
      e.docs = e.docs.filter(x => x !== b.dataset.rmdoc);
      view.removedDocs = (view.removedDocs || []).concat(b.dataset.rmdoc);
      draw();
    });
  };
  docSink = async list => {
    for (const dataUrl of list){
      if (!dataUrl) continue;
      const id = "doc_" + uid();
      await docPut(id, dataUrl);
      e.docs.push(id); view.addedDocs.push(id);
    }
    if (document.body.contains(box)) draw();
    toast(list.length === 1 ? "Document added" : `${list.length} documents added`);
  };
  $("#docCam").onclick = () => pickDocImages(true);
  $("#docGal").onclick = () => pickDocImages(false);
  draw();
}
/* After saving: images removed in the form go for good. After cancelling: newly added ones go. */
function docsSaved(view){ docDel(view.removedDocs || []); view.addedDocs = []; view.removedDocs = []; }
function docsCancelled(view){ docDel(view.addedDocs || []); view.addedDocs = []; }

/* Read-only thumbnails on the case details page. */
function docsShow(e, box){
  const ids = Array.isArray(e.docs) ? e.docs : [];
  if (!ids.length){ box.innerHTML = ""; return; }
  box.innerHTML = `<div class="small muted" style="margin-top:10px">📎 Documents (${ids.length})</div><div class="thumbs">${ids.map(id => thumbHTML(id, false)).join("")}</div>`;
  fillThumbs(box);
  box.querySelectorAll(".thumb img").forEach(img => img.onclick = () => openDocViewer(ids, img.parentElement.dataset.doc));
}

/* Backups: every case's images as {id: dataUrl}. */
async function docsForBackup(list){
  const out = {};
  for (const e of list) for (const id of (e.docs || [])){ const d = await docGet(id); if (d) out[id] = d; }
  return out;
}
async function docsRestore(map){
  if (!map) return 0;
  let n = 0;
  for (const [id, d] of Object.entries(map)){ if (!(await docGet(id))){ await docPut(id, d); n++; } }
  return n;
}
