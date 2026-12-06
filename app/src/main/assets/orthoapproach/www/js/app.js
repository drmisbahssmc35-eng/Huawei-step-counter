/* =========================================================
   অর্থো অ্যাপ্রোচ গুরু — main app
   Offline, single-page app. সব ডেটা ফোনেই (localStorage) থাকে।
   ========================================================= */
(function () {
"use strict";

const L = window.LESSONS;
const LMAP = Object.fromEntries(L.map(l => [l.id, l]));
const CATS = {
  ind:   "Indication",
  pos:   "Position",
  lm:    "Landmark ও Incision",
  plane: "Internervous plane",
  risk:  "Structures at risk",
  tech:  "Dissection ও Technique"
};
const CAT_KEYS = Object.keys(CATS);
const REGIONS = {
  shoulder: "Shoulder", arm: "Arm (Humerus)", elbow: "Elbow", forearm: "Forearm",
  wrist: "Wrist", hip: "Hip", thigh: "Thigh (Femur)", knee: "Knee", leg: "Leg (Tibia)", ankle: "Ankle"
};
const LEVEL_NAMES = ["", "Basic", "Intermediate", "Advanced"];
const QUOTES = [
  "প্রতিদিন ৩০ মিনিট — এক বছরে আপনি হবেন সেই সার্জন, যাকে সবাই approach জিজ্ঞেস করে।",
  "ভালো সার্জন জানেন কোথায় কাটবেন; মাস্টার সার্জন জানেন কোথায় কাটবেন না।",
  "Anatomy কখনো বদলায় না — একবার পাকা করে শিখলে সারাজীবনের সম্পদ।",
  "ভুল উত্তর লজ্জার নয় — এটা আপনার মস্তিষ্ককে বলে দেয় কোথায় শক্ত করতে হবে।",
  "আজকের ছোট্ট একটা লেসন, কালকের OT-তে বড় আত্মবিশ্বাস।",
  "Internervous plane বুঝলে, অর্ধেক approach আপনি এমনিতেই বুঝে যাবেন।",
  "ধারাবাহিকতাই প্রতিভাকে হারায়। আপনার স্ট্রিক ভাঙবেন না! 🔥",
  "প্রতিটা nerve যা আপনি বাঁচান, তা একজন রোগীর সারাজীবনের হাত-পা।",
  "Hoppenfeld একদিনে কেউ শেষ করেনি — এক পাতা করে এগোন।",
  "আজ নিজেকে গতকালের চেয়ে ১% ভালো করুন — ৩০ দিনে বিশাল পার্থক্য।"
];
const BADGES = [
  { id: "placement", e: "🧭", n: "নিজেকে চিনলাম", d: "লেভেল টেস্ট সম্পন্ন" },
  { id: "first", e: "👣", n: "প্রথম পদক্ষেপ", d: "প্রথম লেসন শেষ" },
  { id: "perfect", e: "💯", n: "নিখুঁত", d: "কোনো অ্যাসেসমেন্টে ১০০%" },
  { id: "streak3", e: "🔥", n: "৩ দিনের আগুন", d: "৩ দিনের স্ট্রিক" },
  { id: "streak7", e: "⚡", n: "সপ্তাহের যোদ্ধা", d: "৭ দিনের স্ট্রিক" },
  { id: "streak30", e: "👑", n: "অদম্য", d: "৩০ দিনের স্ট্রিক" },
  { id: "five", e: "📘", n: "৫ Approach", d: "৫টি লেসনে ৮০%+" },
  { id: "ten", e: "📚", n: "১০ Approach", d: "১০টি লেসনে ৮০%+" },
  { id: "upper", e: "💪", n: "Upper limb Master", d: "সব Upper limb লেসনে ৮০%+" },
  { id: "lower", e: "🦵", n: "Lower limb Master", d: "সব Lower limb লেসনে ৮০%+" },
  { id: "reviewer", e: "🧠", n: "স্মৃতির যোদ্ধা", d: "৫টি রিভিউ সেশন" },
  { id: "final", e: "🏆", n: "চূড়ান্ত বিজয়ী", d: "ফাইনাল পরীক্ষায় ৮০%+" }
];
const UPPER = ["shoulder", "arm", "elbow", "forearm", "wrist"];

/* ---------------- utilities ---------------- */
const $ = s => document.querySelector(s);
const bn = n => String(n).replace(/\d/g, d => "০১২৩৪৫৬৭৮৯"[d]);
const pct = (a, b) => b ? Math.round(a * 100 / b) : 0;
const esc = s => String(s).replace(/[&<>"]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c]));
const shuffle = a => { a = a.slice(); for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
const todayStr = (d = new Date()) => { const z = new Date(d.getTime() - d.getTimezoneOffset() * 60000); return z.toISOString().slice(0, 10); };
const addDays = (s, n) => { const d = new Date(s + "T00:00:00"); d.setDate(d.getDate() + n); return todayStr(d); };
const daysBetween = (a, b) => Math.round((new Date(b + "T00:00:00") - new Date(a + "T00:00:00")) / 86400000);
const fmtDate = s => { const d = new Date(s); return bn(d.getDate()) + "/" + bn(d.getMonth() + 1); };
const qid = (lid, i) => lid + "#" + i;
const getQ = id => { const [lid, i] = id.split("#"); const r = LMAP[lid] && LMAP[lid].quiz[+i]; if (!r) return null; return { id, lid, q: r[0], opts: r[1], a: r[2], cat: r[3], d: r[4], ex: r[5] }; };
const ALL_Q = L.flatMap(l => l.quiz.map((_, i) => qid(l.id, i)));
const Cap = () => (window.Capacitor && window.Capacitor.Plugins) || {};

/* ---------------- state ---------------- */
const KEY = "oag_state_v1";
const defaultState = () => ({
  name: "", startDate: null, placement: null, attempts: [], qstats: {}, lessonsRead: {},
  xp: 0, streak: { count: 0, last: null }, badges: [], planDone: {}, activity: {},
  reminder: { on: false, time: "20:00" }, finalReview: null
});
let S;
try { S = Object.assign(defaultState(), JSON.parse(localStorage.getItem(KEY) || "{}")); } catch (e) { S = defaultState(); }
/* content v2: প্রশ্নের index বদলেছে — পুরনো spaced-review stats রিসেট (স্কোর, ব্যাজ, XP থাকবে) */
if (S.dataVersion !== 2) { S.qstats = {}; S.dataVersion = 2; }
const save = () => { try { localStorage.setItem(KEY, JSON.stringify(S)); } catch (e) {} updateChips(); };

function touchStreak() {
  const t = todayStr();
  if (S.streak.last === t) return;
  if (S.streak.last && daysBetween(S.streak.last, t) === 1) S.streak.count++;
  else S.streak.count = 1;
  S.streak.last = t;
  if (S.streak.count >= 3) unlock("streak3");
  if (S.streak.count >= 7) unlock("streak7");
  if (S.streak.count >= 30) unlock("streak30");
}
function addXP(n) {
  S.xp += n; const t = todayStr(); S.activity[t] = (S.activity[t] || 0) + n; touchStreak(); save();
}
function unlock(id) {
  if (S.badges.includes(id)) return;
  S.badges.push(id); const b = BADGES.find(x => x.id === id);
  setTimeout(() => { toast(`${b.e} নতুন ব্যাজ: ${b.n}!`); confetti(); }, 600);
}
function updateChips() {
  $("#streakChip").textContent = "🔥 " + bn(S.streak.last && daysBetween(S.streak.last, todayStr()) <= 1 ? S.streak.count : 0);
  $("#xpChip").textContent = "⭐ " + bn(S.xp);
}

/* ---------------- analytics ---------------- */
function bestScore(lid) {
  const a = S.attempts.filter(x => x.type === "lesson" && x.ref === lid);
  return a.length ? Math.max(...a.map(x => pct(x.score, x.total))) : null;
}
function catStats() {
  const c = {}; CAT_KEYS.forEach(k => c[k] = [0, 0]);
  S.attempts.forEach(a => Object.entries(a.cats || {}).forEach(([k, v]) => { c[k][0] += v[0]; c[k][1] += v[1]; }));
  return c;
}
function lessonCatStats(lid) {
  const c = {};
  S.attempts.filter(a => a.type === "lesson" && a.ref === lid).forEach(a => Object.entries(a.cats).forEach(([k, v]) => { c[k] = c[k] || [0, 0]; c[k][0] += v[0]; c[k][1] += v[1]; }));
  return c;
}
function skillIndex() { return Math.round(L.reduce((s, l) => s + (bestScore(l.id) || 0), 0) / L.length); }
function levelFromIndex(ix) {
  if (ix >= 88) return { n: "Master", e: "👑", k: 5 };
  if (ix >= 70) return { n: "Highly Efficient", e: "🚀", k: 4 };
  if (ix >= 45) return { n: "Advanced", e: "🎯", k: 3 };
  if (ix >= 20) return { n: "Intermediate", e: "📗", k: 2 };
  return { n: "Basic", e: "🌱", k: 1 };
}
function currentLevel() {
  const ix = skillIndex();
  if (ix === 0 && S.placement) return { n: S.placement.level, e: "🧭", k: 0, ix };
  return Object.assign(levelFromIndex(ix), { ix });
}
function strengthsWeaknesses(c) {
  const arr = CAT_KEYS.map(k => ({ k, n: CATS[k], c: c[k] ? c[k][0] : 0, t: c[k] ? c[k][1] : 0 })).map(x => Object.assign(x, { p: pct(x.c, x.t) }));
  const seen = arr.filter(x => x.t > 0);
  const strong = seen.filter(x => x.p >= 70).sort((a, b) => b.p - a.p);
  const weak = seen.filter(x => x.p < 70).sort((a, b) => a.p - b.p);
  return { arr, strong, weak };
}
function dueReviews() {
  const t = todayStr();
  return Object.entries(S.qstats).filter(([k, v]) => v.wrong > 0 && v.due && v.due <= t && getQ(k)).map(([k]) => k);
}

/* ---------------- 30-day plan ---------------- */
const PLAN = (() => {
  const p = []; let li = 0;
  const lessonDay = () => ({ kind: "lesson", lid: L[li++].id });
  for (let d = 1; d <= 30; d++) {
    if (d === 7 || d === 14 || d === 21) p.push({ kind: "review", t: `সপ্তাহ ${bn(d / 7)} রিভিউ` });
    else if (d === 30) p.push({ kind: "final", t: "চূড়ান্ত পরীক্ষা ও ৩০ দিনের রিভিউ" });
    else if (d === 29) p.push({ kind: "mock", t: "Mock test — সব approach mixed" });
    else if (li < L.length) p.push(lessonDay());
    else p.push({ kind: d % 2 ? "weak" : "mixed", t: d % 2 ? "দুর্বল জায়গা টার্গেট প্র্যাকটিস" : "শেষ ৫ দিনের কুইজ + মিসটেক রিভিউ" });
  }
  return p;
})();
const WEEK_GOALS = [
  "সপ্তাহ ১ — Shoulder, Humerus ও Elbow: Internervous plane-এর ধারণা পাকা করা",
  "সপ্তাহ ২ — Forearm, Wrist ও Hip: PIN ও Sciatic nerve রক্ষা শেখা",
  "সপ্তাহ ৩ — Hip, Femur, Knee ও Tibia: বড় joint-এর approach আত্মবিশ্বাসের সাথে বলা",
  "সপ্তাহ ৪ — Ankle + সমন্বিত রিভিউ: দুর্বলতা দূর করে চূড়ান্ত পরীক্ষা"
];
function planDay() { if (!S.startDate) return 1; return Math.min(30, Math.max(1, daysBetween(S.startDate, todayStr()) + 1)); }
function planLabel(p) { return p.kind === "lesson" ? LMAP[p.lid].bn : p.t; }

/* ---------------- native helpers ---------------- */
function openUrl(url) {
  const B = Cap().Browser;
  if (B && B.open) B.open({ url }).catch(() => window.open(url, "_blank"));
  else window.open(url, "_blank");
}
/* YouTube: Custom Tab-এ YouTube ঠিকমতো চলে না, তাই Android intent দিয়ে সরাসরি YouTube app (না থাকলে browser) খুলি */
function openExternal(url) {
  const A = Cap().AppLauncher;
  if (A && A.openUrl) A.openUrl({ url }).then(r => { if (r && r.completed === false) openUrl(url); }).catch(() => openUrl(url));
  else window.open(url, "_blank");
}
const imgUrl = q => "https://www.google.com/search?tbm=isch&q=" + encodeURIComponent(q);
const ytUrl = q => "https://www.youtube.com/results?search_query=" + encodeURIComponent(q);
let speaking = false;
function speak(text) {
  stopSpeak();
  const T = Cap().TextToSpeech;
  speaking = true;
  if (T && T.speak) {
    T.speak({ text, lang: "bn-BD", rate: 0.9, pitch: 1.0, volume: 1.0, category: "ambient" })
      .catch(() => T.speak({ text, lang: "bn-IN", rate: 0.9 }).catch(() => toast("বাংলা ভয়েস পাওয়া যায়নি — Settings › Text-to-speech-এ Google বাংলা ভয়েস ইনস্টল করুন।")))
      .finally(() => speaking = false);
  } else if ("speechSynthesis" in window) {
    const u = new SpeechSynthesisUtterance(text); u.lang = "bn-BD"; u.rate = 0.9;
    const v = speechSynthesis.getVoices().find(v => /^bn/i.test(v.lang)); if (v) u.voice = v;
    u.onend = () => speaking = false; speechSynthesis.speak(u);
  } else toast("এই ডিভাইসে অডিও সাপোর্ট নেই");
}
function stopSpeak() {
  speaking = false;
  const T = Cap().TextToSpeech; if (T && T.stop) T.stop().catch(() => {});
  if ("speechSynthesis" in window) speechSynthesis.cancel();
}
async function scheduleReminder() {
  const N = Cap().LocalNotifications; if (!N) return;
  try {
    await N.cancel({ notifications: [{ id: 101 }] });
    if (!S.reminder.on) return;
    const perm = await N.requestPermissions();
    if (perm.display !== "granted") { toast("নোটিফিকেশন অনুমতি দেওয়া হয়নি"); return; }
    const [h, m] = S.reminder.time.split(":").map(Number);
    await N.schedule({ notifications: [{
      id: 101, title: "অর্থো অ্যাপ্রোচ গুরু 🦴", body: "আজকের ৩০ মিনিটের লেসন অপেক্ষা করছে! স্ট্রিক ধরে রাখুন 🔥",
      schedule: { on: { hour: h, minute: m }, allowWhileIdle: true }
    }] });
    toast("প্রতিদিন " + bn(S.reminder.time) + "-এ রিমাইন্ডার সেট হয়েছে");
  } catch (e) { toast("রিমাইন্ডার সেট করা যায়নি"); }
}

/* ---------------- UI helpers ---------------- */
let toastT;
function toast(msg) { const t = $("#toast"); t.textContent = msg; t.classList.remove("hidden"); clearTimeout(toastT); toastT = setTimeout(() => t.classList.add("hidden"), 2800); }
function modal(html) { $("#modalCard").innerHTML = html; $("#modal").classList.remove("hidden"); }
function closeModal() { $("#modal").classList.add("hidden"); }
$("#modal").addEventListener("click", e => { if (e.target.id === "modal" || e.target.closest("[data-close]")) closeModal(); });

function confetti() {
  const c = $("#confetti"), x = c.getContext("2d"); c.width = innerWidth; c.height = innerHeight;
  const cols = ["#2dd4bf", "#60a5fa", "#fbbf24", "#f87171", "#a78bfa", "#34d399"];
  const ps = Array.from({ length: 140 }, () => ({ x: Math.random() * c.width, y: -20 - Math.random() * c.height * .5, r: 4 + Math.random() * 5, c: cols[Math.random() * 6 | 0], vy: 2 + Math.random() * 4, vx: -2 + Math.random() * 4, a: Math.random() * 6 }));
  let f = 0; (function tick() { x.clearRect(0, 0, c.width, c.height); ps.forEach(p => { p.y += p.vy; p.x += p.vx; p.a += .1; x.fillStyle = p.c; x.save(); x.translate(p.x, p.y); x.rotate(p.a); x.fillRect(-p.r, -p.r / 2, p.r * 2, p.r); x.restore(); }); if (++f < 160) requestAnimationFrame(tick); else x.clearRect(0, 0, c.width, c.height); })();
}
function ring(p, label, color) { return `<div class="ring" style="--p:${p || 0};--c:${color || (p >= 80 ? "var(--good)" : p >= 50 ? "var(--gold)" : "var(--accent)")}"><i>${label}</i></div>`; }
const charts = [];
function killCharts() { while (charts.length) charts.pop().destroy(); }

/* ---------------- router ---------------- */
let stack = [];
function setTop(title, back) { $("#topTitle").textContent = title; $("#backBtn").classList.toggle("hidden", !back); }
function render(html) { killCharts(); const v = $("#view"); v.innerHTML = `<div class="fade-in">${html}</div>`; window.scrollTo(0, 0); }
function go(tab) {
  stopSpeak(); stack = [];
  document.querySelectorAll("#tabbar button").forEach(b => b.classList.toggle("active", b.dataset.tab === tab));
  ({ home: viewHome, lessons: viewLessons, plan: viewPlan, practice: viewPractice, progress: viewProgress })[tab]();
}
function push(fn) { stack.push(fn); fn(); }
$("#backBtn").addEventListener("click", () => {
  stopSpeak();
  if (quizActive && !confirm("কুইজ বন্ধ করবেন? এই কুইজের ফলাফল সেভ হবে না।")) return;
  quizActive = false; stack.pop();
  const prev = stack.pop(); if (prev) push(prev); else go(document.querySelector("#tabbar .active").dataset.tab);
});
document.querySelectorAll("#tabbar button").forEach(b => b.addEventListener("click", () => {
  if (quizActive && !confirm("কুইজ বন্ধ করবেন? এই কুইজের ফলাফল সেভ হবে না।")) return;
  quizActive = false; go(b.dataset.tab);
}));
document.addEventListener("backbutton", () => $("#backBtn").click());
const App = Cap().App; if (App && App.addListener) App.addListener("backButton", () => { if (!$("#modal").classList.contains("hidden")) closeModal(); else if (stack.length) $("#backBtn").click(); else if (App.exitApp) App.exitApp(); });

/* delegate clicks via data-act */
const ACTS = {};
document.addEventListener("click", e => {
  const el = e.target.closest("[data-act]"); if (!el) return;
  const fn = ACTS[el.dataset.act]; if (fn) fn(el.dataset.arg, el);
});

/* =========================================================
   VIEWS
   ========================================================= */
function viewOnboarding() {
  setTop("স্বাগতম", false); $("#tabbar").classList.add("hidden");
  render(`
  <div class="card hero center">
    <div style="font-size:54px">🦴</div>
    <h1>অর্থো অ্যাপ্রোচ গুরু</h1>
    <p class="muted">Orthopaedic surgical approach — ধাপে ধাপে, সহজ বাংলায়। বেসিক থেকে মাস্টার লেভেল।</p>
  </div>
  <div class="card">
    <h3>কীভাবে কাজ করে</h3>
    <ol class="small" style="padding-left:20px;margin:0">
      <li><b>লেভেল টেস্ট:</b> ১০টি প্রশ্ন — সহজ থেকে কঠিন, আপনার উত্তর অনুযায়ী।</li>
      <li><b>৩০ দিনের প্ল্যান:</b> প্রতিদিন একটা ছোট লক্ষ্য, ৭/১৪/২১ দিনে রিভিউ, ৩০ দিনে ফাইনাল।</li>
      <li><b>প্রশ্নে প্রশ্নে লেসন:</b> প্রতিটা ধাপের পর প্রশ্ন; ভুল হলে অন্যভাবে বুঝিয়ে দেবে।</li>
      <li><b>অ্যাসেসমেন্ট ও চার্ট:</b> প্রতিটা লেসনের স্কোর, শক্তি-দুর্বলতা, অগ্রগতির সুন্দর চার্ট।</li>
      <li><b>স্পেসড রিভিউ:</b> যা ভুল করবেন, ১-৩-৭ দিন পর আবার জিজ্ঞেস করবে।</li>
    </ol>
  </div>
  <div class="card">
    <label class="small muted">আপনার নাম (যেমন: ডা. রহমান)</label>
    <input type="text" id="nameIn" placeholder="আপনার নাম" maxlength="40">
    <button class="btn block mt" data-act="startOnboard">শুরু করি — লেভেল টেস্ট দিন 🚀</button>
    <p class="disclaimer">⚠️ এই অ্যাপ শিক্ষামূলক। গুরুত্বপূর্ণ সিদ্ধান্তের আগে স্ট্যান্ডার্ড টেক্সটবুক (Hoppenfeld, Campbell's) ও সিনিয়র সার্জনের পরামর্শ নিন।</p>
  </div>`);
}
ACTS.startOnboard = () => {
  S.name = ($("#nameIn").value || "").trim() || "ডাক্তার"; S.startDate = todayStr(); save();
  $("#tabbar").classList.remove("hidden"); startPlacement();
};

function viewHome() {
  setTop("অর্থো অ্যাপ্রোচ গুরু", false);
  const lv = currentLevel(), day = planDay(), p = PLAN[day - 1], due = dueReviews().length;
  const mastered = L.filter(l => (bestScore(l.id) || 0) >= 80).length;
  const q = QUOTES[(new Date().getDate() + S.xp) % QUOTES.length];
  const hour = new Date().getHours();
  const greet = hour < 12 ? "শুভ সকাল" : hour < 17 ? "শুভ অপরাহ্ন" : "শুভ সন্ধ্যা";
  const todayDone = S.planDone[day];
  render(`
  <div class="card hero">
    <div class="row"><div class="grow">
      <div class="muted small">${greet},</div>
      <h2 style="margin:0">${esc(S.name)} 👋</h2>
      <div class="mt"><span class="level-pill">${lv.e} লেভেল: ${lv.n}</span></div>
    </div>${ring(lv.ix || 0, bn(lv.ix || 0) + "%", "#fde68a")}</div>
    <div class="small muted mt">দক্ষতা সূচক (Skill Index) — সব approachের সেরা স্কোরের গড়</div>
  </div>

  <div class="card tap" data-act="openPlanDay" data-arg="${day}">
    <div class="row"><div class="grow">
      <div class="small muted">আজকের কাজ — দিন ${bn(day)}/৩০</div>
      <h3 style="margin:4px 0">${todayDone ? "✅ " : ""}${esc(planLabel(p))}</h3>
      <div class="small muted">${p.kind === "lesson" ? "ধাপে ধাপে শিখুন → তারপর অ্যাসেসমেন্ট" : "আজ রিভিউ/পরীক্ষার দিন"}</div>
    </div><button class="btn sm">${todayDone ? "আবার" : "শুরু"} ›</button></div>
    <div class="progress mt"><div style="width:${pct(Object.keys(S.planDone).length, 30)}%"></div></div>
    <div class="small muted mt">${bn(Object.keys(S.planDone).length)}/৩০ দিন সম্পন্ন</div>
  </div>

  <div class="stats mb">
    <div class="stat"><b>${bn(mastered)}/${bn(L.length)}</b><span>approach Mastered</span></div>
    <div class="stat"><b>${bn(S.streak.count)}</b><span>দিনের স্ট্রিক 🔥</span></div>
    <div class="stat"><b>${bn(S.attempts.length)}</b><span>অ্যাসেসমেন্ট</span></div>
  </div>

  ${due ? `<div class="card tap" data-act="startReview"><div class="row"><div style="font-size:30px">🧠</div><div class="grow"><h3 style="margin:0">${bn(due)}টি প্রশ্ন রিভিউর জন্য অপেক্ষায়</h3><div class="small muted">আগে ভুল করা প্রশ্ন — এখন আবার চেষ্টা করলে মনে থাকবে</div></div><span>›</span></div></div>` : ""}

  <div class="card"><div class="small muted">আজকের অনুপ্রেরণা ✨</div><p class="quote" style="margin:6px 0 0">“${q}”</p></div>

  ${!S.placement ? `<button class="btn blue block" data-act="placement">🧭 লেভেল টেস্ট দিন</button>` : ""}
  `);
}
ACTS.openPlanDay = d => openPlanDay(+d);
ACTS.placement = () => startPlacement();
ACTS.startReview = () => startReviewQuiz();

function openPlanDay(d) {
  const p = PLAN[d - 1];
  if (p.kind === "lesson") return push(() => viewLessonIntro(p.lid, d));
  if (p.kind === "review") return startWeekReview(d);
  if (p.kind === "final") return startFinal(d);
  if (p.kind === "mock") return startMixed(25, "মক টেস্ট", d, ALL_Q);
  if (p.kind === "weak") return startWeakDrill(d);
  return startLastDaysQuiz(d);
}

/* ---------------- Lessons list ---------------- */
function viewLessons() {
  setTop("লেসন সমূহ", false);
  let html = `<p class="muted small">মোট ${bn(L.length)}টি approach। লেভেল: <span class="badge lv1">Basic</span> <span class="badge lv2">Intermediate</span> <span class="badge lv3">Advanced</span></p>`;
  Object.keys(REGIONS).forEach(r => {
    const ls = L.filter(l => l.region === r); if (!ls.length) return;
    html += `<div class="region-title">${REGIONS[r]}</div>`;
    ls.forEach(l => {
      const b = bestScore(l.id); const read = S.lessonsRead[l.id];
      html += `<div class="card tap lesson-item" data-act="lesson" data-arg="${l.id}">
        ${ring(b || 0, b === null ? (read ? "📖" : "—") : bn(b) + "%")}
        <div class="grow"><b>${l.bn}</b><div class="small muted">${l.en}</div>
        <span class="badge lv${l.level}">${LEVEL_NAMES[l.level]}</span></div><span>›</span></div>`;
    });
  });
  render(html);
}
ACTS.lesson = id => push(() => viewLessonIntro(id));

function viewLessonIntro(id, planD) {
  const l = LMAP[id], b = bestScore(id), cs = lessonCatStats(id);
  setTop(l.bn, true);
  const weakHere = Object.entries(cs).filter(([, v]) => pct(v[0], v[1]) < 70).map(([k]) => CATS[k]);
  render(`
  <div class="card hero">
    <span class="badge lv${l.level}" style="background:rgba(0,0,0,.25)">${LEVEL_NAMES[l.level]}</span>
    <h2 class="mt">${l.bn}</h2><div class="muted small">${l.en}</div>
    <p class="mt" style="margin-bottom:0">${l.summary}</p>
  </div>
  <div class="card">
    <div class="row"><div class="grow"><b>আপনার সেরা স্কোর</b><div class="small muted">${b === null ? "এখনো অ্যাসেসমেন্ট দেননি" : "চেষ্টা: " + bn(S.attempts.filter(a => a.type === "lesson" && a.ref === id).length) + " বার"}</div></div>${ring(b || 0, b === null ? "—" : bn(b) + "%")}</div>
    ${weakHere.length ? `<div class="small mt tag-bad">⚠️ এই লেসনে দুর্বলতা: ${weakHere.join(", ")}</div>` : ""}
  </div>
  <div class="card">
    <h3>📷 ছবি ও 🎬 ভিডিও</h3>
    <p class="small muted">পুরো approach-এর ছবি ও ভিডিও (ইন্টারনেট লাগবে)। লেসনের ভেতরে প্রতিটা পয়েন্টের জন্য আলাদা, নির্দিষ্ট ছবি-ভিডিও আছে।</p>
    <div class="media-row">
      <button class="btn sm secondary" data-act="img" data-arg="${esc(l.en + " anatomy")}">🖼️ Google ছবি</button>
      <button class="btn sm secondary" data-act="yt" data-arg="${esc(l.en + " surgical technique")}">▶️ YouTube ভিডিও</button>
    </div>
  </div>
  <div class="btn-row">
    <button class="btn" data-act="learn" data-arg="${id}|${planD || ""}">📖 ধাপে ধাপে শিখুন</button>
    <button class="btn blue" data-act="assess" data-arg="${id}|${planD || ""}">📝 অ্যাসেসমেন্ট</button>
  </div>`);
}
ACTS.img = q => openUrl(imgUrl(q));
ACTS.yt = q => openExternal(ytUrl(q));
ACTS.learn = a => { const [id, d] = a.split("|"); push(() => viewStep(id, 0, d ? +d : null)); };
ACTS.assess = a => { const [id, d] = a.split("|"); startLessonQuiz(id, d ? +d : null); };

/* ---------------- Lesson steps (taught by questions) ---------------- */
const STEP_META = [
  ["ind", "কখন ব্যবহার করবেন (Indications)", "ind"],
  ["pos", "রোগীর Position", "pos"],
  ["lm", "Landmarks — হাত দিয়ে কী খুঁজবেন", null],
  ["inc", "Skin incision", "lm"],
  ["plane", "Internervous plane — নিরাপদ রাস্তা", "plane"],
  ["sup", "Superficial dissection", null],
  ["deep", "Deep dissection", "tech"],
  ["risk", "⚠️ Structures at risk — কী বাঁচাবেন", "risk"],
  ["pearls", "💎 Master tips (Pearls)", null]
];
const strip = h => String(h).replace(/<[^>]+>/g, "");
function buildSteps(l) {
  const steps = [{ key: "intro", t: "পরিচিতি — এই approach কী?", pts: [[l.summary, l.en + " anatomy overview", l.analogy]], intro: true }];
  STEP_META.forEach(([k, t, check]) => steps.push({ key: k, t, pts: l.steps[k] || [], check }));
  steps.push({ key: "sum", t: "🏁 সারাংশ ও ৫ মিনিটের অনুশীলন", pts: [], sum: true });
  return steps;
}
function stepSay(s, l) { return s.sum ? summaryText(l) : s.pts.map(p => p[0]).join("। "); }
function summaryText(l) {
  const S1 = l.steps;
  const cut = x => strip(x).split(/[—(;]/)[0].trim();
  return `আজ আপনি শিখলেন ${l.bn}, যার প্রধান indication: ${cut(S1.ind[0][0])}। এর নিরাপদ রাস্তা (Internervous plane): ${cut(S1.plane[0][0])}। সবচেয়ে বেশি সাবধান থাকতে হবে ${cut(S1.risk[0][0])} নিয়ে।`;
}
function summaryHtml(l) {
  return `<div class="explain"><b>৩ বাক্যে সারাংশ:</b><p style="margin:6px 0 0">${summaryText(l)}</p></div>
  <h3 class="mt">✍️ ৫ মিনিটের অনুশীলন</h3>
  <ol style="padding-left:20px">
    <li>খাতা বন্ধ করে Skin থেকে Bone পর্যন্ত প্রতিটা layer ক্রমানুসারে লিখুন।</li>
    <li>সাদা কাগজে incision line ও দুই পাশের muscle (plane) এঁকে প্রতিটা muscle-এর nerve লিখুন।</li>
    <li>Structures at risk জোরে বলুন — কোথায় থাকে, কেন ক্ষতি হয়, কীভাবে বাঁচাবেন।</li>
  </ol>
  <p class="small muted">প্রস্তুত? এখন অ্যাসেসমেন্ট দিয়ে নিজেকে যাচাই করুন। ৮০%+ পেলে এই approach 'Mastered'।</p>`;
}
function pointsHtml(id, i, s) {
  const cls = s.key === "risk" ? "pt risk" : s.key === "plane" ? "pt plane" : "pt";
  return s.pts.map((p, j) => `
    <div class="${cls}">
      <div class="pt-text">${s.intro ? "" : `<span class="pt-dot">${bn(j + 1)}</span>`}${p[0]}</div>
      <div class="pt-btns">
        <button class="mini" data-act="img" data-arg="${esc(p[1])}">🖼️ ছবি</button>
        <button class="mini" data-act="yt" data-arg="${esc(p[1])}">▶️ ভিডিও</button>
        <button class="mini why" data-act="why" data-arg="${id}|${i}|${j}">🤔 বুঝিনি</button>
      </div>
    </div>`).join("");
}
function viewStep(id, i, planD) {
  const l = LMAP[id], steps = buildSteps(l), s = steps[i];
  setTop(l.bn, true);
  const last = i === steps.length - 1;
  render(`
  <div class="row small muted mb"><span class="grow">ধাপ ${bn(i + 1)} / ${bn(steps.length)}</span><span>${last ? "🏁" : ""}</span></div>
  <div class="progress mb"><div style="width:${pct(i + 1, steps.length)}%"></div></div>
  <div class="card">
    <div class="step-head"><div class="step-num">${bn(i + 1)}</div><h3 style="margin:0">${s.t}</h3></div>
    <div class="step-body">${s.sum ? summaryHtml(l) : pointsHtml(id, i, s)}</div>
    <div class="media-row">
      <button class="btn sm secondary" data-act="say" data-arg="${i}">🔊 শুনুন</button>
      <button class="btn sm secondary" data-act="stopSay">⏹️</button>
      ${s.sum ? "" : `<button class="btn sm secondary" data-act="whyStep" data-arg="${id}|${i}">🤔 পুরো ধাপটা বুঝিয়ে বলো</button>`}
    </div>
    ${s.sum || s.intro ? "" : `<p class="small muted" style="margin:8px 0 0">প্রতিটা পয়েন্টের নিচে তার নিজের ছবি, ভিডিও ও বিস্তারিত ব্যাখ্যা আছে।</p>`}
  </div>
  <div id="checkArea"></div>
  <div class="btn-row" id="navRow">
    ${i > 0 ? `<button class="btn secondary" data-act="step" data-arg="${id}|${i - 1}|${planD || ""}">‹ আগের</button>` : ""}
    ${last ? `<button class="btn blue" data-act="assess" data-arg="${id}|${planD || ""}">📝 অ্যাসেসমেন্ট শুরু</button>`
           : `<button class="btn" id="nextBtn" data-act="${s.check ? "check" : "step"}" data-arg="${id}|${i + 1}|${planD || ""}">${s.check ? "প্রশ্নের উত্তর দিন ›" : "পরের ধাপ ›"}</button>`}
  </div>`);
  ACTS.say = () => speak(strip(s.t) + "। " + strip(stepSay(s, l)));
  if (last && !S.lessonsRead[id]) { S.lessonsRead[id] = todayStr(); addXP(20); unlock("first"); }
}
ACTS.stopSay = () => stopSpeak();
ACTS.step = a => { stopSpeak(); const [id, i, d] = a.split("|"); stack.pop(); push(() => viewStep(id, +i, d ? +d : null)); };
function whyBlock(l, p, showAnalogy) {
  return `<div class="explain" style="font-size:16px"><b>${p[0]}</b></div>
    <h3>💡 বিস্তারিত ব্যাখ্যা</h3><div style="font-size:16px">${p[2]}</div>
    ${showAnalogy ? `<h3 class="mt">🧠 সহজ উদাহরণ</h3><div class="analogy">${l.analogy}</div>` : ""}
    <div class="media-row"><button class="btn sm secondary" data-act="img" data-arg="${esc(p[1])}">🖼️ এর ছবি</button><button class="btn sm secondary" data-act="yt" data-arg="${esc(p[1])}">▶️ এর ভিডিও</button><button class="btn sm secondary" data-act="sayWhy">🔊 শুনুন</button></div>`;
}
ACTS.why = a => {
  const [id, i, j] = a.split("|"); const l = LMAP[id]; const s = buildSteps(l)[+i]; const p = s.pts[+j];
  modal(`<div class="small muted">${s.t}</div><h2>🤔 ভালো করে বুঝি</h2>${whyBlock(l, p, s.key === "plane")}<button class="btn block mt" data-close>বুঝেছি ✓</button>`);
  ACTS.sayWhy = () => speak(strip(p[0]) + "। " + strip(p[2]));
};
ACTS.whyStep = a => {
  const [id, i] = a.split("|"); const l = LMAP[id]; const s = buildSteps(l)[+i];
  modal(`<h2>🤔 ${s.t}</h2><p class="small muted">এই ধাপের প্রতিটা পয়েন্ট — কেন, কী ক্ষতি হতে পারে, কীভাবে এড়াবেন</p>
    ${s.pts.map((p, j) => `<div class="card" style="margin-bottom:10px"><div class="row"><span class="pt-dot">${bn(j + 1)}</span><b class="grow">${p[0]}</b></div><p class="mt" style="margin-bottom:6px">${p[2]}</p>
      <div class="media-row"><button class="mini" data-act="img" data-arg="${esc(p[1])}">🖼️ ছবি</button><button class="mini" data-act="yt" data-arg="${esc(p[1])}">▶️ ভিডিও</button></div></div>`).join("")}
    ${s.key === "plane" || s.intro ? `<h3>🧠 সহজ উদাহরণ</h3><div class="analogy">${l.analogy}</div>` : ""}
    <button class="btn block mt" data-close>বুঝেছি ✓</button>`);
};
ACTS.check = a => {
  const [id, next, d] = a.split("|"); const l = LMAP[id];
  const steps = buildSteps(l); const st = steps[+next - 1]; const cat = st.check;
  const idxs = l.quiz.map((q, k) => k).filter(k => l.quiz[k][3] === cat);
  if (!idxs.length) return ACTS.step(a);
  const q = getQ(qid(id, idxs[Math.floor(Math.random() * idxs.length)]));
  let tries = 0;
  const area = $("#checkArea"); $("#navRow").classList.add("hidden");
  const draw = () => {
    const order = shuffle(q.opts.map((_, k) => k));
    area.innerHTML = `<div class="card fade-in"><div class="small muted">✋ যাচাই প্রশ্ন${tries ? " — আবার চেষ্টা করুন" : ""}</div><div class="q">${q.q}</div>
      ${order.map(k => `<button class="opt" data-k="${k}">${q.opts[k]}</button>`).join("")}<div id="cfb"></div></div>`;
    area.querySelectorAll(".opt").forEach(b => b.addEventListener("click", () => {
      const k = +b.dataset.k; area.querySelectorAll(".opt").forEach(x => x.disabled = true);
      if (k === q.a) {
        b.classList.add("correct"); addXP(5);
        $("#cfb").innerHTML = `<div class="feedback good">✅ চমৎকার! ${q.ex}</div><button class="btn block" id="goNext">পরের ধাপ ›</button>`;
        $("#goNext").onclick = () => ACTS.step(a);
      } else {
        b.classList.add("wrong"); tries++;
        if (tries < 2) {
          $("#cfb").innerHTML = `<div class="feedback bad">❌ হয়নি — চলুন এই ধাপটা অন্যভাবে ভাবি:</div>
            ${st.pts.map(p => `<div class="explain small"><b>${p[0]}</b><br>${p[2]}</div>`).join("")}
            ${cat === "plane" ? `<div class="analogy small">${l.analogy}</div>` : ""}
            <button class="btn block" id="retry">আবার চেষ্টা করি ↻</button>`;
          $("#retry").onclick = draw;
        } else {
          area.querySelector(`.opt[data-k="${q.a}"]`).classList.add("correct");
          $("#cfb").innerHTML = `<div class="feedback bad">সঠিক উত্তর: ${q.opts[q.a]}</div><div class="explain">${q.ex}</div><p class="small muted">চিন্তা নেই — এই প্রশ্ন অ্যাসেসমেন্টে আবার আসবে।</p><button class="btn block" id="goNext">পরের ধাপ ›</button>`;
          $("#goNext").onclick = () => ACTS.step(a);
        }
      }
      area.scrollIntoView({ behavior: "smooth", block: "start" });
    }));
  };
  draw(); area.scrollIntoView({ behavior: "smooth" });
};

/* =========================================================
   QUIZ ENGINE
   ========================================================= */
let quizActive = false;
function runQuiz(cfg) {
  // cfg: {title, ids:[], type, ref, planDay, adaptive(optional fn), onDone(optional)}
  quizActive = true;
  const res = []; let n = 0;
  const total = cfg.count || cfg.ids.length;
  stack.push(() => {}); // so back button works
  const next = () => {
    const id = cfg.adaptive ? cfg.adaptive(res) : cfg.ids[n];
    if (!id || n >= total) return finish();
    const q = getQ(id), order = shuffle(q.opts.map((_, k) => k));
    setTop(cfg.title, true);
    render(`
      <div class="row small muted mb"><span class="grow">প্রশ্ন ${bn(n + 1)} / ${bn(total)}</span><span class="badge">${CATS[q.cat]}</span></div>
      <div class="progress mb"><div style="width:${pct(n, total)}%"></div></div>
      <div class="card"><div class="small muted mb">${LMAP[q.lid].bn}</div><div class="q">${q.q}</div>
      ${order.map(k => `<button class="opt" data-k="${k}">${q.opts[k]}</button>`).join("")}
      <div id="fb"></div></div>`);
    document.querySelectorAll(".opt").forEach(b => b.addEventListener("click", () => {
      const k = +b.dataset.k, ok = k === q.a;
      document.querySelectorAll(".opt").forEach(x => x.disabled = true);
      b.classList.add(ok ? "correct" : "wrong");
      if (!ok) document.querySelector(`.opt[data-k="${q.a}"]`).classList.add("correct");
      res.push({ id, ok, cat: q.cat, d: q.d }); n++;
      $("#fb").innerHTML = `<div class="feedback ${ok ? "good" : "bad"}">${ok ? "✅ সঠিক!" : "❌ ভুল — সঠিক: " + q.opts[q.a]}</div><div class="explain small">${q.ex}</div>
        <button class="btn block" id="qNext">${n >= total ? "ফলাফল দেখুন 📊" : "পরের প্রশ্ন ›"}</button>`;
      $("#qNext").onclick = next;
      $("#qNext").scrollIntoView({ behavior: "smooth", block: "center" });
    }));
  };
  const finish = () => {
    quizActive = false;
    const score = res.filter(r => r.ok).length, cats = {};
    res.forEach(r => { cats[r.cat] = cats[r.cat] || [0, 0]; cats[r.cat][1]++; if (r.ok) cats[r.cat][0]++; });
    // spaced repetition update
    const t = todayStr(), gaps = [1, 3, 7, 14, 30];
    res.forEach(r => {
      const st = S.qstats[r.id] || { seen: 0, wrong: 0, box: 0 };
      st.seen++;
      if (r.ok) { st.box = Math.min(4, (st.box || 0) + 1); st.due = addDays(t, gaps[st.box]); }
      else { st.wrong++; st.box = 0; st.due = addDays(t, 1); st.lastWrong = t; }
      S.qstats[r.id] = st;
    });
    const attempt = { type: cfg.type, ref: cfg.ref || null, date: new Date().toISOString(), score, total: res.length, cats };
    S.attempts.push(attempt);
    const p = pct(score, res.length);
    let xp = score * 10 + (p === 100 ? 50 : p >= 80 ? 25 : 0);
    if (cfg.planDay) S.planDone[cfg.planDay] = true;
    if (p === 100 && res.length >= 5) unlock("perfect");
    if (cfg.type === "review") { const nrev = S.attempts.filter(a => a.type === "review").length; if (nrev >= 5) unlock("reviewer"); }
    addXP(xp);
    checkMasteryBadges();
    const extra = cfg.onDone ? cfg.onDone(res, attempt) : null;
    save();
    viewResult(cfg, res, attempt, xp, extra);
  };
  next();
}
function checkMasteryBadges() {
  const m = L.filter(l => (bestScore(l.id) || 0) >= 80);
  if (m.length >= 5) unlock("five");
  if (m.length >= 10) unlock("ten");
  const up = L.filter(l => UPPER.includes(l.region)), lo = L.filter(l => !UPPER.includes(l.region));
  if (up.every(l => (bestScore(l.id) || 0) >= 80)) unlock("upper");
  if (lo.every(l => (bestScore(l.id) || 0) >= 80)) unlock("lower");
}
function motivation(p) {
  if (p === 100) return "অসাধারণ! আপনি এই অংশে সত্যিকারের মাস্টার। 👑";
  if (p >= 80) return "দারুণ! Masteryর খুব কাছে — ভুলগুলো একবার দেখে নিন। 🚀";
  if (p >= 60) return "ভালো অগ্রগতি! আরেকবার লেসনটা দেখলে ৮০% ছাড়িয়ে যাবেন। 💪";
  if (p >= 40) return "শুরুটা ঠিক আছে। ধাপে ধাপে লেসনটা আবার পড়ুন, ছবি-ভিডিও দেখুন। 🌱";
  return "চিন্তা নেই — প্রত্যেক মাস্টার একদিন বিগিনার ছিলেন। লেসনটা আবার শুরু করি! ❤️";
}
function viewResult(cfg, res, attempt, xp, extra) {
  const p = pct(attempt.score, attempt.total);
  if (p >= 80) confetti();
  const sw = strengthsWeaknesses(attempt.cats);
  const wrong = res.filter(r => !r.ok).map(r => getQ(r.id));
  setTop("ফলাফল", true);
  render(`
  <div class="card center hero">
    <div class="big-score" style="color:#fff;-webkit-text-fill-color:#fff">${bn(p)}%</div>
    <div class="mt">${bn(attempt.score)} / ${bn(attempt.total)} সঠিক • +${bn(xp)} XP</div>
    <p class="mt" style="margin-bottom:0">${motivation(p)}</p>
  </div>
  ${extra || ""}
  <div class="card chart-card"><h3>এই অ্যাসেসমেন্টে ক্যাটাগরি অনুযায়ী</h3><div class="chart-wrap"><canvas id="resChart"></canvas></div></div>
  <div class="sw mb">
    <div class="card"><h3 class="tag-good">💪 শক্তি</h3>${sw.strong.length ? `<ul class="list-plain small">${sw.strong.map(x => `<li>${x.n} — ${bn(x.p)}%</li>`).join("")}</ul>` : `<p class="small muted">আরো অনুশীলনে শক্তি তৈরি হবে</p>`}</div>
    <div class="card"><h3 class="tag-bad">🎯 উন্নতি দরকার</h3>${sw.weak.length ? `<ul class="list-plain small">${sw.weak.map(x => `<li>${x.n} — ${bn(x.p)}%</li>`).join("")}</ul>` : `<p class="small muted">কোনো দুর্বলতা নেই! 🎉</p>`}</div>
  </div>
  ${wrong.length ? `<div class="card"><h3>📌 ভুলগুলো — সহজ ভাষায় আবার</h3>${wrong.map(q => `<div class="explain small"><b>${q.q}</b><br>✅ ${q.opts[q.a]}<br><span class="muted">${q.ex}</span></div>`).join("")}<p class="small muted">এই প্রশ্নগুলো ১ দিন পর "অনুশীলন › মিসটেক রিভিউ"-তে আবার আসবে, ঠিক হলে ৩ দিন, তারপর ৭ দিন পর।</p></div>` : ""}
  <div class="btn-row">
    ${cfg.type === "lesson" ? `<button class="btn secondary" data-act="retryLesson" data-arg="${cfg.ref}">↻ আবার দিন</button>` : ""}
    <button class="btn" data-act="goTab" data-arg="progress">📈 অগ্রগতি দেখুন</button>
    <button class="btn blue" data-act="goTab" data-arg="home">🏠 হোম</button>
  </div>`);
  const ks = Object.keys(attempt.cats);
  charts.push(new Chart($("#resChart"), {
    type: "bar",
    data: { labels: ks.map(k => CATS[k]), datasets: [{ data: ks.map(k => pct(attempt.cats[k][0], attempt.cats[k][1])), backgroundColor: ks.map(k => pct(attempt.cats[k][0], attempt.cats[k][1]) >= 70 ? "#34d399" : "#f87171"), borderRadius: 8 }] },
    options: chartOpts({ indexAxis: "y", scales: { x: { min: 0, max: 100 } }, plugins: { legend: { display: false } } })
  }));
}
ACTS.goTab = t => go(t);
ACTS.retryLesson = id => startLessonQuiz(id);

function startLessonQuiz(id, planD) {
  const l = LMAP[id];
  runQuiz({ title: "অ্যাসেসমেন্ট: " + l.bn, ids: shuffle(l.quiz.map((_, i) => qid(id, i))), type: "lesson", ref: id, planDay: planD });
}

/* ---- placement test: adaptive, 10 questions ---- */
function startPlacement() {
  const used = new Set();
  const pools = { 1: [], 2: [], 3: [] };
  ALL_Q.forEach(id => pools[getQ(id).d].push(id));
  Object.keys(pools).forEach(k => pools[k] = shuffle(pools[k]));
  const usedLessons = new Set();
  runQuiz({
    title: "লেভেল টেস্ট", count: 10, type: "placement", ids: [],
    adaptive: res => {
      let d = 1; res.forEach(r => d = r.ok ? Math.min(3, d + 1) : Math.max(1, d - 1));
      const pick = pools[d].find(id => !used.has(id) && !usedLessons.has(id.split("#")[0])) || pools[d].find(id => !used.has(id));
      if (pick) { used.add(pick); usedLessons.add(pick.split("#")[0]); }
      return pick;
    },
    onDone: (res) => {
      const correct = res.filter(r => r.ok).length;
      const pts = res.reduce((s, r) => s + (r.ok ? r.d : 0), 0);
      let level, goal;
      if (correct <= 3) { level = "Basic (শুরুর স্তর)"; goal = "৩০ দিন শেষে আপনি প্রতিটা প্রধান approachের Internervous plane ও ঝুঁকিপূর্ণ nerve আত্মবিশ্বাসের সাথে বলতে পারবেন এবং ৬০–৭০% স্কোর করবেন।"; }
      else if (correct <= 6) { level = "Intermediate"; goal = "৩০ দিন শেষে আপনি সব ২০টি approachের ধাপ চামড়া থেকে হাড় পর্যন্ত গুছিয়ে বলতে পারবেন এবং ফাইনালে ৭৫–৮৫% পাবেন।"; }
      else if (correct <= 8) { level = "Advanced"; goal = "৩০ দিন শেষে আপনি হাইলি এফিসিয়েন্ট — ভাইভা ও OT-তে যেকোনো approachের পার্লস ও পিটফল ব্যাখ্যা করতে পারবেন, ফাইনালে ৮৫%+।"; }
      else { level = "Highly Efficient"; goal = "৩০ দিন শেষে মাস্টার লেভেল — সব লেসনে ৯০%+ এবং অন্যকে শেখানোর মতো দক্ষতা।"; }
      const c = {}; res.forEach(r => { c[r.cat] = c[r.cat] || [0, 0]; c[r.cat][1]++; if (r.ok) c[r.cat][0]++; });
      const ranked = CAT_KEYS.map(k => ({ k, p: c[k] ? pct(c[k][0], c[k][1]) : -1 }));
      const known = ranked.filter(x => x.p >= 50).sort((a, b) => b.p - a.p).slice(0, 3);
      const gaps = ranked.filter(x => x.p < 50).sort((a, b) => a.p - b.p).slice(0, 3);
      S.placement = { date: todayStr(), correct, pts, level, goal, known: known.map(x => x.k), gaps: gaps.map(x => x.k) };
      unlock("placement");
      return `<div class="card"><h3>🧭 আপনার লেভেল: ${level}</h3>
        <p class="small">১০টির মধ্যে ${bn(correct)}টি সঠিক (কঠিনতা-ওজনসহ পয়েন্ট ${bn(pts)})।</p>
        <h3 class="tag-good">✅ যা ভালো জানেন</h3><ul class="small">${known.length ? known.map(x => `<li>${CATS[x.k]}</li>`).join("") : "<li>এখনো স্পষ্ট শক্তি দেখা যায়নি — একদম শুরু থেকে শিখবো, সমস্যা নেই!</li>"}</ul>
        <h3 class="tag-bad">🎯 সবচেয়ে বড় ঘাটতি</h3><ul class="small">${gaps.length ? gaps.map(x => `<li>${CATS[x.k]}${x.p < 0 ? " (এখনো যাচাই হয়নি)" : ""}</li>`).join("") : "<li>উল্লেখযোগ্য ঘাটতি নেই!</li>"}</ul>
        <h3>🏁 ৩০ দিনের লক্ষ্য</h3><p class="small">${goal}</p>
        <button class="btn block" data-act="goTab" data-arg="plan">🗓️ আমার ৩০ দিনের প্ল্যান দেখুন</button></div>`;
    }
  });
}

/* ---- practice modes ---- */
function startReviewQuiz() {
  const due = shuffle(dueReviews()).slice(0, 10);
  if (!due.length) return toast("এখন কোনো রিভিউ বাকি নেই 🎉");
  runQuiz({ title: "মিসটেক রিভিউ", ids: due, type: "review" });
}
function startMixed(n, title, planD, pool) {
  runQuiz({ title, ids: shuffle(pool).slice(0, n), type: "mixed", planDay: planD });
}
function lessonsUpToDay(d) { return PLAN.slice(0, d).filter(p => p.kind === "lesson").map(p => p.lid); }
function startWeekReview(d) {
  const lids = lessonsUpToDay(d).slice(-6);
  if (!lids.length) return toast("রিভিউয়ের জন্য আগে লেসন শেষ করুন");
  const ids = lids.flatMap(lid => shuffle(LMAP[lid].quiz.map((_, i) => qid(lid, i))).slice(0, 2));
  runQuiz({ title: `সপ্তাহ ${bn(d / 7)} রিভিউ`, ids: shuffle(ids), type: "review", planDay: d });
}
function startLastDaysQuiz(d) {
  const studied = [...new Set(S.attempts.filter(a => a.type === "lesson").slice(-5).map(a => a.ref))];
  const lids = studied.length ? studied : lessonsUpToDay(d || planDay()).slice(-5);
  if (!lids.length) return toast("আগে কিছু লেসন শেষ করুন");
  const ids = shuffle(lids.flatMap(lid => LMAP[lid].quiz.map((_, i) => qid(lid, i)))).slice(0, 8);
  runQuiz({ title: "শেষ ৫ দিনের কুইজ", ids, type: "mixed", planDay: d });
}
function startWeakDrill(d) {
  const sw = strengthsWeaknesses(catStats());
  const cat = sw.weak.length ? sw.weak[0].k : "risk";
  const ids = shuffle(ALL_Q.filter(id => getQ(id).cat === cat)).slice(0, 10);
  toast("টার্গেট: " + CATS[cat]);
  runQuiz({ title: "দুর্বলতা ড্রিল: " + CATS[cat], ids, type: "drill", planDay: d });
}
function startFinal(d) {
  const ids = shuffle(L.map(l => qid(l.id, Math.floor(Math.random() * l.quiz.length))).concat(shuffle(ALL_Q).slice(0, 15)));
  const uniq = [...new Set(ids)].slice(0, 30);
  runQuiz({ title: "চূড়ান্ত পরীক্ষা", ids: uniq, type: "final", planDay: d, onDone: (res, att) => {
    const p = pct(att.score, att.total); if (p >= 80) unlock("final");
    S.finalReview = { date: todayStr(), p };
    return `<div class="card"><button class="btn gold block" data-act="day30">🏆 ৩০ দিনের সম্পূর্ণ রিভিউ ও পরবর্তী প্ল্যান দেখুন</button></div>`;
  } });
}

/* ---------------- Plan view ---------------- */
function viewPlan() {
  setTop("৩০ দিনের প্ল্যান", false);
  const today = planDay();
  let html = `<div class="card"><div class="row"><div class="grow"><b>শুরু: ${S.startDate ? fmtDate(S.startDate) : "—"}</b><div class="small muted">প্রতিদিন ৩০ মিনিট • শুধু ফ্রি রিসোর্স</div></div>${ring(pct(Object.keys(S.planDone).length, 30), bn(Object.keys(S.planDone).length) + "/৩০")}</div></div>
  <div class="card small"><b>ফ্রি রিসোর্স গাইড:</b><ul style="padding-left:18px;margin:6px 0 0">
   <li>সপ্তাহ ১–২: YouTube-এ "AO Surgery Reference" ও "OrthoBullets" ভিডিও</li>
   <li>সপ্তাহ ৩: AO Surgery Reference (surgeryreference.aofoundation.org) — ফ্রি, ধাপে ধাপে approach</li>
   <li>সপ্তাহ ৪: Orthobullets টপিক ও Radiopaedia anatomy (ফ্রি অংশ)</li></ul>
   <div class="media-row"><button class="btn sm secondary" data-act="url" data-arg="https://surgeryreference.aofoundation.org/">🌐 AO Surgery Reference</button><button class="btn sm secondary" data-act="url" data-arg="https://www.orthobullets.com/">🌐 Orthobullets</button></div></div>`;
  PLAN.forEach((p, i) => {
    const d = i + 1;
    if ((d - 1) % 7 === 0 && d <= 28) html += `<div class="week-title">🎯 ${WEEK_GOALS[(d - 1) / 7]}</div>`;
    const done = S.planDone[d];
    const cls = ["day", d === today ? "today" : "", done ? "done" : "", p.kind !== "lesson" ? "review" : ""].join(" ");
    const how = p.kind === "lesson" ? "কাজ: ধাপে ধাপে শিখুন + অ্যাসেসমেন্ট • সফলতা: ৮০%+ স্কোর"
      : p.kind === "review" ? "কাজ: এই সপ্তাহের সব approach মিক্সড কুইজ • সফলতা: ৭০%+"
      : p.kind === "final" ? "কাজ: ৩০ প্রশ্নের পরীক্ষা + পূর্ণ রিভিউ • সফলতা: ৮০%+"
      : p.kind === "mock" ? "কাজ: ২৫ প্রশ্নের মক টেস্ট • সফলতা: ৭৫%+"
      : "কাজ: দুর্বল অংশ টার্গেট করে অনুশীলন • সফলতা: আগের চেয়ে বেশি স্কোর";
    html += `<div class="${cls}" data-act="openPlanDay" data-arg="${d}"><div class="dn">${done ? "✓" : bn(d)}</div><div class="grow"><b>${esc(planLabel(p))}</b><div class="small muted">${how}</div></div><span>›</span></div>`;
  });
  render(html);
}
ACTS.url = u => openUrl(u);

/* ---------------- Practice view ---------------- */
function viewPractice() {
  setTop("অনুশীলন", false);
  const due = dueReviews().length;
  const sw = strengthsWeaknesses(catStats());
  render(`
  <div class="card tap" data-act="startReview"><div class="row"><div style="font-size:30px">🧠</div><div class="grow"><h3 style="margin:0">মিসটেক রিভিউ (স্পেসড রিপিটিশন)</h3><div class="small muted">${due ? bn(due) + "টি প্রশ্ন আজ রিভিউর জন্য" : "আজ কিছু বাকি নেই 🎉"}</div></div><span>›</span></div></div>
  <div class="card tap" data-act="lastDays"><div class="row"><div style="font-size:30px">⏮️</div><div class="grow"><h3 style="margin:0">শেষ ৫ দিনের কুইজ</h3><div class="small muted">৮টি প্রশ্ন — সহজ ও কঠিন মিশিয়ে</div></div><span>›</span></div></div>
  <div class="card tap" data-act="weak"><div class="row"><div style="font-size:30px">🎯</div><div class="grow"><h3 style="margin:0">দুর্বলতা ড্রিল</h3><div class="small muted">${sw.weak.length ? "টার্গেট: " + sw.weak[0].n : "আপনার সবচেয়ে দুর্বল ক্যাটাগরি থেকে ১০টি প্রশ্ন"}</div></div><span>›</span></div></div>
  <div class="card tap" data-act="mixed"><div class="row"><div style="font-size:30px">🔀</div><div class="grow"><h3 style="margin:0">র‍্যান্ডম মিক্সড কুইজ</h3><div class="small muted">সব approach থেকে ১৫টি প্রশ্ন</div></div><span>›</span></div></div>
  <div class="card tap" data-act="catPick"><div class="row"><div style="font-size:30px">🗂️</div><div class="grow"><h3 style="margin:0">ক্যাটাগরি অনুযায়ী</h3><div class="small muted">শুধু প্লেন, শুধু ঝুঁকি... যেটা চান</div></div><span>›</span></div></div>
  <div class="card tap" data-act="placement"><div class="row"><div style="font-size:30px">🧭</div><div class="grow"><h3 style="margin:0">লেভেল টেস্ট আবার দিন</h3><div class="small muted">১০টি অ্যাডাপ্টিভ প্রশ্ন</div></div><span>›</span></div></div>
  <div class="card tap" data-act="finalNow"><div class="row"><div style="font-size:30px">🏆</div><div class="grow"><h3 style="margin:0">চূড়ান্ত পরীক্ষা</h3><div class="small muted">৩০টি প্রশ্ন + ৩০ দিনের রিভিউ রিপোর্ট</div></div><span>›</span></div></div>`);
}
ACTS.lastDays = () => startLastDaysQuiz();
ACTS.weak = () => startWeakDrill();
ACTS.mixed = () => startMixed(15, "মিক্সড কুইজ", null, ALL_Q);
ACTS.finalNow = () => startFinal(null);
ACTS.catPick = () => modal(`<h2>ক্যাটাগরি বাছুন</h2>${CAT_KEYS.map(k => `<button class="opt" data-act="catQuiz" data-arg="${k}">${CATS[k]} <span class="muted small">(${bn(ALL_Q.filter(id => getQ(id).cat === k).length)}টি প্রশ্ন)</span></button>`).join("")}<button class="btn secondary block" data-close>বন্ধ</button>`);
ACTS.catQuiz = k => { closeModal(); runQuiz({ title: CATS[k], ids: shuffle(ALL_Q.filter(id => getQ(id).cat === k)).slice(0, 12), type: "drill" }); };

/* ---------------- Progress view (charts) ---------------- */
function chartOpts(extra) {
  const base = {
    responsive: true, maintainAspectRatio: false,
    plugins: { legend: { labels: { color: "#cbd5e1", font: { family: "Noto Sans Bengali, sans-serif" } } }, tooltip: { backgroundColor: "#0f172a", borderColor: "#334155", borderWidth: 1 } },
    scales: {}
  };
  const o = Object.assign({}, base, extra || {});
  o.plugins = Object.assign({}, base.plugins, (extra || {}).plugins);
  Object.values(o.scales || {}).forEach(s => { s.ticks = Object.assign({ color: "#94a3b8" }, s.ticks); s.grid = Object.assign({ color: "rgba(148,163,184,.12)" }, s.grid); });
  return o;
}
function viewProgress() {
  setTop("অগ্রগতি ও বিশ্লেষণ", false);
  const lv = currentLevel(), cs = catStats(), sw = strengthsWeaknesses(cs);
  const scored = S.attempts.slice(-20);
  const mastered = L.filter(l => (bestScore(l.id) || 0) >= 80).length;
  const started = L.filter(l => bestScore(l.id) !== null).length;
  const totalQ = S.attempts.reduce((s, a) => s + a.total, 0), totalC = S.attempts.reduce((s, a) => s + a.score, 0);
  render(`
  <div class="card hero"><div class="row"><div class="grow"><div class="small muted">বর্তমান লেভেল</div><h2 style="margin:2px 0">${lv.e} ${lv.n}</h2>
    <div class="small muted">মোট নির্ভুলতা ${bn(pct(totalC, totalQ))}% • ${bn(totalQ)}টি প্রশ্নের উত্তর</div></div>${ring(lv.ix || 0, bn(lv.ix || 0) + "%", "#fde68a")}</div>
    <div class="small mt">${nextLevelMsg(lv.ix || 0)}</div></div>

  ${S.attempts.length ? "" : `<div class="card center"><p>এখনো কোনো ডেটা নেই। একটা লেসন বা লেভেল টেস্ট দিন — তারপর এখানে সুন্দর চার্ট দেখবেন 📊</p></div>`}

  <div class="card chart-card"><h3>📈 স্কোরের ট্রেন্ড (শেষ ২০টি)</h3><div class="chart-wrap"><canvas id="cTrend"></canvas></div></div>
  <div class="card chart-card"><h3>🕸️ দক্ষতার রাডার (ক্যাটাগরি)</h3><div class="chart-wrap tall"><canvas id="cRadar"></canvas></div></div>

  <div class="sw mb">
    <div class="card"><h3 class="tag-good">💪 আপনার শক্তি</h3>${sw.strong.length ? `<ul class="list-plain small">${sw.strong.map(x => `<li>${x.n}<br><b>${bn(x.p)}%</b></li>`).join("")}</ul>` : `<p class="small muted">ডেটা জমা হচ্ছে...</p>`}</div>
    <div class="card"><h3 class="tag-bad">🎯 দুর্বলতা</h3>${sw.weak.length ? `<ul class="list-plain small">${sw.weak.map(x => `<li>${x.n}<br><b>${bn(x.p)}%</b> — ${weakTip(x.k)}</li>`).join("")}</ul>` : `<p class="small muted">কোনো দুর্বলতা নেই 🎉</p>`}</div>
  </div>

  <div class="card chart-card"><h3>🦴 অঞ্চল অনুযায়ী Mastery</h3><div class="chart-wrap"><canvas id="cRegion"></canvas></div></div>
  <div class="card chart-card"><h3>🍩 লেসনের অবস্থা</h3><div class="chart-wrap"><canvas id="cDonut"></canvas></div></div>
  <div class="card chart-card"><h3>🔥 গত ১৪ দিনের পরিশ্রম (XP)</h3><div class="chart-wrap"><canvas id="cAct"></canvas></div></div>

  <div class="card"><h3>📋 প্রতিটা লেসনের বিস্তারিত</h3>
    <table class="t"><tr><th>approach</th><th>সেরা</th><th>দুর্বল দিক</th></tr>
    ${L.map(l => { const b = bestScore(l.id); const c = lessonCatStats(l.id); const w = Object.entries(c).filter(([, v]) => pct(v[0], v[1]) < 70).map(([k]) => CATS[k].split(" ")[0]);
      return `<tr data-act="lesson" data-arg="${l.id}" style="cursor:pointer"><td>${l.bn}</td><td><b style="color:${b === null ? "#64748b" : b >= 80 ? "#34d399" : b >= 50 ? "#fbbf24" : "#f87171"}">${b === null ? "—" : bn(b) + "%"}</b></td><td class="small">${b === null ? "—" : w.length ? w.join(", ") : "✅"}</td></tr>`; }).join("")}
    </table></div>

  <div class="card"><h3>🏅 ব্যাজ সমূহ</h3><div class="badges">${BADGES.map(b => `<div class="bdg ${S.badges.includes(b.id) ? "" : "locked"}"><span class="e">${b.e}</span><b>${b.n}</b><div class="muted">${b.d}</div></div>`).join("")}</div></div>

  ${S.finalReview ? `<button class="btn gold block mb" data-act="day30">🏆 ৩০ দিনের রিভিউ রিপোর্ট</button>` : ""}
  <div class="card"><h3>⚙️ সেটিংস</h3>
    <div class="row"><div class="grow">প্রতিদিন রিমাইন্ডার</div><input type="time" id="remTime" value="${S.reminder.time}" style="width:130px"></div>
    <div class="btn-row mt"><button class="btn sm ${S.reminder.on ? "red" : ""}" data-act="toggleRem">${S.reminder.on ? "রিমাইন্ডার বন্ধ" : "রিমাইন্ডার চালু"}</button></div>
    <div class="btn-row mt"><button class="btn sm secondary" data-act="export">⬇️ ডেটা ব্যাকআপ</button><button class="btn sm secondary" data-act="import">⬆️ রিস্টোর</button></div>
    <div class="btn-row mt"><button class="btn sm secondary" data-act="reset">🗑️ সব ডেটা মুছুন</button></div>
    <p class="disclaimer">⚠️ শিক্ষামূলক অ্যাপ। গুরুত্বপূর্ণ তথ্য Hoppenfeld's Surgical Exposures, Campbell's, AO Surgery Reference বা সিনিয়র সার্জনের কাছ থেকে যাচাই করে নিন।</p>
  </div>`);

  if (!S.attempts.length) return;
  const typeName = { lesson: "লেসন", placement: "লেভেল টেস্ট", review: "রিভিউ", mixed: "মিক্সড", drill: "ড্রিল", final: "ফাইনাল" };
  charts.push(new Chart($("#cTrend"), {
    type: "line",
    data: { labels: scored.map(a => fmtDate(a.date)), datasets: [{ label: "স্কোর %", data: scored.map(a => pct(a.score, a.total)), borderColor: "#2dd4bf", backgroundColor: ctxGrad("#2dd4bf"), fill: true, tension: .35, pointRadius: 4, pointBackgroundColor: "#60a5fa" },
      { label: "Mastery লাইন (৮০%)", data: scored.map(() => 80), borderColor: "#fbbf24", borderDash: [6, 6], pointRadius: 0, fill: false }] },
    options: chartOpts({ scales: { y: { min: 0, max: 100 }, x: {} }, plugins: { tooltip: { callbacks: { afterLabel: c => c.datasetIndex === 0 ? typeName[scored[c.dataIndex].type] + (scored[c.dataIndex].ref && LMAP[scored[c.dataIndex].ref] ? " • " + LMAP[scored[c.dataIndex].ref].bn : "") : "" } } } })
  }));
  charts.push(new Chart($("#cRadar"), {
    type: "radar",
    data: { labels: CAT_KEYS.map(k => CATS[k].split(" (")[0]), datasets: [{ label: "নির্ভুলতা %", data: CAT_KEYS.map(k => pct(cs[k][0], cs[k][1])), backgroundColor: "rgba(96,165,250,.25)", borderColor: "#60a5fa", pointBackgroundColor: "#2dd4bf" }] },
    options: chartOpts({ scales: { r: { min: 0, max: 100, angleLines: { color: "rgba(148,163,184,.2)" }, grid: { color: "rgba(148,163,184,.15)" }, pointLabels: { color: "#e2e8f0", font: { size: 12 } }, ticks: { display: false } } }, plugins: { legend: { display: false } } })
  }));
  const regs = Object.keys(REGIONS).filter(r => L.some(l => l.region === r));
  charts.push(new Chart($("#cRegion"), {
    type: "bar",
    data: { labels: regs.map(r => REGIONS[r].split(" (")[0]), datasets: [{ label: "গড় সেরা স্কোর %", data: regs.map(r => { const ls = L.filter(l => l.region === r); return Math.round(ls.reduce((s, l) => s + (bestScore(l.id) || 0), 0) / ls.length); }), backgroundColor: ["#2dd4bf", "#60a5fa", "#a78bfa", "#f472b6", "#fbbf24", "#34d399", "#38bdf8", "#fb923c", "#c084fc", "#4ade80"], borderRadius: 8 }] },
    options: chartOpts({ scales: { y: { min: 0, max: 100 }, x: {} }, plugins: { legend: { display: false } } })
  }));
  charts.push(new Chart($("#cDonut"), {
    type: "doughnut",
    data: { labels: ["Mastered (৮০%+)", "চলমান", "শুরু হয়নি"], datasets: [{ data: [mastered, started - mastered, L.length - started], backgroundColor: ["#34d399", "#fbbf24", "#334155"], borderColor: "#101a2e", borderWidth: 3 }] },
    options: chartOpts({ cutout: "65%", plugins: { legend: { position: "bottom" } } })
  }));
  const days = Array.from({ length: 14 }, (_, i) => addDays(todayStr(), i - 13));
  charts.push(new Chart($("#cAct"), {
    type: "bar",
    data: { labels: days.map(d => fmtDate(d)), datasets: [{ label: "XP", data: days.map(d => S.activity[d] || 0), backgroundColor: days.map(d => d === todayStr() ? "#fbbf24" : "#2dd4bf"), borderRadius: 6 }] },
    options: chartOpts({ scales: { y: { beginAtZero: true }, x: {} }, plugins: { legend: { display: false } } })
  }));
}
function ctxGrad(c) { return ctx => { const ch = ctx.chart; const g = ch.ctx.createLinearGradient(0, 0, 0, ch.height); g.addColorStop(0, c + "66"); g.addColorStop(1, c + "00"); return g; }; }
function nextLevelMsg(ix) {
  const steps = [[20, "Intermediate"], [45, "Advanced"], [70, "Highly Efficient"], [88, "Master"]];
  const n = steps.find(s => ix < s[0]);
  return n ? `🎯 পরের লেভেল "${n[1]}" — আর ${bn(n[0] - ix)} পয়েন্ট দরকার। নতুন লেসনে ৮০%+ পেলেই দ্রুত বাড়বে!` : "👑 আপনি সর্বোচ্চ লেভেলে! এখন রিভিউ চালিয়ে দক্ষতা ধরে রাখুন।";
}
function weakTip(k) {
  return { ind: "প্রতিটা approach কোন fracture/surgery-তে — একটা টেবিল বানান",
    pos: "প্রতি approach-এ রোগী কীভাবে শোয় — চোখ বন্ধ করে কল্পনা করুন",
    lm: "নিজের শরীরে landmark-গুলো হাত দিয়ে খুঁজুন",
    plane: "দুই muscle + দুই nerve — flashcard বানান",
    risk: "প্রতি approach-এর 'Structures at risk' তালিকা রোজ একবার বলুন",
    tech: "ভিডিও দেখে dissection-এর ক্রম খাতায় লিখুন" }[k];
}
ACTS.toggleRem = () => { S.reminder.time = $("#remTime").value || "20:00"; S.reminder.on = !S.reminder.on; save(); scheduleReminder(); viewProgress(); };
ACTS.export = async () => {
  const data = JSON.stringify(S);
  try { await navigator.clipboard.writeText(data); toast("ব্যাকআপ কোড কপি হয়েছে — নিরাপদ জায়গায় পেস্ট করে রাখুন"); }
  catch (e) { modal(`<h3>ব্যাকআপ কোড</h3><p class="small muted">নিচের লেখাটা কপি করে রাখুন</p><textarea style="width:100%;height:200px;background:#0b1220;color:#e2e8f0;border-radius:12px">${esc(data)}</textarea><button class="btn block mt" data-close>বন্ধ</button>`); }
};
ACTS.import = () => modal(`<h3>রিস্টোর</h3><p class="small muted">আগের ব্যাকআপ কোড এখানে পেস্ট করুন</p><textarea id="impT" style="width:100%;height:180px;background:#0b1220;color:#e2e8f0;border-radius:12px"></textarea><div class="btn-row mt"><button class="btn" data-act="doImport">রিস্টোর করুন</button><button class="btn secondary" data-close>বাতিল</button></div>`);
ACTS.doImport = () => { try { const o = JSON.parse($("#impT").value); if (!o || !Array.isArray(o.attempts)) throw 0; S = Object.assign(defaultState(), o); save(); closeModal(); toast("ডেটা রিস্টোর হয়েছে ✅"); go("progress"); } catch (e) { toast("কোডটি সঠিক নয়"); } };
ACTS.reset = () => { if (confirm("সত্যিই সব অগ্রগতি মুছে ফেলবেন? এটা ফেরানো যাবে না।")) { localStorage.removeItem(KEY); S = defaultState(); save(); viewOnboarding(); } };

/* ---------------- Day-30 review ---------------- */
ACTS.day30 = () => push(viewDay30);
function viewDay30() {
  setTop("৩০ দিনের রিভিউ", true);
  const cs = catStats(), sw = strengthsWeaknesses(cs), lv = currentLevel();
  const final = S.attempts.filter(a => a.type === "final").slice(-1)[0];
  const fp = final ? pct(final.score, final.total) : null;
  const base = S.placement ? pct(S.placement.correct, 10) : null;
  const worstQ = Object.entries(S.qstats).sort((a, b) => b[1].wrong - a[1].wrong)[0];
  const rep = worstQ && worstQ[1].wrong > 0 ? getQ(worstQ[0]) : null;
  const weak3 = sw.arr.filter(x => x.t > 0).sort((a, b) => a.p - b.p).slice(0, 3);
  const mastered = L.filter(l => (bestScore(l.id) || 0) >= 80);
  const canNow = mastered.length ? mastered.slice(0, 6).map(l => l.bn) : L.filter(l => bestScore(l.id) !== null).slice(0, 6).map(l => l.bn);
  const tot = S.attempts.reduce((s, a) => s + a.total, 0);
  render(`
  <div class="card hero center"><div style="font-size:44px">🏆</div><h2>সৎ মূল্যায়ন</h2>
    <p class="muted" style="margin:0">শুরু: ${base === null ? "—" : bn(base) + "%"} (লেভেল টেস্ট) → এখন: ${fp === null ? "—" : bn(fp) + "%"} (ফাইনাল)</p>
    <div class="mt"><span class="level-pill">${lv.e} ${lv.n} • স্কিল ইনডেক্স ${bn(lv.ix || 0)}%</span></div></div>
  <div class="card chart-card"><h3>শুরু বনাম এখন</h3><div class="chart-wrap"><canvas id="cCmp"></canvas></div></div>
  <div class="card"><h3>✅ আগে পারতেন না, এখন পারেন</h3><ul class="small">${canNow.length ? canNow.map(x => `<li>${x} — ধাপ, প্লেন ও ঝুঁকি ব্যাখ্যা করতে পারেন</li>`).join("") : "<li>আরো লেসন শেষ করলে এখানে দেখাবে</li>"}</ul>
    <p class="small muted">মোট ${bn(tot)}টি প্রশ্নের উত্তর দিয়েছেন, ${bn(mastered.length)}টি approachে ৮০%+।</p></div>
  <div class="card"><h3>🎯 সবচেয়ে দুর্বল ৩টি জায়গা</h3><ol class="small">${weak3.map(x => `<li>${x.n} — ${bn(x.p)}% (${weakTip(x.k)})</li>`).join("") || "<li>ডেটা নেই</li>"}</ol></div>
  ${rep ? `<div class="card"><h3>🔁 যে ভুলটা বারবার করছেন</h3><div class="explain small"><b>${rep.q}</b><br>সঠিক: ${rep.opts[rep.a]}<br><span class="muted">${rep.ex}</span><br>(${bn(worstQ[1].wrong)} বার ভুল — ${LMAP[rep.lid].bn})</div></div>` : ""}
  <div class="card"><h3>🗓️ পরবর্তী ৩০ দিনের প্ল্যান</h3><ol class="small">
    <li>সপ্তাহ ১: দুর্বল ৩টি ক্যাটাগরি — প্রতিদিন ১টি ড্রিল + ফ্ল্যাশকার্ড</li>
    <li>সপ্তাহ ২: ৮০%-এর নিচের প্রতিটা লেসন আবার পড়ে অ্যাসেসমেন্ট</li>
    <li>সপ্তাহ ৩: নতুন অঞ্চল — Spine (Posterior lumbar), Pelvis-Acetabulum (Ilioinguinal), Hand ও Foot approach (Hoppenfeld থেকে)</li>
    <li>সপ্তাহ ৪: OT-তে অ্যাসিস্ট করার আগে প্রতিটা কেসের approach এই অ্যাপে রিভিশন + সিনিয়রের সামনে মৌখিক প্রেজেন্টেশন</li></ol>
    <button class="btn block" data-act="restartPlan">🔄 নতুন ৩০ দিনের চক্র শুরু করুন</button></div>
  <div class="card"><h3>👩‍⚕️ বাস্তবে কাজে লাগান</h3><p class="small">প্রতিটা ইলেকটিভ কেসের আগের দিন রাতে সেই approach এখানে ১০ মিনিট রিভিশন করুন, এবং জুনিয়রদের জন্য ৫ মিনিটের "প্লেন ও ঝুঁকি" টিচিং সেশন নিন — শেখানো হলো শেখার সেরা উপায়।</p></div>
  <div class="card"><h3>📝 CV / প্রোফাইলের জন্য ৩টি বাক্য</h3>
    <div class="explain small" id="cvText">
    1. Completed a structured 30-day self-directed program on orthopaedic surgical approaches covering ${L.length} standard upper- and lower-limb exposures.<br>
    2. Achieved ${fp === null ? "—" : fp + "%"} on a ${final ? final.total : 30}-question final assessment, with ≥80% mastery in ${mastered.length} of ${L.length} approaches.<br>
    3. Able to describe positioning, landmarks, internervous planes and structures at risk for common approaches${mastered.length ? " (e.g. " + mastered.slice(0, 3).map(l => l.en.split(" (")[0]).join(", ") + ")" : ""}; continuing supervised operative training.
    </div><button class="btn sm secondary mt" data-act="copyCv">📋 কপি করুন</button></div>`);
  charts.push(new Chart($("#cCmp"), {
    type: "bar",
    data: { labels: ["লেভেল টেস্ট (শুরু)", "ফাইনাল (এখন)", "স্কিল ইনডেক্স"], datasets: [{ data: [base || 0, fp || 0, lv.ix || 0], backgroundColor: ["#64748b", "#2dd4bf", "#fbbf24"], borderRadius: 10 }] },
    options: chartOpts({ scales: { y: { min: 0, max: 100 }, x: {} }, plugins: { legend: { display: false } } })
  }));
}
ACTS.copyCv = () => { const t = $("#cvText").innerText; (navigator.clipboard ? navigator.clipboard.writeText(t) : Promise.reject()).then(() => toast("কপি হয়েছে ✅")).catch(() => toast("কপি করা যায়নি — হাতে সিলেক্ট করুন")); };
ACTS.restartPlan = () => { if (confirm("নতুন ৩০ দিনের চক্র শুরু করবেন? (স্কোর ও ব্যাজ থাকবে, শুধু প্ল্যান রিসেট হবে)")) { S.startDate = todayStr(); S.planDone = {}; save(); go("plan"); } };

/* ---------------- boot ---------------- */
updateChips();
if (!S.startDate) viewOnboarding(); else { go("home"); if (S.reminder.on) scheduleReminder(); }
})();
