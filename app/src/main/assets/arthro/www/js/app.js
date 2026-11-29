(() => {
'use strict';

// ---------- helpers ----------
const $ = (s, r = document) => r.querySelector(s);
const view = $('#view');
const BN = '০১২৩৪৫৬৭৮৯';
const bn = n => String(n).replace(/\d/g, d => BN[d]);
const esc = s => String(s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const strip = h => String(h).replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim();
const shuffle = a => { a = a.slice(); for (let i = a.length - 1; i > 0; i--) { const j = Math.floor(Math.random() * (i + 1)); [a[i], a[j]] = [a[j], a[i]]; } return a; };
const pct = (c, n) => n ? Math.round(c * 100 / n) : 0;
const DAY_MS = 86400000;
const todayKey = (t = Date.now()) => { const d = new Date(t); return d.getFullYear() + '-' + (d.getMonth() + 1) + '-' + d.getDate(); };
const fmtDate = t => { try { return new Date(t).toLocaleDateString('bn-BD', { day: 'numeric', month: 'short' }); } catch (e) { return bn(new Date(t).toLocaleDateString()); } };
const LETTERS = ['ক', 'খ', 'গ', 'ঘ', 'ঙ'];

// ---------- state ----------
const LS_KEY = 'arthro_master_v1';
const defaultState = () => ({
  name: '', created: Date.now(), placement: null, lessons: {}, history: [], dom: {}, qstats: {},
  xp: 0, streak: { count: 0, last: null, best: 0 }, badges: {}, practice: [], unlockAll: false, theme: 'auto', confused: {}, levelDates: {}, time: { total: 0, days: {} },
});
let S = (() => { try { const s = JSON.parse(localStorage.getItem(LS_KEY)); if (s) return Object.assign(defaultState(), s); } catch (e) {} return defaultState(); })();
(function migrate() {
  if (!S.levelDates) S.levelDates = {};
  if (!S.time || typeof S.time.total !== 'number') S.time = { total: 0, days: {} };
  if (!S.levelDates[LEVELS[0].name]) S.levelDates[LEVELS[0].name] = S.created;
  // Levels reached before dates were recorded: use the last activity as the best available date
  const lastAct = S.history.length ? S.history[S.history.length - 1].t : S.created;
  LEVELS.forEach(L => { if (S.xp >= L.min && !S.levelDates[L.name]) S.levelDates[L.name] = lastAct; });
  Object.values(S.lessons).forEach(l => { if (l && l.done && !l.firstDone) l.firstDone = l.date; });
})();
const save = () => { try { localStorage.setItem(LS_KEY, JSON.stringify(S)); } catch (e) {} };

const BY_DAY = {};
LESSONS.forEach(l => { BY_DAY[l.day] = l; });
const WEEKS = {
  1: { goal: 'ভিত্তি: Anatomy, যন্ত্র, সেটআপ ও Portal', res: ['Orthobullets — Knee & Sports (ফ্রি নোট)', 'https://www.orthobullets.com/knee-and-sports'] },
  2: { goal: 'Diagnostic Arthroscopy, Cartilage ও Meniscus', res: ['YouTube — Diagnostic Knee arthroscopy ভিডিও', 'https://www.youtube.com/results?search_query=diagnostic+knee+arthroscopy+systematic'] },
  3: { goal: 'Therapeutic: Repair, ACL, PCL ও Cartilage', res: ['YouTube — সার্জিক্যাল টেকনিক ভিডিও (ACL/Meniscus)', 'https://www.youtube.com/results?search_query=ACL+reconstruction+surgical+technique'] },
  4: { goal: 'নিরাপত্তা, Rehab, কেস ও মাস্টারি', res: ['Orthobullets — কেস ও প্রশ্ন (কিছু ফ্রি)', 'https://www.orthobullets.com'] },
};

// All assessment questions, tagged
const QBANK = [];
LESSONS.forEach(l => (l.quiz || []).forEach((q, i) => QBANK.push({ qid: `q${l.day}-${i}`, day: l.day, week: l.week, domain: l.domain, q: q[0], opts: q[1], a: q[2], exp: q[3] })));
// Video-assignment questions also come back in later reviews and the final test
Object.keys(VIDEOS).forEach(d => { const l = BY_DAY[d]; VIDEOS[d].quiz.forEach((q, i) => QBANK.push({ qid: `v${d}-${i}`, day: +d, week: l.week, domain: l.domain, video: true, q: q[0], opts: q[1], a: q[2], exp: q[3] })); });

// ---------- theme ----------
function applyTheme() {
  if (S.theme === 'auto') document.documentElement.removeAttribute('data-theme');
  else document.documentElement.setAttribute('data-theme', S.theme);
}
applyTheme();
const cssVar = n => getComputedStyle(document.documentElement).getPropertyValue(n).trim();

// ---------- gamification ----------
function levelOf(xp) { let L = LEVELS[0], next = null; for (let i = 0; i < LEVELS.length; i++) { if (xp >= LEVELS[i].min) { L = LEVELS[i]; next = LEVELS[i + 1] || null; } } return { L, next }; }
function addXP(n) {
  const before = levelOf(S.xp).L.name;
  S.xp += n;
  const after = levelOf(S.xp).L;
  if (after.name !== before) {
    LEVELS.forEach(L => { if (S.xp >= L.min && !S.levelDates[L.name]) S.levelDates[L.name] = Date.now(); });
    setTimeout(() => { celebrate(); toast(`${after.icon} নতুন লেভেল: ${after.name}!`); }, 600);
  }
}
function touchStreak() {
  const t = todayKey(), y = todayKey(Date.now() - DAY_MS);
  if (S.streak.last === t) return;
  S.streak.count = S.streak.last === y ? S.streak.count + 1 : 1;
  S.streak.last = t;
  S.streak.best = Math.max(S.streak.best || 0, S.streak.count);
  if (S.streak.count >= 3) award('streak3');
  if (S.streak.count >= 7) award('streak7');
}
function streakAlive() { return S.streak.last === todayKey() || S.streak.last === todayKey(Date.now() - DAY_MS) ? S.streak.count : 0; }
function award(id) {
  if (S.badges[id]) return;
  S.badges[id] = Date.now();
  const b = BADGES[id];
  setTimeout(() => toast(`${b.icon} নতুন ব্যাজ: ${b.name}`), 1200);
}
function celebrate() { try { if (window.confetti) confetti({ particleCount: 120, spread: 75, origin: { y: .7 } }); } catch (e) {} }

function recordAnswer(qid, domain, ok, weight = 1) {
  const d = S.dom[domain] || (S.dom[domain] = { c: 0, n: 0 });
  d.n += weight; if (ok) d.c += weight;
  const q = S.qstats[qid] || (S.qstats[qid] = { c: 0, n: 0, wrong: false, due: 0 });
  q.n++; if (ok) q.c++;
  if (!ok) { q.wrong = true; q.due = Date.now() + 3 * DAY_MS; }
  else if (q.wrong) { q.wrong = false; }
}
function domainRows() {
  return Object.keys(DOMAINS).map(k => ({ k, ...DOMAINS[k], c: (S.dom[k] || {}).c || 0, n: (S.dom[k] || {}).n || 0 }))
    .map(r => ({ ...r, p: pct(r.c, r.n) }));
}
function strengthsWeak() {
  const rows = domainRows().filter(r => r.n >= 3);
  const strong = rows.filter(r => r.p >= 75).sort((a, b) => b.p - a.p).slice(0, 3);
  const weak = rows.filter(r => r.p < 65).sort((a, b) => a.p - b.p).slice(0, 3);
  return { strong, weak, rows };
}
const isDone = d => !!(S.lessons[d] && S.lessons[d].done);
const isUnlocked = d => S.unlockAll || d === 1 || isDone(d - 1) || isDone(d);
const nextDay = () => { for (let d = 1; d <= 30; d++) if (!isDone(d)) return d; return 30; };
// The lesson the learner was last working on, if it is unfinished; otherwise the next lesson in the plan
function inProgress(d) { const st = S.lessons[d]; return !!st && !st.done && ((st.flow && st.flow.phase !== 'intro') || (st.quiz && !st.quiz.recorded)); }
const homeDay = () => {
  if (S.lastDay && inProgress(S.lastDay)) return S.lastDay;
  for (let d = 1; d <= 30; d++) if (inProgress(d)) return d;
  return nextDay();
};
const doneCount = () => Object.keys(S.lessons).filter(d => S.lessons[d].done).length;
function avgScore() { const xs = Object.values(S.lessons).filter(l => l.done && l.total).map(l => pct(l.score, l.total)); return xs.length ? Math.round(xs.reduce((a, b) => a + b, 0) / xs.length) : 0; }
function totalAccuracy() { let c = 0, n = 0; Object.values(S.dom).forEach(d => { c += d.c; n += d.n; }); return pct(c, n); }

// ---------- audio (Bengali TTS) ----------
let speaking = false;
function speak(text, btn) {
  const AB = window.AndroidBridge;
  if (speaking) { stopSpeak(); if (btn) btn.textContent = '🔊 শুনুন'; return; }
  const t = strip(text);
  if (AB && AB.ttsAvailable && AB.ttsAvailable()) { AB.speak(t); speaking = true; }
  else if (window.speechSynthesis) {
    const u = new SpeechSynthesisUtterance(t); u.lang = 'bn-BD'; u.rate = .95;
    const v = speechSynthesis.getVoices().find(v => /^bn/i.test(v.lang)); if (v) u.voice = v;
    u.onend = () => { speaking = false; if (btn) btn.textContent = '🔊 শুনুন'; };
    speechSynthesis.cancel(); speechSynthesis.speak(u); speaking = true;
  } else { toast('এই ফোনে বাংলা ভয়েস নেই। Settings → Text-to-speech → Google → বাংলা ভয়েস ইনস্টল করুন।'); return; }
  if (btn) btn.textContent = '⏹ থামান';
}
function stopSpeak() { speaking = false; try { window.AndroidBridge && AndroidBridge.stop(); } catch (e) {} try { window.speechSynthesis && speechSynthesis.cancel(); } catch (e) {} }

function openUrl(url) { if (window.AndroidBridge && AndroidBridge.openUrl) AndroidBridge.openUrl(url); else window.open(url, '_blank'); }
const ytUrl = q => 'https://www.youtube.com/results?search_query=' + encodeURIComponent(q);
const imgUrl = q => 'https://www.google.com/search?tbm=isch&q=' + encodeURIComponent(q);

function toast(msg) {
  const t = document.createElement('div'); t.className = 'toast'; t.textContent = msg; document.body.appendChild(t);
  setTimeout(() => t.remove(), 2800);
}
function copyText(text) {
  const done = () => toast('কপি হয়েছে ✔');
  if (navigator.clipboard && window.isSecureContext) { navigator.clipboard.writeText(text).then(done, fallback); } else fallback();
  function fallback() { const ta = document.createElement('textarea'); ta.value = text; document.body.appendChild(ta); ta.select(); try { document.execCommand('copy'); done(); } catch (e) { toast('কপি করা যায়নি'); } ta.remove(); }
}

// ---------- learning time ----------
// Counts time only while the app is open on screen and the learner has touched, scrolled or typed in the last 3 minutes.
let lastInput = Date.now(), timeTicks = 0;
['pointerdown', 'touchstart', 'scroll', 'keydown', 'wheel'].forEach(ev => window.addEventListener(ev, () => { lastInput = Date.now(); }, { passive: true }));
window.appPaused = false;
window.appPause = v => { window.appPaused = !!v; if (v) save(); else lastInput = Date.now(); };
const TICK = 15;
setInterval(() => {
  if (document.hidden || window.appPaused || Date.now() - lastInput > 180000) return;
  const k = todayKey();
  S.time.total += TICK; S.time.days[k] = (S.time.days[k] || 0) + TICK;
  if (++timeTicks % 4 === 0) save();
}, TICK * 1000);
const TIME_GOAL = 30 * 30 * 60; // 30 days × 30 minutes
function fmtDur(sec) { const m = Math.round(sec / 60), hh = Math.floor(m / 60), mm = m % 60; return hh ? `${bn(hh)} ঘণ্টা ${bn(mm)} মিনিট` : `${bn(mm)} মিনিট`; }
const fmtLong = t => { try { return new Date(t).toLocaleDateString('bn-BD', { day: 'numeric', month: 'long', year: 'numeric' }); } catch (e) { return fmtDate(t); } };

// ---------- journey milestones (Basic → Advanced) ----------
const MILESTONES = [
  { day: 0,  icon: '🚩', name: 'শুরু', stage: 'Start' },
  { day: 7,  icon: '🦴', name: 'Basic — ভিত্তি', stage: 'Anatomy, Instruments, Portal' },
  { day: 14, icon: '🔭', name: 'Intermediate — Diagnostic', stage: 'Diagnostic arthroscopy, Meniscus' },
  { day: 21, icon: '🪡', name: 'Advanced — Therapeutic', stage: 'Repair, ACL, Cartilage' },
  { day: 30, icon: '👑', name: 'Master — Final', stage: 'Safety, Rehab, Cases, Final test' },
];
function milestoneDate(m) {
  if (m.day === 0) return S.created;
  const l = S.lessons[m.day];
  return l && l.done ? (l.firstDone || l.date) : null;
}
function journeyCard(compact) {
  const done = doneCount(), p = pct(done, 30);
  const marks = MILESTONES.map(m => { const d = milestoneDate(m); return { ...m, d, left: m.day / 30 * 100 }; });
  const html = `<div class="row between"><h3 style="margin:0">🧗 Basic থেকে Advanced — আপনার যাত্রা</h3><b>${bn(p)}%</b></div>
    <p class="muted" style="margin:2px 0 0">${bn(done)}/${bn(30)} দিন সম্পন্ন</p>
    <div class="jwrap"><div class="jbar"><i style="width:${p}%"></i></div>
      ${marks.map(m => `<span class="jdot ${m.d ? 'on' : ''}" style="left:${m.left}%">${m.icon}</span>`).join('')}
      <span class="jyou" style="left:${p}%">▲<br>আপনি</span></div>
    <div class="jlabels">${marks.map(m => `<span style="left:${m.left}%">${m.day ? 'দিন ' + bn(m.day) : 'শুরু'}</span>`).join('')}</div>
    ${compact ? '' : `<div class="mlist">${marks.map(m => `<div class="mrow ${m.d ? 'on' : ''}"><span class="mic">${m.icon}</span><div style="flex:1"><b>${m.name}</b><br><span class="muted">${m.stage}</span></div><span class="mdate">${m.d ? '✅ ' + fmtLong(m.d) : `লক্ষ্য: দিন ${bn(m.day)}`}</span></div>`).join('')}</div>`}`;
  return html;
}
function timeCard(compact) {
  const tot = S.time.total, p = Math.min(100, pct(tot, TIME_GOAL));
  const daysSince = Math.floor((Date.now() - S.created) / DAY_MS) + 1;
  const active = Object.values(S.time.days).filter(v => v >= 60).length;
  const today = S.time.days[todayKey()] || 0;
  return `<div class="row between"><h3 style="margin:0">⏱ মোট শেখার সময়</h3><b>${fmtDur(tot)}</b></div>
    <div class="bar" style="height:14px;margin:10px 0 4px"><i style="width:${p}%"></i></div>
    <div class="row between muted" style="font-size:.85rem"><span>${bn(p)}% · লক্ষ্য ${bn(15)} ঘণ্টা (৩০ দিন × ৩০ মিনিট)</span></div>
    <div class="grid3" style="margin-top:10px">
      <div class="stat"><b style="font-size:1rem">${fmtDur(today)}</b><span>আজ</span></div>
      <div class="stat"><b style="font-size:1rem">${bn(active)}</b><span>শেখার দিন</span></div>
      <div class="stat"><b style="font-size:1rem">${fmtDur(active ? tot / active : 0)}</b><span>গড়/দিন</span></div>
    </div>
    <p style="margin:10px 0 0">🚩 <b>শুরুর তারিখ:</b> ${fmtLong(S.created)} <span class="muted">(আজ যাত্রার ${bn(daysSince)}তম দিন)</span></p>
    ${compact ? '' : '<p class="muted" style="font-size:.8rem;margin:6px 0 0">শুধু অ্যাপ খোলা থাকা ও আপনি সক্রিয় থাকার সময় গোনা হয় (৩ মিনিট কিছু না ছুঁলে থামে)। YouTube-এ ভিডিও দেখার সময় এর বাইরে।</p>'}`;
}

// ---------- router ----------
let stack = [];
let charts = [];
const ROUTES = {};
function go(name, args = {}, opts = {}) {
  stopSpeak();
  if (opts.reset) stack = [];
  if (opts.replace) stack.pop();
  stack.push({ name, args });
  S.nav = stack; S.navScroll = 0;
  render();
  save();
}
function render() {
  charts.forEach(c => { try { c.destroy(); } catch (e) {} }); charts = [];
  const cur = stack[stack.length - 1];
  document.querySelectorAll('#nav button').forEach(b => b.classList.toggle('on', b.dataset.go === stack[0].name));
  $('#backBtn').classList.toggle('hide', stack.length <= 1);
  $('#topPill').textContent = `🔥${bn(streakAlive())} · ⭐${bn(S.xp)}`;
  view.innerHTML = '';
  view.className = 'app fade';
  ROUTES[cur.name](cur.args);
  window.scrollTo(0, 0);
}
function setTitle(t) { $('#topTitle').textContent = t; }
let scrollTimer = null;
window.addEventListener('scroll', () => { clearTimeout(scrollTimer); scrollTimer = setTimeout(() => { S.navScroll = Math.round(window.scrollY); save(); }, 400); }, { passive: true });
document.addEventListener('visibilitychange', () => { if (document.hidden) save(); });
window.appBack = () => {
  if (stack.length > 1) { stack.pop(); stopSpeak(); S.nav = stack; S.navScroll = 0; render(); save(); return true; }
  if (stack[0].name !== 'home') { go('home', {}, { reset: true }); return true; }
  return false;
};
$('#backBtn').onclick = () => window.appBack();
document.querySelectorAll('#nav button').forEach(b => b.onclick = () => go(b.dataset.go, {}, { reset: true }));

function h(html) { const d = document.createElement('div'); d.innerHTML = html; while (d.firstChild) view.appendChild(d.firstChild); }
function card(html, cls = '') { h(`<section class="card ${cls}">${html}</section>`); return view.lastElementChild; }

// ---------- HOME ----------
ROUTES.home = () => {
  if (!S.name) return onboarding();
  setTitle('আর্থ্রোস্কোপি মাস্টার');
  const { L, next } = levelOf(S.xp);
  const prog = next ? pct(S.xp - L.min, next.min - L.min) : 100;
  const hr = new Date().getHours();
  const greet = hr < 12 ? 'শুভ সকাল' : hr < 17 ? 'শুভ অপরাহ্ন' : 'শুভ সন্ধ্যা';
  card(`
    <div class="muted">${greet},</div>
    <h1>ডাঃ ${esc(S.name)} 👋</h1>
    <div class="row between" style="margin:6px 0 4px"><b>${L.icon} ${L.name}</b><span class="muted">${next ? `পরের লেভেল: ${bn(next.min - S.xp)} XP` : 'সর্বোচ্চ লেভেল!'}</span></div>
    <div class="bar"><i style="width:${prog}%"></i></div>
    <div class="grid3" style="margin-top:12px">
      <div class="stat"><b>🔥${bn(streakAlive())}</b><span>দিনের ধারা</span></div>
      <div class="stat"><b>${bn(doneCount())}/${bn(30)}</b><span>দিন সম্পন্ন</span></div>
      <div class="stat"><b>${bn(totalAccuracy())}%</b><span>নির্ভুলতা</span></div>
    </div>`, 'hero');

  if (!S.placement) {
    card(`<h2>🧭 প্রথমে আপনার আসল লেভেল জানি</h2>
      <p class="muted">১০টি প্রশ্ন — সহজ থেকে শুরু, আপনার উত্তর অনুযায়ী কঠিন হবে। এরপর জানবেন আপনি কোথায় শক্ত আর কোথায় ঘাটতি।</p>
      <button class="btn block gold" id="ptest">লেভেল টেস্ট শুরু করুন (৫ মিনিট)</button>`).querySelector('#ptest').onclick = () => go('placement');
  }

  const nd = homeDay(), L2 = BY_DAY[nd];
  const allDone = doneCount() >= 30;
  const c = card(`
    <div class="row between"><span class="chip">${inProgress(nd) ? `📍 যেখানে ছিলেন · দিন ${bn(nd)}` : allDone ? '🎓 ৩০ দিন সম্পন্ন' : `আজকের লেসন · দিন ${bn(nd)}`}</span><span class="muted">⏱ ~৩০ মিনিট</span></div>
    <h2 style="margin-top:8px">${esc(L2.title)}</h2>
    <p class="muted">${esc(L2.intro)}</p>
    <button class="btn block" id="startToday">${isDone(nd) ? 'আবার করুন' : resumeLabel(nd)}</button>`);
  c.querySelector('#startToday').onclick = () => go('lesson', { day: nd });

  const wrong = Object.keys(S.qstats).filter(k => S.qstats[k].wrong);
  const due = wrong.filter(k => S.qstats[k].due <= Date.now());
  if (doneCount() > 0) {
    card(`<h3>🔁 ভুলে যাওয়া রিভিশন কুইজ</h3>
      <p class="muted">${wrong.length ? `আপনার ${bn(wrong.length)}টি ভুল প্রশ্ন রিভিশনের অপেক্ষায়${due.length ? ` (${bn(due.length)}টি আজ রিভিউ করার সময় হয়েছে)` : ''}।` : 'আগের লেসনগুলো থেকে ৮টি মিশ্র প্রশ্ন — মনে রাখার সবচেয়ে সস্তা উপায়।'}</p>
      <button class="btn block ghost" id="rev">রিভিশন শুরু করুন</button>`).querySelector('#rev').onclick = () => startRevision();
  }

  const sw = strengthsWeak();
  if (sw.rows.length) {
    card(`<h3>🎯 আপনার অবস্থা এক নজরে</h3>
      <div style="margin:6px 0"><b>শক্তি:</b> ${sw.strong.length ? sw.strong.map(r => `<span class="chip ok">${r.name} ${bn(r.p)}%</span>`).join('') : '<span class="muted">আরও কয়েকটি লেসন করুন</span>'}</div>
      <div><b>দুর্বলতা:</b> ${sw.weak.length ? sw.weak.map(r => `<span class="chip bad">${r.name} ${bn(r.p)}%</span>`).join('') : '<span class="chip ok">এখন পর্যন্ত কোনো বড় দুর্বলতা নেই 👏</span>'}</div>
      <button class="btn small alt" style="margin-top:10px" id="toProg">বিস্তারিত চার্ট দেখুন 📊</button>`).querySelector('#toProg').onclick = () => go('progress', {}, { reset: true });
  }

  const wk = [1, 2, 3, 4].map(w => { const days = LESSONS.filter(l => l.week === w); const d = days.filter(l => isDone(l.day)).length; return { w, p: pct(d, days.length) }; });
  card(`<h3>📅 সাপ্তাহিক অগ্রগতি</h3>` + wk.map(x => `<div style="margin:8px 0"><div class="row between"><span>সপ্তাহ ${bn(x.w)} <span class="muted">· ${WEEKS[x.w].goal}</span></span><b>${bn(x.p)}%</b></div><div class="bar"><i style="width:${x.p}%"></i></div></div>`).join(''));

  const jc = card(journeyCard(true) + '<div class="spacer"></div><hr class="sep">' + timeCard(true) + '<button class="btn small alt" style="margin-top:10px" id="toJ">মাইলস্টোন ও তারিখ দেখুন →</button>');
  jc.querySelector('#toJ').onclick = () => go('progress', {}, { reset: true });

  const q = QUOTES[(new Date().getDate() + doneCount()) % QUOTES.length];
  card(`<div class="row"><span class="big-emoji">💡</span><div><b>আজকের অনুপ্রেরণা</b><p style="margin:4px 0 0">${q}</p></div></div>`);
  h(`<p class="muted center" style="font-size:.78rem;margin:10px 0 20px">⚕️ শিক্ষামূলক অ্যাপ। গুরুত্বপূর্ণ চিকিৎসা সিদ্ধান্তের আগে আপডেটেড গাইডলাইন, টেক্সটবুক ও অভিজ্ঞ সুপারভাইজারের সাথে মিলিয়ে নিন। হাতে-কলমে দক্ষতা শুধু তত্ত্বাবধানে প্রশিক্ষণে আসে।</p>`);
};

function resumeLabel(d) {
  const st = S.lessons[d], f = st && st.flow;
  if (st && st.quiz && !st.quiz.recorded && st.quiz.state) return `▶ চালিয়ে যান — প্রশ্ন ${bn(st.quiz.state.results.length + 1)} থেকে`;
  if (!f || f.phase === 'intro') return 'শুরু করুন →';
  if (f.phase === 'step') return `▶ চালিয়ে যান — ধাপ ${bn(f.i + 1)} থেকে`;
  if (f.phase === 'video' || f.phase === 'videoquiz') return '▶ চালিয়ে যান — ভিডিও অংশ থেকে';
  if (f.phase === 'quiz' && f.quiz && f.quiz.state) return `▶ চালিয়ে যান — অ্যাসেসমেন্ট প্রশ্ন ${bn(f.quiz.state.results.length + 1)} থেকে`;
  return '▶ চালিয়ে যান →';
}

function onboarding() {
  setTitle('স্বাগতম');
  card(`<div class="center"><div class="big-emoji">🦵🔬</div><h1 style="margin-top:8px">আর্থ্রোস্কোপি মাস্টার</h1>
    <p class="muted">৩০ দিনে ধাপে ধাপে, সহজ বাংলায় Knee Arthroscopy শিখুন — প্রশ্ন-উত্তরে শেখা, প্রতিদিন অ্যাসেসমেন্ট, পারফরম্যান্স চার্ট, শক্তি-দুর্বলতা বিশ্লেষণ।</p></div>
    <ul><li>প্রতিদিন মাত্র ৩০ মিনিট</li><li>প্রতিটি ধাপের পর প্রশ্ন — ভুল হলে অন্যভাবে বুঝিয়ে দেবে</li><li>ছবি/Diagram, YouTube ভিডিও ও বাংলা অডিও</li><li>দিন ৭, ১৪, ২১-এ রিভিউ, দিন ৩০-এ ফাইনাল টেস্ট ও সার্টিফিকেট</li></ul>
    <label class="l">আপনার নাম</label><input class="field" id="nm" placeholder="যেমন: মিসবাহ" maxlength="40">
    <button class="btn block" id="go">শুরু করি →</button>`).querySelector('#go').onclick = () => {
    const v = $('#nm').value.trim(); if (!v) { toast('নাম লিখুন'); return; }
    S.name = v; save(); go('placement', {}, { reset: true });
  };
}

// ---------- PLAN ----------
ROUTES.plan = () => {
  setTitle('৩০ দিনের পরিকল্পনা');
  if (S.placement) card(`<div class="row between"><div><b>আপনার শুরুর লেভেল:</b> ${S.placement.level}</div><span class="chip">${bn(S.placement.pct)}%</span></div><p class="muted" style="margin:6px 0 0">🎯 ৩০ দিনের লক্ষ্য: ${S.placement.goal}</p>`);
  const nd = nextDay();
  [1, 2, 3, 4].forEach(w => {
    const days = LESSONS.filter(l => l.week === w);
    const c = card(`<h2>সপ্তাহ ${bn(w)}</h2><p class="muted" style="margin-bottom:6px">🎯 ${WEEKS[w].goal}</p>
      <button class="btn small alt" data-res style="margin-bottom:10px">📚 এই সপ্তাহের সেরা ফ্রি রিসোর্স</button>
      <div class="days"></div>`);
    c.querySelector('[data-res]').onclick = () => openUrl(WEEKS[w].res[1]);
    c.querySelector('[data-res]').title = WEEKS[w].res[0];
    c.querySelector('[data-res]').textContent = '📚 ' + WEEKS[w].res[0];
    const grid = c.querySelector('.days');
    days.forEach(l => {
      const st = S.lessons[l.day], un = isUnlocked(l.day), dn = isDone(l.day);
      const b = document.createElement('button');
      b.className = 'day' + (dn ? ' done' : '') + (!un ? ' locked' : '') + (l.day === nd && !dn ? ' today' : '') + (l.type ? ' special' : '');
      const icon = l.type === 'review' ? '📝' : l.type === 'final' ? '🏆' : l.type === 'weakness' ? '🛠️' : VIDEOS[l.day] ? '🎬' : '';
      b.innerHTML = `<span class="n">${icon} দিন ${bn(l.day)}</span><span class="t">${esc(l.title)}</span><span class="s">${dn && st.total ? `${pct(st.score, st.total) >= 80 ? '🟢' : pct(st.score, st.total) >= 60 ? '🟡' : '🔴'} ${bn(pct(st.score, st.total))}%` : un ? '▶' : '🔒'}</span>`;
      b.onclick = () => un ? go('lesson', { day: l.day }) : toast('আগের দিনের লেসন শেষ করুন (অথবা “আরও” থেকে সব আনলক করুন)');
      grid.appendChild(b);
    });
  });
};

// ---------- LESSON ----------
ROUTES.lesson = ({ day }) => {
  const L = BY_DAY[day];
  setTitle(`দিন ${bn(day)}`);
  if (L.type) return specialDay(L);
  const st = S.lessons[day] || (S.lessons[day] = { done: false });
  st.started = true; save();
  if (!st.flow) st.flow = { phase: 'intro', i: 0, firstTry: 0, att: {} };
  const flow = st.flow;
  if (!flow.att) flow.att = {};
  // an assessment that was started but not finished: go straight back to it
  S.lastDay = day;
  if (flow.phase === 'quiz' && flow.quiz && !flow.quiz.recorded) return go('quiz', flow.quiz, { replace: true });
  if (flow.phase === 'quiz') { st.flow = { phase: 'intro', i: 0, firstTry: 0, att: {} }; return ROUTES.lesson({ day }); }
  const steps = L.steps;
  const V = VIDEOS[day];
  const afterSteps = () => V ? 'video' : 'media';

  function draw() {
    view.innerHTML = '';
    const total = steps.length + 3 + (V ? 1 : 0);
    const at = flow.phase === 'intro' ? 0 : flow.phase === 'step' ? flow.i + 1 : flow.phase === 'video' ? steps.length + 1 : flow.phase === 'media' ? steps.length + 1 + (V ? 1 : 0) : total - 1;
    h(`<div class="steps-dots">${Array.from({ length: total }, (_, k) => `<i class="${k <= at ? 'on' : ''}"></i>`).join('')}</div>`);
    if (flow.phase === 'intro') {
      const c = card(`<span class="chip">${DOMAINS[L.domain].name}</span><h1 style="margin-top:6px">${esc(L.title)}</h1><p>${esc(L.intro)}</p>
        <p class="muted">আজ ${bn(steps.length)}টি ছোট ধাপ। প্রতিটি পয়েন্টে 🖼️ ছবি, ▶️ ভিডিও, 🔊 অডিও আর 🤔 “বুঝি নাই” বাটন আছে। প্রতিটি ধাপের পর একটি প্রশ্ন।${V ? ` তারপর <b>🎬 বাধ্যতামূলক ভিডিও</b> ও ভিডিও টেস্ট।` : ''} শেষে অনুশীলন, সারাংশ ও ${bn(L.quiz.length)} প্রশ্নের অ্যাসেসমেন্ট।</p>
        ${V ? `<div class="tip">🎬 আজকের বাধ্যতামূলক ভিডিও: <b>${esc(V.title)}</b> (~${V.minutes} মিনিট)</div>` : ''}
        ${st.done ? `<p class="chip ok">আগের সেরা স্কোর: ${bn(pct(st.score, st.total))}%</p>` : ''}
        <button class="btn block" id="b">ধাপ ১ শুরু →</button>`);
      c.querySelector('#b').onclick = () => { flow.phase = 'step'; flow.i = 0; save(); draw(); };
    } else if (flow.phase === 'step') drawStep();
    else if (flow.phase === 'video') drawVideo();
    else if (flow.phase === 'videoquiz') drawVideoQuiz();
    else if (flow.phase === 'media') drawMedia();
    else if (flow.phase === 'summary') drawSummary();
    window.scrollTo(0, 0);
  }

  function drawStep() {
    const [title, html, q, opts, a, alt, dg] = steps[flow.i];
    const c = card(`<div class="row between"><span class="muted">ধাপ ${bn(flow.i + 1)} / ${bn(steps.length)}</span><button class="btn small alt" id="spk">🔊 শুনুন</button></div>
      <h2 style="margin-top:6px">${esc(title)}</h2><div class="lesson-body">${html}</div>${dg && DIAGRAMS[dg] ? `<div class="diagram">${DIAGRAMS[dg]}</div>` : ''}`);
    c.querySelector('#spk').onclick = e => speak(title + '। ' + html, e.target);
    renderPoints(day, flow.i, L);
    const qc = card(`<div class="muted">✋ বোঝা গেল কিনা দেখি —</div><div class="q">${esc(q)}</div><div class="opts"></div><div id="fb"></div>`);
    const order = shuffle(opts.map((t, k) => ({ t, k })));
    const box = qc.querySelector('.opts');
    let firstAttempt = !flow.att[flow.i];
    const solve = b => {
          b.classList.add('right'); box.querySelectorAll('.opt').forEach(x => x.disabled = true);
          qc.querySelector('#fb').innerHTML = `<div class="feedback good">✅ <b>সঠিক!</b> ${flow.i + 1 < steps.length ? 'পরের ধাপে যাই।' : 'সব ধাপ শেষ!'}</div><div class="spacer"></div><button class="btn block" id="nx">${flow.i + 1 < steps.length ? 'পরের ধাপ →' : V ? '🎬 বাধ্যতামূলক ভিডিও →' : 'ভিডিও, ছবি ও অনুশীলন →'}</button>`;
          qc.querySelector('#nx').onclick = () => { if (flow.i + 1 < steps.length) { flow.i++; } else flow.phase = afterSteps(); S.navScroll = 0; save(); draw(); };
    };
    order.forEach((o, idx) => {
      const b = document.createElement('button'); b.className = 'opt'; b.innerHTML = `<span class="k">${LETTERS[idx]}</span><span>${esc(o.t)}</span>`;
      b.onclick = () => {
        const ok = o.k === a;
        if (firstAttempt) { recordAnswer(`s${day}-${flow.i}`, L.domain, ok, 1); if (ok) { flow.firstTry++; addXP(10); } }
        firstAttempt = false;
        if (ok) flow.att[flow.i] = 'ok'; else if (!flow.att[flow.i]) flow.att[flow.i] = 'tried';
        if (ok) { solve(b); save(); return; }
        if (ok) {
          b.classList.add('right'); box.querySelectorAll('.opt').forEach(x => x.disabled = true);
          qc.querySelector('#fb').innerHTML = `<div class="feedback good">✅ <b>সঠিক!</b> ${flow.i + 1 < steps.length ? 'পরের ধাপে যাই।' : 'সব ধাপ শেষ!'}</div><div class="spacer"></div><button class="btn block" id="nx">${flow.i + 1 < steps.length ? 'পরের ধাপ →' : V ? '🎬 বাধ্যতামূলক ভিডিও →' : 'ভিডিও, ছবি ও অনুশীলন →'}</button>`;
          qc.querySelector('#nx').onclick = () => { if (flow.i + 1 < steps.length) { flow.i++; } else flow.phase = afterSteps(); save(); draw(); };
        } else {
          b.classList.add('wrong'); b.disabled = true;
          qc.querySelector('#fb').innerHTML = `<div class="feedback bad">❌ <b>ঠিক হয়নি — চলুন অন্যভাবে বুঝি:</b><p style="margin:6px 0 0">${alt}</p><button class="btn small alt" style="margin-top:8px" id="spk2">🔊 শুনুন</button><p class="muted" style="margin:8px 0 0">এবার আবার চেষ্টা করুন 👆</p></div>`;
          qc.querySelector('#spk2').onclick = e => speak(alt, e.target);
        }
        save();
      };
      box.appendChild(b);
      if (flow.att[flow.i] === 'ok' && o.k === a) solve(b);
    });
  }

  function drawVideo() {
    const vs = st.video || (st.video = { opened: false, done: false });
    const c = card(`<span class="chip bad">🎬 বাধ্যতামূলক</span><h2 style="margin-top:6px">${esc(V.title)}</h2>
      <p class="muted">⏱ প্রায় ${V.minutes} মিনিট · কোন ভিডিও বাছবেন: ${esc(V.pick)}</p>
      <h3>👀 দেখার সময় খেয়াল করুন (পরে এগুলো থেকে প্রশ্ন আসবে):</h3>
      <ol>${V.watch.map(w => `<li>${esc(w)}</li>`).join('')}</ol>
      <button class="btn block" id="open">▶️ YouTube-এ ভিডিও খুলুন</button><div class="spacer"></div>
      <button class="btn block gold" id="seen" ${vs.opened || vs.done ? '' : 'disabled'}>✅ ভিডিও দেখেছি — ভিডিও টেস্ট দিন (${bn(V.quiz.length)} প্রশ্ন)</button>
      <p class="muted center" id="hint" style="margin-top:6px">${vs.opened || vs.done ? '' : 'আগে ভিডিওটি খুলে দেখুন — তারপর টেস্ট চালু হবে।'}</p>`);
    c.querySelector('#open').onclick = () => { vs.opened = true; save(); openUrl(ytUrl(V.q)); c.querySelector('#seen').disabled = false; c.querySelector('#hint').textContent = 'দেখা শেষ হলে টেস্ট দিন।'; };
    c.querySelector('#seen').onclick = () => { flow.phase = 'videoquiz'; flow.vq = { i: 0, correct: 0 }; save(); draw(); };
  }

  function drawVideoQuiz() {
    if (!flow.vq) flow.vq = { i: 0, correct: 0 };
    const { i, correct } = flow.vq;
    view.innerHTML = '';
    if (i >= V.quiz.length) {
      st.video.done = true; st.video.score = correct; save();
      const pp = pct(correct, V.quiz.length);
      const c = card(`<div class="center"><div class="big-emoji">${pp >= 67 ? '🎬✅' : '🎬🔁'}</div><h2>ভিডিও টেস্ট: ${bn(correct)}/${bn(V.quiz.length)}</h2>
        <p class="muted">${pp >= 67 ? 'চমৎকার — আপনি মনোযোগ দিয়ে দেখেছেন!' : 'ভালো হয়নি — ভিডিওটা আরেকবার দেখে “খেয়াল করুন” তালিকা মিলিয়ে নিন।'} এই প্রশ্নগুলো সাপ্তাহিক রিভিউ ও ফাইনালেও আসবে।</p></div>
        <div class="grid2"><button class="btn alt" id="re">🔁 আবার দেখুন</button><button class="btn" id="go">এগিয়ে যান →</button></div>`);
      c.querySelector('#re').onclick = () => { flow.phase = 'video'; save(); draw(); };
      c.querySelector('#go').onclick = () => { flow.phase = 'media'; S.navScroll = 0; save(); draw(); };
      return;
    }
    const [q, opts, a, exp] = V.quiz[i];
    h(`<div class="row between" style="margin-top:12px"><span class="chip">🎬 ভিডিও টেস্ট</span><span class="muted">প্রশ্ন ${bn(i + 1)} / ${bn(V.quiz.length)}</span></div>`);
    const c = card(`<div class="q">${esc(q)}</div><div class="opts"></div><div id="fb"></div>`);
    const order = shuffle(opts.map((t, k) => ({ t, k })));
    const box = c.querySelector('.opts');
    order.forEach((o, idx) => {
      const b = document.createElement('button'); b.className = 'opt'; b.innerHTML = `<span class="k">${LETTERS[idx]}</span><span>${esc(o.t)}</span>`;
      b.onclick = () => {
        const ok = o.k === a;
        box.querySelectorAll('.opt').forEach((x, j) => { x.disabled = true; if (order[j].k === a) x.classList.add('right'); });
        if (!ok) b.classList.add('wrong');
        recordAnswer(`v${day}-${i}`, L.domain, ok, 1); if (ok) addXP(15);
        flow.vq = { i: i + 1, correct: correct + (ok ? 1 : 0) }; save();
        c.querySelector('#fb').innerHTML = `<div class="feedback ${ok ? 'good' : 'bad'}">${ok ? '✅ <b>সঠিক!</b>' : '❌ <b>ভুল।</b>'} ${esc(exp)}</div><div class="spacer"></div><button class="btn block" id="nx">পরের →</button>`;
        c.querySelector('#nx').onclick = () => draw();
      };
      box.appendChild(b);
    });
    window.scrollTo(0, 0);
  }

  function drawMedia() {
    const c = card(`<h2>🎬 আরও দেখুন</h2><p class="muted">পুরো বিষয়ের অতিরিক্ত ভিডিও ও ছবি — YouTube/Google-এ খুলবে (ইন্টারনেট লাগবে)।</p><div class="media-list"></div>`);
    const ml = c.querySelector('.media-list');
    L.media.forEach(([t, label, q]) => {
      const b = document.createElement('button'); b.className = 'link';
      b.innerHTML = `<span class="mi">${t === 'yt' ? '▶️' : '🖼️'}</span><span><b>${esc(label)}</b><br><span class="muted">${t === 'yt' ? 'YouTube ভিডিও' : 'Google ছবি'} · ${esc(q)}</span></span>`;
      b.onclick = () => openUrl(t === 'yt' ? ytUrl(q) : imgUrl(q));
      ml.appendChild(b);
    });
    const done = st.practiceDone;
    const p = card(`<h2>🏋️ ৫ মিনিটের অনুশীলন</h2><p>${esc(L.practice)}</p>
      <button class="btn block ${done ? 'ok' : 'gold'}" id="pd">${done ? '✔ অনুশীলন সম্পন্ন' : 'আমি অনুশীলনটি করেছি (+২০ XP)'}</button>`);
    p.querySelector('#pd').onclick = e => { if (!st.practiceDone) { st.practiceDone = true; addXP(20); save(); e.target.textContent = '✔ অনুশীলন সম্পন্ন'; e.target.className = 'btn block ok'; } };
    card(`<button class="btn block" id="nx">সারাংশ →</button>`).querySelector('#nx').onclick = () => { flow.phase = 'summary'; save(); draw(); };
  }

  function drawSummary() {
    const c = card(`<div class="row between"><h2>📌 আজকের সারাংশ (৩ বাক্যে)</h2><button class="btn small alt" id="spk">🔊</button></div>
      <ol>${L.summary.map(s => `<li>${esc(s)}</li>`).join('')}</ol>
      <p class="muted">ধাপের প্রশ্নে প্রথম চেষ্টায় সঠিক: <b>${bn(flow.firstTry)}/${bn(steps.length)}</b></p>
      <button class="btn block gold" id="qz">📝 অ্যাসেসমেন্ট শুরু (${bn(L.quiz.length)} প্রশ্ন)</button>`);
    c.querySelector('#spk').onclick = e => speak(L.summary.join('। '), e.target);
    c.querySelector('#qz').onclick = () => {
      const qs = L.quiz.map((q, i) => ({ qid: `q${day}-${i}`, day, domain: L.domain, q: q[0], opts: q[1], a: q[2], exp: q[3] }));
      flow.phase = 'quiz';
      flow.quiz = { title: `দিন ${bn(day)} অ্যাসেসমেন্ট`, kind: 'lesson', day, questions: shuffle(qs), stepFirst: flow.firstTry, stepTotal: steps.length };
      go('quiz', flow.quiz, { replace: true });
    };
  }
  draw();
};

// Concept cards: specific image, specific video, audio and "বুঝি নাই" for each point of a step
function renderPoints(day, si, L) {
  const pts = (POINTS[day] || [])[si];
  if (!pts || !pts.length) return;
  const c = card(`<h3>🔍 প্রতিটি পয়েন্ট — দেখুন, শুনুন, বুঝুন</h3><div class="pts"></div>`);
  const wrap = c.querySelector('.pts');
  pts.forEach(([label, img, yt, easy], k) => {
    const key = `${day}-${si}-${k}`;
    const d = document.createElement('div'); d.className = 'pt';
    d.innerHTML = `<div class="pt-h"><span class="pt-n">${bn(k + 1)}</span><b>${esc(label)}</b></div>
      <div class="pt-b"><button class="pbtn" data-i>🖼️ ছবি</button><button class="pbtn" data-v>▶️ ভিডিও</button><button class="pbtn" data-s>🔊</button><button class="pbtn warn" data-e>🤔 বুঝি নাই</button></div>
      <div class="pt-easy hide"></div>`;
    d.querySelector('[data-i]').onclick = () => { openUrl(imgUrl(img)); };
    d.querySelector('[data-v]').onclick = () => { openUrl(ytUrl(yt)); };
    d.querySelector('[data-s]').onclick = e => speak(label + '। ' + easy, e.target.closest('button'));
    d.querySelector('[data-e]').onclick = () => {
      const box = d.querySelector('.pt-easy');
      if (box.classList.contains('hide')) {
        const cf = S.confused[key] || (S.confused[key] = { day, label, n: 0 }); cf.n++; save();
        box.innerHTML = `<p style="margin:0 0 8px">💡 <b>সহজ ভাষায়:</b> ${esc(easy)}</p>
          <div class="row" style="flex-wrap:wrap;gap:6px"><button class="btn small alt" data-es>🔊 শুনুন</button><button class="btn small alt" data-ei>🖼️ ছবিতে দেখি</button><button class="btn small alt" data-ev>▶️ ভিডিওতে দেখি</button></div>
          <button class="btn small ghost" style="margin-top:8px" data-ec>😕 এখনও বুঝিনি → Claude টিউটরকে জিজ্ঞেস করুন</button>`;
        box.querySelector('[data-es]').onclick = e => speak(easy, e.target);
        box.querySelector('[data-ei]').onclick = () => openUrl(imgUrl(img));
        box.querySelector('[data-ev]').onclick = () => openUrl(ytUrl(yt));
        box.querySelector('[data-ec]').onclick = () => {
          const text = `আমি Knee arthroscopy শিখছি (দিন ${day}: ${L.title})। আমি “${label}” বিষয়টা বুঝতে পারছি না। এটা ৩ ভাবে বোঝাও: প্রথমে দৈনন্দিন জীবনের একটি সহজ উপমা দিয়ে, তারপর প্রতিটি ধাপসহ একটি উদাহরণ দিয়ে, তারপর কোনো জার্গন ছাড়া ২টি সহজ বাক্যে। মেডিকেল টার্মগুলো ইংরেজিতে লেখো, বাকিটা সহজ বাংলায়। প্রতিটির পর জিজ্ঞেস করো বুঝেছি কিনা। শেষে কোন ছবি বা ভিডিও (Google/YouTube-এ কী লিখে খুঁজব) দেখলে আরও ভালো বুঝব তা বলো।`;
          copyText(text); setTimeout(() => openUrl('https://claude.ai/new'), 400);
        };
        box.classList.remove('hide');
      } else box.classList.add('hide');
    };
    wrap.appendChild(d);
  });
}

function specialDay(L) {
  const c = card(`<span class="chip">${L.type === 'final' ? '🏆 ফাইনাল' : L.type === 'weakness' ? '🛠️ দুর্বলতা মেরামত' : '📝 সাপ্তাহিক রিভিউ'}</span>
    <h1 style="margin-top:6px">${esc(L.title)}</h1><p>${esc(L.intro)}</p><div id="extra"></div><button class="btn block gold" id="st">শুরু করুন</button>`);
  let qs = [];
  if (L.type === 'review') {
    const latest = L.week;
    const pickFrom = (arr, n) => { const wrongFirst = shuffle(arr).sort((a, b) => ((S.qstats[b.qid] || {}).wrong ? 1 : 0) - ((S.qstats[a.qid] || {}).wrong ? 1 : 0)); return wrongFirst.slice(0, n); };
    const cur = QBANK.filter(q => q.week === latest && q.day < L.day);
    const old = QBANK.filter(q => q.week < latest);
    qs = latest === 1 ? pickFrom(cur, 12) : pickFrom(cur, 8).concat(pickFrom(old, 4));
  } else if (L.type === 'weakness') {
    const rows = domainRows().filter(r => r.n > 0 && r.k !== 'case').sort((a, b) => a.p - b.p).slice(0, 3);
    const keys = rows.length ? rows.map(r => r.k) : ['menis', 'lig', 'safe'];
    c.querySelector('#extra').innerHTML = `<p><b>আজকের ফোকাস:</b> ${keys.map(k => { const r = domainRows().find(x => x.k === k); return `<span class="chip bad">${DOMAINS[k].name}${r && r.n ? ' ' + bn(r.p) + '%' : ''}</span>`; }).join('')}</p>`;
    const pool = QBANK.filter(q => keys.includes(q.domain));
    qs = shuffle(pool).sort((a, b) => ((S.qstats[b.qid] || {}).wrong ? 1 : 0) - ((S.qstats[a.qid] || {}).wrong ? 1 : 0)).slice(0, 12);
  } else {
    qs = shuffle(QBANK).slice(0, 25);
  }
  const sd = S.lessons[L.day] || (S.lessons[L.day] = { done: false });
  S.lastDay = L.day;
  if (sd.quiz && !sd.quiz.recorded && sd.quiz.state && sd.quiz.state.results.length) {
    const qz = sd.quiz;
    c.querySelector('#st').outerHTML = `<button class="btn block gold" id="cont">▶ চালিয়ে যান — প্রশ্ন ${bn(qz.state.results.length + 1)}/${bn(qz.questions.length)} থেকে</button><div class="spacer"></div><button class="btn block alt" id="st">নতুন করে শুরু</button>`;
    c.querySelector('#cont').onclick = () => go('quiz', qz);
  }
  c.querySelector('#st').onclick = () => { sd.quiz = { title: L.title, kind: L.type, day: L.day, questions: shuffle(qs).map(q => Object.assign({}, q)) }; go('quiz', sd.quiz); };
}

// ---------- QUIZ ENGINE ----------
ROUTES.quiz = (args) => {
  setTitle(args.title);
  const qs = args.questions;
  if (!args.state) args.state = { i: 0, results: [], answered: false };
  const st = args.state;
  if (args.kind === 'placement' && !args.adapt) attachPlacement(args);
  // the question was answered before the app was closed: move on to the next one
  while (st.results.length > st.i) { st.i++; if (args.kind === 'placement') args.adapt(st.results[st.i - 1].ok); }

  function draw() {
    view.innerHTML = '';
    if (st.i >= qs.length) return finish();
    const q = qs[st.i];
    h(`<div class="row between" style="margin-top:12px"><span class="muted">প্রশ্ন ${bn(st.i + 1)} / ${bn(qs.length)}</span><span class="chip">${(DOMAINS[q.domain] || {}).name || ''}</span></div>
       <div class="bar" style="margin-top:6px"><i style="width:${pct(st.i, qs.length)}%"></i></div>`);
    const c = card(`<div class="q">${esc(q.q)}</div><div class="opts"></div><div id="fb"></div>`);
    const order = q._order || (q._order = shuffle(q.opts.map((t, k) => ({ t, k }))));
    const box = c.querySelector('.opts');
    order.forEach((o, idx) => {
      const b = document.createElement('button'); b.className = 'opt'; b.innerHTML = `<span class="k">${LETTERS[idx]}</span><span>${esc(o.t)}</span>`;
      b.onclick = () => {
        const ok = o.k === q.a;
        box.querySelectorAll('.opt').forEach((x, j) => { x.disabled = true; if (order[j].k === q.a) x.classList.add('right'); });
        if (!ok) b.classList.add('wrong');
        st.results.push({ q, ok });
        if (args.kind !== 'placement') { recordAnswer(q.qid, q.domain, ok, 1); if (ok) addXP(15); }
        save();
        c.querySelector('#fb').innerHTML = `<div class="feedback ${ok ? 'good' : 'bad'}">${ok ? '✅ <b>সঠিক!</b>' : '❌ <b>ভুল।</b> সঠিক উত্তর সবুজ রঙে।'}${q.exp ? `<p style="margin:6px 0 0">${esc(q.exp)}</p>` : ''}</div><div class="spacer"></div><button class="btn block" id="nx">${st.i + 1 < qs.length ? 'পরের প্রশ্ন →' : 'ফলাফল দেখুন 🎉'}</button>`;
        c.querySelector('#nx').onclick = () => { st.i++; if (args.kind === 'placement') args.adapt(ok); S.navScroll = 0; save(); draw(); };
      };
      box.appendChild(b);
    });
  }

  function finish() {
    const c = st.results.filter(r => r.ok).length, n = st.results.length, p = pct(c, n);
    if (!args.recorded) {
      args.recorded = true;
      touchStreak();
      S.history.push({ t: Date.now(), kind: args.kind, day: args.day || null, c, n });
      if (args.kind === 'lesson' || ['review', 'weakness', 'final'].includes(args.kind)) {
        const prev = S.lessons[args.day] || {};
        const best = prev.done && prev.total && pct(prev.score, prev.total) > p ? { score: prev.score, total: prev.total } : { score: c, total: n };
        S.lessons[args.day] = Object.assign(prev, { done: true, started: true, ...best, date: Date.now(), firstDone: prev.firstDone || Date.now(), attempts: (prev.attempts || 0) + 1 });
        S.lessons[args.day].flow = null; S.lessons[args.day].quiz = null;
        if (args.stepTotal) { S.lessons[args.day].stepFirst = args.stepFirst; S.lessons[args.day].stepTotal = args.stepTotal; }
        addXP(50);
        award('first_lesson');
      }
      if (p === 100) award('perfect');
      if (args.kind === 'review' && p >= 70) { const bid = { 7: 'week1', 14: 'week2', 21: 'week3' }[args.day]; if (!S.badges[bid]) addXP(100); award(bid); }
      if (args.kind === 'revision' && p >= 80) award('comeback');
      if (args.kind === 'final') { S.finalPct = Math.max(S.finalPct || 0, p); if (p >= 80) { award('master'); addXP(200); S.certDate = Date.now(); } }
      save();
      if (p >= 70) celebrate();
    }
    resultView(args, c, n, p);
  }
  draw();
};

function resultView(args, c, n, p) {
  setTitle('ফলাফল');
  const msg = p >= 90 ? ['🏆', 'অসাধারণ! আপনি এই বিষয়ে মাস্টারি দেখাচ্ছেন।'] : p >= 75 ? ['🌟', 'খুব ভালো! আর একটু পরিশ্রমে নিখুঁত হবে।'] : p >= 60 ? ['👍', 'ভালো শুরু! ভুলগুলো নিচে দেখে নিন।'] : ['💪', 'চিন্তা নেই — ভুল থেকেই শেখা হয়। নিচের ব্যাখ্যা পড়ে আবার চেষ্টা করুন।'];
  const top = card(`<div class="center"><div class="ring"><canvas id="ring"></canvas></div>
    <h1 style="margin-top:8px">${msg[0]} ${bn(c)}/${bn(n)} সঠিক</h1><p class="muted">${msg[1]}</p></div>
    ${args.stepTotal ? `<p class="center muted">ধাপের প্রশ্নে প্রথম চেষ্টায়: ${bn(args.stepFirst)}/${bn(args.stepTotal)}</p>` : ''}`);
  chartRing(top.querySelector('#ring'), p);

  // per-domain in this quiz
  const by = {};
  args.state.results.forEach(r => { const d = by[r.q.domain] || (by[r.q.domain] = { c: 0, n: 0 }); d.n++; if (r.ok) d.c++; });
  const keys = Object.keys(by);
  if (keys.length > 1) {
    card(`<h3>এই টেস্টে বিষয়ভিত্তিক ফল</h3>` + keys.map(k => { const pp = pct(by[k].c, by[k].n); return `<div class="sw-item"><span style="flex:1">${DOMAINS[k].name}</span><div class="bar" style="flex:1"><i style="width:${pp}%"></i></div><span class="pct">${bn(pp)}%</span></div>`; }).join(''));
  }
  const wrong = args.state.results.filter(r => !r.ok);
  if (wrong.length) {
    card(`<h3>❗ যেগুলো ভুল হয়েছে — সহজ ভাষায় আবার</h3>` + wrong.map(r => `<div class="sw-item" style="display:block"><b>${esc(r.q.q)}</b><br><span class="chip ok">সঠিক: ${esc(r.q.opts[r.q.a])}</span>${r.q.exp ? `<div class="muted">${esc(r.q.exp)}</div>` : ''}</div>`).join('') +
      (args.kind !== 'placement' ? `<p class="tip" style="margin-top:10px">🔁 এই ${bn(wrong.length)}টি প্রশ্ন ৩ দিন পরে “রিভিশন কুইজ”-এ আবার আসবে।</p>` : ''));
  } else card(`<p class="center">🎯 সব উত্তর সঠিক! চমৎকার।</p>`);

  if (args.kind === 'final' && p >= 80) {
    card(`<div class="cert"><div class="seal">👑</div><h2>সার্টিফিকেট অব অ্যাচিভমেন্ট</h2><p>এই মর্মে প্রত্যয়ন করা যাচ্ছে যে</p><h1>ডাঃ ${esc(S.name)}</h1>
      <p>৩০ দিনের Knee arthroscopy প্রশিক্ষণ কোর্স সফলভাবে সম্পন্ন করেছেন<br>ফাইনাল স্কোর: <b>${bn(p)}%</b></p><p class="muted">${fmtDate(Date.now())} · আর্থ্রোস্কোপি মাস্টার — লেভেল ১ (তাত্ত্বিক)</p></div>
      <p class="muted center" style="margin-top:8px">📸 স্ক্রিনশট নিয়ে রাখুন। এটি আপনার শেখার অর্জন — অফিসিয়াল সার্জিক্যাল যোগ্যতা নয়।</p>`);
  } else if (args.kind === 'final') {
    card(`<p>সার্টিফিকেটের জন্য ৮০% লাগবে। “দুর্বলতা মেরামত” (দিন ২৯) আর রিভিশন কুইজ করে আবার চেষ্টা করুন — আপনি পারবেন! 💪</p>`);
  }

  const btns = card(`<div class="grid2"><button class="btn alt" id="again">🔄 আবার দিন</button><button class="btn" id="cont">${args.kind === 'placement' ? 'প্ল্যান দেখুন →' : 'এগিয়ে যান →'}</button></div>`);
  btns.querySelector('#again').onclick = () => {
    if (args.kind === 'placement') return go('placement', {}, { replace: true });
    if (args.kind === 'lesson' || BY_DAY[args.day] && BY_DAY[args.day].type) {
      const qs = args.questions.map(q => { const x = Object.assign({}, q); delete x._order; return x; });
      return go('quiz', { title: args.title, kind: args.kind, day: args.day, questions: shuffle(qs) }, { replace: true });
    }
    startRevision(true);
  };
  btns.querySelector('#cont').onclick = () => {
    if (args.kind === 'placement') return go('plan', {}, { reset: true });
    if (args.day && args.day < 30) return go('lesson', { day: args.day + 1 }, { reset: false, replace: true });
    go('home', {}, { reset: true });
  };
  if (args.kind === 'placement' && args.onResult) args.onResult(view);
}

function startRevision(replace) {
  const wrong = Object.keys(S.qstats).filter(k => S.qstats[k].wrong && k.startsWith('q')).sort((a, b) => S.qstats[a].due - S.qstats[b].due);
  let qs = wrong.map(k => QBANK.find(q => q.qid === k)).filter(Boolean).slice(0, 8);
  if (qs.length < 8) {
    const doneDays = Object.keys(S.lessons).filter(d => S.lessons[d].done).map(Number);
    const extra = shuffle(QBANK.filter(q => doneDays.includes(q.day) && !qs.includes(q)));
    qs = qs.concat(extra.slice(0, 8 - qs.length));
  }
  if (!qs.length) { toast('আগে অন্তত একটি লেসন শেষ করুন'); return; }
  go('quiz', { title: 'রিভিশন কুইজ', kind: 'revision', questions: shuffle(qs).map(q => Object.assign({}, q)) }, { replace: !!replace });
}

// ---------- PLACEMENT (adaptive) ----------
ROUTES.placement = () => {
  setTitle('লেভেল টেস্ট');
  {
    const c = card(`<div class="center"><div class="big-emoji">🧭</div><h1>আপনার আসল শুরুর লেভেল</h1></div>
      <p>১০টি প্রশ্ন, একটা একটা করে। সহজ দিয়ে শুরু — সঠিক হলে পরেরটা কঠিন, ভুল হলে একটু সহজ। শেষে জানবেন:</p>
      <ul><li>আপনার লেভেল সহজ ভাষায়</li><li>যে ৩টি বিষয় ভালো জানেন</li><li>সবচেয়ে বড় ৩টি ঘাটতি</li><li>৩০ দিনে কী পারবেন</li></ul>
      <p class="muted">না জানলে আন্দাজ না করে যেটা সবচেয়ে যুক্তিসঙ্গত মনে হয় সেটা বাছুন — এটা পরীক্ষা নয়, নিজেকে চেনা।</p>
      <button class="btn block gold" id="b">শুরু করুন</button>`);
    c.querySelector('#b').onclick = () => startPlacement();
  }
};
// The level test keeps its state (difficulty, questions used) inside args so it survives an app restart.
function placementPick(args) {
  const pool = PLACEMENT.map((p, i) => ({ qid: 'p' + i, q: p[0], opts: p[1], a: p[2], diff: p[3], domain: p[4], exp: '' }));
  for (let dd = 0; dd < 5; dd++) for (const s of [1, -1]) {
    const target = args.pdiff + dd * s;
    const c = shuffle(pool.filter(q => q.diff === target && !args.pused.includes(q.qid)));
    if (c.length) { args.pused.push(c[0].qid); return c[0]; }
  }
  return null;
}
function attachPlacement(args) {
  args.adapt = ok => {
    args.pdiff = Math.max(1, Math.min(5, args.pdiff + (ok ? 1 : -1)));
    if (args.questions.length < 10 && args.questions.length <= args.state.i) { const q = placementPick(args); if (q) args.questions.push(q); }
  };
  args.onResult = () => placementResult(args);
}
function startPlacement() {
  const args = { title: 'লেভেল টেস্ট', kind: 'placement', questions: [], pdiff: 2, pused: [] };
  args.questions.push(placementPick(args));
  attachPlacement(args);
  go('quiz', args, { replace: true });
}
function placementResult(args) {
  const res = args.state.results;
  const pts = res.reduce((s, r) => s + (r.ok ? r.q.diff : 0), 0);
  const maxPts = res.reduce((s, r) => s + r.q.diff, 0) || 1;
  const p = pct(pts, maxPts);
  const level = p >= 80 ? 'অ্যাডভান্সড (Advanced) — তত্ত্বে শক্ত, এখন সূক্ষ্ম কৌশল ও সিদ্ধান্তে মনোযোগ দিন' : p >= 55 ? 'ইন্টারমিডিয়েট (Intermediate) — ভিত্তি আছে, Therapeutic অংশে ঘাটতি' : p >= 30 ? 'বেসিক (Basic) — কিছু মৌলিক জিনিস জানেন, কাঠামোবদ্ধ শেখা দরকার' : 'একদম শুরু (Beginner) — চিন্তা নেই, এই অ্যাপ ঠিক আপনার জন্য';
  const okD = [...new Set(res.filter(r => r.ok).map(r => r.q.domain))].slice(0, 3);
  const badD = [...new Set(res.filter(r => !r.ok).map(r => r.q.domain))].slice(0, 3);
  const goal = p >= 55 ? 'ACL Reconstruction ও Meniscus Repair-এর প্রতিটি ধাপ ও ঝুঁকি ব্যাখ্যা করা, কেস-ভিত্তিক সিদ্ধান্ত নেওয়া এবং ফাইনালে ৮৫%+' : 'নিজে একটি সম্পূর্ণ Systematic Diagnostic Arthroscopy ধাপে ধাপে বর্ণনা করা, সঠিক Portal বলা, Tear ও Cartilage Grade চেনা এবং ফাইনালে ৮০%+';
  if (!args.placed) {
    args.placed = true;
    S.placement = { pct: p, level: level.split(' — ')[0], levelFull: level, strengths: okD, gaps: badD, goal, date: Date.now() };
    if (!S.badges.placement) addXP(30);
    award('placement'); save();
  }
  const first = view.querySelector('.card');
  const c = document.createElement('section'); c.className = 'card';
  c.innerHTML = `<h2>🧭 আপনার লেভেল</h2><p><b>${level}</b></p>
    <p><b>✅ যা ভালো জানেন:</b><br>${okD.length ? okD.map(k => `<span class="chip ok">${DOMAINS[k].name}</span>`).join('') : '<span class="muted">এখনো নির্দিষ্ট করা যায়নি — শুরু থেকে গড়ে তুলব</span>'}</p>
    <p><b>⚠️ সবচেয়ে বড় ঘাটতি:</b><br>${badD.length ? badD.map(k => `<span class="chip bad">${DOMAINS[k].name}</span>`).join('') : '<span class="chip ok">বড় কোনো ঘাটতি পাওয়া যায়নি</span>'}</p>
    <p><b>🎯 ৩০ দিন পর আপনি পারবেন:</b> ${goal}</p>`;
  first.after(c);
}

// ---------- PROGRESS ----------
ROUTES.progress = () => {
  setTitle('অগ্রগতি ও বিশ্লেষণ');
  const { L } = levelOf(S.xp);
  card(`<div class="grid3">
      <div class="stat"><b>${L.icon}</b><span>${L.name}</span></div>
      <div class="stat"><b>${bn(S.xp)}</b><span>মোট XP</span></div>
      <div class="stat"><b>${bn(avgScore())}%</b><span>গড় স্কোর</span></div>
      <div class="stat"><b>${bn(doneCount())}</b><span>দিন সম্পন্ন</span></div>
      <div class="stat"><b>🔥${bn(S.streak.best || 0)}</b><span>সেরা ধারা</span></div>
      <div class="stat"><b>${bn(Object.values(S.dom).reduce((a, d) => a + d.n, 0))}</b><span>উত্তর দিয়েছেন</span></div>
    </div>`);
  card(journeyCard(false));
  const tc = card(timeCard(false) + `<h3 style="margin-top:14px">📅 গত ১৪ দিনে প্রতিদিন কত মিনিট</h3><div class="chart-box"><canvas></canvas></div>`);
  chartTime(tc.querySelector('canvas'));
  const ach = [];
  LEVELS.forEach(L => { if (S.levelDates[L.name] && L.min > 0) ach.push({ t: S.levelDates[L.name], icon: L.icon, name: `লেভেল: ${L.name}` }); });
  Object.keys(S.badges).forEach(k => BADGES[k] && ach.push({ t: S.badges[k], icon: BADGES[k].icon, name: BADGES[k].name }));
  if (S.placement) ach.push({ t: S.placement.date, icon: '🧭', name: `লেভেল টেস্ট: ${S.placement.level}` });
  ach.sort((a, b) => a.t - b.t);
  card(`<h3>🏆 অর্জনের তারিখ</h3>` + (ach.length ? `<div class="tl">${ach.map(a => `<div class="tli"><span class="tld">${fmtDate(a.t)}</span><span class="tlx">${a.icon}</span><span>${esc(a.name)}</span></div>`).join('')}</div>` : '<p class="muted">প্রথম লেসন শেষ করলেই এখানে তারিখসহ অর্জন দেখাবে।</p>'));

  if (!S.history.length) {
    card(`<div class="center"><div class="big-emoji">📈</div><p>প্রথম লেসন বা লেভেল টেস্ট শেষ করলেই এখানে সুন্দর চার্টে আপনার পারফরম্যান্স দেখাবে।</p></div>`);
  } else {
    const trend = card(`<h3>📈 স্কোরের ধারা</h3><p class="muted">প্রতিটি অ্যাসেসমেন্টের স্কোর · ড্যাশ লাইন = ৮০% লক্ষ্য</p><div class="chart-box"><canvas></canvas></div>`);
    chartTrend(trend.querySelector('canvas'));

    const sw = strengthsWeak();
    if (sw.rows.length >= 3) {
      const rc = card(`<h3>🕸️ বিষয়ভিত্তিক দক্ষতা</h3><p class="muted">যে বিষয়ে কমপক্ষে ৩টি উত্তর দিয়েছেন</p><div class="chart-box tall"><canvas></canvas></div>`);
      chartRadar(rc.querySelector('canvas'), sw.rows);
    }
    const allRows = domainRows().filter(r => r.n > 0).sort((a, b) => b.p - a.p);
    card(`<h3>💪 শক্তি ও ⚠️ দুর্বলতা</h3>` + allRows.map(r => `<div class="sw-item"><span style="flex:1.3">${r.p >= 75 ? '💪' : r.p < 65 ? '⚠️' : '➖'} ${r.name}</span><div class="bar" style="flex:1"><i style="width:${r.p}%;background:${r.p >= 75 ? 'var(--ok)' : r.p < 65 ? 'var(--danger)' : 'var(--gold)'}"></i></div><span class="pct">${bn(r.p)}%</span></div>`).join('') +
      (sw.weak.length ? `<div class="tip" style="margin-top:10px"><b>পরামর্শ:</b> ${sw.weak.map(r => { const ls = LESSONS.filter(l => l.domain === r.k && !l.type).map(l => `দিন ${bn(l.day)}`); return `${r.name} → ${ls.join(', ')} আবার পড়ুন`; }).join('; ')}। তারপর হোম থেকে রিভিশন কুইজ দিন।</div>` : ''));

    const lc = card(`<h3>📊 প্রতিদিনের স্কোর</h3><p class="muted">🟢 ৮০%+ · 🟡 ৬০–৭৯% · 🔴 ৬০% এর কম</p><div class="chart-box"><canvas></canvas></div>`);
    chartDays(lc.querySelector('canvas'));

    if (S.placement) {
      const now = totalAccuracy();
      card(`<h3>🧭 শুরু বনাম এখন</h3><div class="grid2"><div class="stat"><b>${bn(S.placement.pct)}%</b><span>লেভেল টেস্ট (${fmtDate(S.placement.date)})</span></div><div class="stat"><b>${bn(now)}%</b><span>এখনকার সামগ্রিক নির্ভুলতা</span></div></div>
        <p class="muted" style="margin-top:8px">${now > S.placement.pct ? `আপনি ${bn(now - S.placement.pct)} পয়েন্ট উন্নতি করেছেন! 🚀` : 'নিয়মিত চালিয়ে যান — উন্নতি চার্টে দেখা যাবে।'}</p>`);
    }
  }
  const conf = Object.keys(S.confused || {}).map(k => S.confused[k]).sort((a, b) => b.n - a.n).slice(0, 8);
  if (conf.length) {
    const cc = card(`<h3>🤔 যে পয়েন্টগুলো বুঝতে কষ্ট হয়েছে</h3><p class="muted">“বুঝি নাই” চেপেছিলেন — এগুলো আবার দেখুন, ছবি ও ভিডিও সহ।</p>` +
      conf.map((x, i) => `<div class="sw-item"><span style="flex:1">${esc(x.label)} <span class="muted">· দিন ${bn(x.day)}</span></span><span class="chip bad">${bn(x.n)} বার</span><button class="btn small alt" data-d="${x.day}">খুলুন</button></div>`).join(''));
    cc.querySelectorAll('[data-d]').forEach(b => b.onclick = () => go('lesson', { day: +b.dataset.d }));
  }
  if (S.practice.length) {
    const pc = card(`<h3>🏋️ Box trainer অনুশীলন — সময়</h3><p class="muted">সময় যত কমবে, দক্ষতা তত বাড়ছে</p><div class="chart-box"><canvas></canvas></div>`);
    chartPractice(pc.querySelector('canvas'));
  }
  card(`<h3>🏅 ব্যাজ (${bn(Object.keys(S.badges).length)}/${bn(Object.keys(BADGES).length)})</h3><div class="badges">` +
    Object.keys(BADGES).map(k => `<div class="badge ${S.badges[k] ? '' : 'off'}"><span class="bi">${BADGES[k].icon}</span><b>${BADGES[k].name}</b><br><span class="muted">${BADGES[k].desc}</span></div>`).join('') + '</div>');
};

// ---------- charts ----------
function baseOpts() {
  Chart.defaults.font.family = "'Hind Siliguri', sans-serif";
  Chart.defaults.color = cssVar('--muted');
  Chart.defaults.borderColor = cssVar('--line');
  return { responsive: true, maintainAspectRatio: false, animation: { duration: 700 } };
}
function chartRing(cv, p) {
  baseOpts();
  charts.push(new Chart(cv, { type: 'doughnut', data: { datasets: [{ data: [p, 100 - p], backgroundColor: [p >= 80 ? cssVar('--ok') : p >= 60 ? cssVar('--gold') : cssVar('--danger'), cssVar('--surface2')], borderWidth: 0 }] },
    options: { cutout: '74%', plugins: { legend: { display: false }, tooltip: { enabled: false } }, responsive: true, maintainAspectRatio: true },
    plugins: [{ id: 'c', afterDraw(ch) { const { ctx, chartArea: a } = ch; ctx.save(); ctx.font = "700 26px 'Hind Siliguri'"; ctx.fillStyle = cssVar('--text'); ctx.textAlign = 'center'; ctx.textBaseline = 'middle'; ctx.fillText(bn(p) + '%', (a.left + a.right) / 2, (a.top + a.bottom) / 2); ctx.restore(); } }] }));
}
const KIND_BN = { lesson: 'লেসন', review: 'রিভিউ', weakness: 'দুর্বলতা', final: 'ফাইনাল', revision: 'রিভিশন', placement: 'লেভেল টেস্ট' };
function chartTrend(cv) {
  const o = baseOpts();
  const hs = S.history.slice(-30);
  const data = hs.map(x => pct(x.c, x.n));
  charts.push(new Chart(cv, { type: 'line', data: { labels: hs.map(x => x.day ? `দিন ${bn(x.day)}` : KIND_BN[x.kind]), datasets: [
    { label: 'স্কোর %', data, borderColor: cssVar('--brand2'), backgroundColor: 'rgba(42,120,214,.14)', fill: true, tension: .35, pointRadius: 4, pointBackgroundColor: data.map(v => v >= 80 ? cssVar('--ok') : v >= 60 ? cssVar('--gold') : cssVar('--danger')) },
    { label: 'লক্ষ্য ৮০%', data: hs.map(() => 80), borderColor: cssVar('--gold'), borderDash: [6, 5], pointRadius: 0, borderWidth: 1.5 }] },
    options: { ...o, scales: { y: { min: 0, max: 100, ticks: { callback: v => bn(v) + '%' } }, x: { ticks: { maxRotation: 0, autoSkip: true } } }, plugins: { legend: { display: false }, tooltip: { callbacks: { label: c => ` ${bn(c.parsed.y)}%` } } } } }));
}
function chartRadar(cv, rows) {
  const o = baseOpts();
  charts.push(new Chart(cv, { type: 'radar', data: { labels: rows.map(r => r.name), datasets: [{ label: 'নির্ভুলতা %', data: rows.map(r => r.p), borderColor: cssVar('--accent'), backgroundColor: 'rgba(31,184,154,.22)', pointBackgroundColor: rows.map(r => r.color), pointRadius: 4 }] },
    options: { ...o, scales: { r: { min: 0, max: 100, ticks: { stepSize: 25, backdropColor: 'transparent', callback: v => bn(v) }, pointLabels: { font: { size: 11 } }, grid: { color: cssVar('--line') }, angleLines: { color: cssVar('--line') } } }, plugins: { legend: { display: false } } } }));
}
function chartDays(cv) {
  const o = baseOpts();
  const days = Array.from({ length: 30 }, (_, i) => i + 1);
  const vals = days.map(d => S.lessons[d] && S.lessons[d].done && S.lessons[d].total ? pct(S.lessons[d].score, S.lessons[d].total) : null);
  charts.push(new Chart(cv, { type: 'bar', data: { labels: days.map(bn), datasets: [{ data: vals, backgroundColor: vals.map(v => v == null ? 'transparent' : v >= 80 ? cssVar('--ok') : v >= 60 ? cssVar('--gold') : cssVar('--danger')), borderRadius: 5 }] },
    options: { ...o, scales: { y: { min: 0, max: 100, ticks: { callback: v => bn(v) + '%' } }, x: { ticks: { autoSkip: true, maxRotation: 0 } } }, plugins: { legend: { display: false }, tooltip: { callbacks: { title: c => `দিন ${c[0].label}: ${BY_DAY[c[0].dataIndex + 1].title}`, label: c => ` ${bn(c.parsed.y)}%` } } } } }));
}
function chartTime(cv) {
  const o = baseOpts();
  const days = Array.from({ length: 14 }, (_, i) => Date.now() - (13 - i) * DAY_MS);
  const vals = days.map(t => Math.round((S.time.days[todayKey(t)] || 0) / 60));
  charts.push(new Chart(cv, { type: 'bar', data: { labels: days.map(t => fmtDate(t)), datasets: [
    { label: 'মিনিট', data: vals, backgroundColor: vals.map(v => v >= 30 ? cssVar('--ok') : v > 0 ? cssVar('--brand2') : 'transparent'), borderRadius: 5 },
    { type: 'line', label: 'লক্ষ্য ৩০ মিনিট', data: days.map(() => 30), borderColor: cssVar('--gold'), borderDash: [6, 5], pointRadius: 0, borderWidth: 1.5 }] },
    options: { ...o, scales: { y: { beginAtZero: true, suggestedMax: 40, ticks: { callback: v => bn(v) } }, x: { ticks: { maxRotation: 0, autoSkip: true } } }, plugins: { legend: { display: false }, tooltip: { callbacks: { label: c => ` ${bn(c.parsed.y)} মিনিট` } } } } }));
}
function chartPractice(cv) {
  const o = baseOpts();
  const drills = [...new Set(S.practice.map(p => p.drill))];
  const palette = ['#2a78d6', '#1baf8f', '#eb6834', '#8f5ae0', '#e04f8f'];
  charts.push(new Chart(cv, { type: 'line', data: { labels: S.practice.map((_, i) => bn(i + 1)), datasets: drills.map((d, k) => ({ label: d, data: S.practice.map(p => p.drill === d ? p.sec : null), spanGaps: true, borderColor: palette[k % 5], backgroundColor: palette[k % 5], tension: .3 })) },
    options: { ...o, scales: { y: { beginAtZero: true, ticks: { callback: v => bn(v) + 's' } } }, plugins: { legend: { position: 'bottom' } } } }));
}

// ---------- TUTOR ----------
ROUTES.tutor = () => {
  setTitle('Claude AI টিউটর');
  card(`<h2>🤖 ব্যক্তিগত AI টিউটর</h2>
    <p>এই অ্যাপের পাশাপাশি <b>claude.ai</b>-তে একটি চ্যাট খুলুন এবং পুরো ৩০ দিন <b>একই চ্যাট</b> ব্যবহার করুন — তাহলে সে আপনার লেভেল ও ভুলগুলো মনে রাখবে। ফ্রি প্ল্যানেই যথেষ্ট।</p>
    <ol><li>প্রম্পট কপি করুন</li><li>Claude খুলে পেস্ট করুন</li><li>[ব্র্যাকেট] অংশ নিজের তথ্য দিয়ে বদলান</li></ol>
    <p class="tip">⚠️ Claude-ও ভুল করতে পারে — চিকিৎসা সংক্রান্ত গুরুত্বপূর্ণ তথ্য অফিসিয়াল সোর্স বা সিনিয়রের সাথে মিলিয়ে নিন।</p>
    <button class="btn block" id="oc">claude.ai খুলুন ↗</button>`).querySelector('#oc').onclick = () => openUrl('https://claude.ai');
  const nd = nextDay();
  TUTOR_PROMPTS.forEach(p => {
    const text = p.text.replace('[নম্বর]', bn(nd)).replace('[অ্যাপের আজকের লেসনের নাম]', BY_DAY[nd].title).replace('[সংখ্যা]', bn(doneCount())).replace('[অ্যাপে দেখানো লেভেল]', levelOf(S.xp).L.name);
    const c = card(`<h3>${p.title}</h3><span class="chip">কখন: ${p.when}</span><div class="prompt">${esc(text)}</div><div class="grid2"><button class="btn small alt" data-c>📋 কপি</button><button class="btn small" data-o>কপি + Claude খুলুন</button></div>`);
    c.querySelector('[data-c]').onclick = () => copyText(text);
    c.querySelector('[data-o]').onclick = () => { copyText(text); setTimeout(() => openUrl('https://claude.ai/new'), 400); };
  });
};

// ---------- MORE (practice log + settings) ----------
ROUTES.more = () => {
  setTitle('অনুশীলন ও সেটিংস');
  const DR = ['৬টি নম্বর ক্রমানুসারে ছোঁয়া', 'পুঁতি স্থানান্তর', 'রাবার ব্যান্ড পেগে', 'লাইন বরাবর কাটা'];
  const c = card(`<h2>🏋️ Box trainer অনুশীলন লগ</h2><p class="muted">দিন ২৬ দেখে Box trainer বানান। প্রতিবার সময় লিখুন — অগ্রগতি চার্টে দেখাবে।</p>
    <label class="l">Drill</label><select class="field" id="dr">${DR.map(d => `<option>${d}</option>`).join('')}</select>
    <div class="grid2"><div><label class="l">সময় (সেকেন্ড)</label><input class="field" id="sec" type="number" inputmode="numeric" min="1"></div><div><label class="l">ভুলের সংখ্যা</label><input class="field" id="err" type="number" inputmode="numeric" min="0" value="0"></div></div>
    <button class="btn block" id="add">যোগ করুন</button>
    <div id="plog" style="margin-top:10px"></div>`);
  const renderLog = () => { c.querySelector('#plog').innerHTML = S.practice.slice(-6).reverse().map(p => `<div class="sw-item"><span style="flex:1">${p.drill}</span><span class="muted">${fmtDate(p.t)}</span><b>${bn(p.sec)}s · ${bn(p.err)}✗</b></div>`).join('') || '<p class="muted">এখনো কোনো এন্ট্রি নেই।</p>'; };
  renderLog();
  c.querySelector('#add').onclick = () => {
    const sec = +$('#sec').value, err = +$('#err').value || 0;
    if (!sec) { toast('সময় লিখুন'); return; }
    const drill = $('#dr').value;
    const prev = S.practice.filter(p => p.drill === drill).map(p => p.sec);
    S.practice.push({ t: Date.now(), drill, sec, err }); addXP(15); touchStreak();
    if (S.practice.length >= 5) award('practice5');
    save(); renderLog(); $('#sec').value = '';
    if (prev.length && sec < Math.min(...prev)) { celebrate(); toast('🏆 নতুন ব্যক্তিগত রেকর্ড!'); } else toast('সংরক্ষিত ✔ +১৫ XP');
  };

  const s = card(`<h2>⚙️ সেটিংস</h2>
    <label class="l">নাম</label><input class="field" id="nm" value="${esc(S.name)}">
    <label class="l">থিম</label><select class="field" id="th"><option value="auto">ফোন অনুযায়ী</option><option value="light">লাইট</option><option value="dark">ডার্ক</option></select>
    <label class="row" style="margin-bottom:12px"><input type="checkbox" id="ul" ${S.unlockAll ? 'checked' : ''} style="width:22px;height:22px"> সব লেসন আনলক করুন (নিজের মত ক্রমে পড়তে)</label>
    <button class="btn block" id="sv">সংরক্ষণ</button>`);
  s.querySelector('#th').value = S.theme;
  s.querySelector('#sv').onclick = () => { S.name = $('#nm').value.trim() || S.name; S.theme = $('#th').value; S.unlockAll = $('#ul').checked; applyTheme(); save(); toast('সংরক্ষিত ✔'); render(); };

  const b = card(`<h2>💾 ব্যাকআপ</h2><p class="muted">ফোন বদলালে বা অ্যাপ আনইনস্টলের আগে ব্যাকআপ কোড কপি করে কোথাও (যেমন নিজের ইমেইলে) রেখে দিন।</p>
    <div class="grid2"><button class="btn alt" id="ex">📋 ব্যাকআপ কপি</button><button class="btn alt" id="im">📥 রিস্টোর</button></div>
    <textarea class="field hide" id="imt" rows="4" placeholder="ব্যাকআপ কোড এখানে পেস্ট করুন" style="margin-top:10px"></textarea><button class="btn block hide" id="imgo">রিস্টোর করুন</button>`);
  b.querySelector('#ex').onclick = () => copyText(JSON.stringify(S));
  b.querySelector('#im').onclick = () => { $('#imt').classList.remove('hide'); $('#imgo').classList.remove('hide'); };
  b.querySelector('#imgo').onclick = () => { try { const d = JSON.parse($('#imt').value); if (!d || typeof d !== 'object' || !('lessons' in d)) throw 0; S = Object.assign(defaultState(), d); save(); applyTheme(); toast('রিস্টোর হয়েছে ✔'); go('home', {}, { reset: true }); } catch (e) { toast('কোডটি সঠিক নয়'); } };

  card(`<h2>ℹ️ অ্যাপ সম্পর্কে</h2><p class="muted">আর্থ্রোস্কোপি মাস্টার v১.৩ — অর্থোপেডিক ডাক্তারদের জন্য বাংলায় Knee arthroscopy-র ৩০ দিনের কাঠামোবদ্ধ কোর্স। কনটেন্ট শিক্ষামূলক; প্রকৃত রোগী ব্যবস্থাপনায় আপডেটেড গাইডলাইন ও অভিজ্ঞ সুপারভাইজারের নির্দেশনা অনুসরণ করুন।</p>
    <p class="muted">🔊 বাংলা অডিও না এলে: ফোনের Settings → Text-to-speech → Google Speech Services → বাংলা (বাংলাদেশ) ভয়েস ডাউনলোড করুন।</p>
    <button class="btn block alt" id="rs" style="color:var(--danger)">সব ডেটা মুছে নতুন করে শুরু</button>`).querySelector('#rs').onclick = () => {
    if (confirm('সত্যিই সব অগ্রগতি মুছে ফেলবেন? (আগে ব্যাকআপ নিন)')) { S = defaultState(); save(); applyTheme(); go('home', {}, { reset: true }); }
  };
};

// ---------- start ----------
// Saved copies of an unfinished quiz can exist both in the navigation stack and in the lesson;
// after a restart make them the same object again, keeping the one with more answers.
function relinkQuizzes() {
  stack.forEach(e => {
    if (e.name !== 'quiz' || !e.args.day) return;
    const L = S.lessons[e.args.day]; if (!L) return;
    const holder = e.args.kind === 'lesson' ? L.flow : L;
    if (!holder || !holder.quiz) return;
    const a = e.args, b = holder.quiz;
    const na = a.state ? a.state.results.length : 0, nb = b.state ? b.state.results.length : 0;
    const keep = na >= nb ? a : b;
    e.args = keep; holder.quiz = keep;
  });
}
function resume() {
  try {
    if (S.name && Array.isArray(S.nav) && S.nav.length && S.nav.every(e => e && ROUTES[e.name])) {
      const y = S.navScroll || 0;
      stack = S.nav; relinkQuizzes(); S.nav = stack;
      render();
      if (y) setTimeout(() => window.scrollTo(0, y), 60);
      const top = stack[stack.length - 1].name;
      if (top !== 'home') toast('▶ যেখানে ছিলেন, সেখান থেকেই শুরু হলো');
      return;
    }
  } catch (e) { console.warn('resume failed', e); }
  go('home', {}, { reset: true });
}
resume();
})();
