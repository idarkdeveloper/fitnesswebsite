/* Mizan Planner: habits that grow a garden, water, calendar, goals and a journal.
   Everything is saved on this device (localStorage); nothing is sent anywhere. */
(() => {
  'use strict';
  const KEY = 'mizan_planner_v1';
  const $ = (s, r = document) => r.querySelector(s);
  const esc = (s) => String(s ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const pad = (n) => String(n).padStart(2, '0');
  const dayKey = (d = new Date()) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  const fromKey = (k) => { const [y, m, d] = k.split('-').map(Number); return new Date(y, m - 1, d); };
  const addDays = (k, n) => { const d = fromKey(k); d.setDate(d.getDate() + n); return dayKey(d); };
  const fmt = (k, o) => fromKey(k).toLocaleDateString('en-GB', o);
  const fmtLong = (k) => fmt(k, { weekday: 'long', day: 'numeric', month: 'long' });
  const fmtShort = (k) => fmt(k, { weekday: 'short', day: 'numeric', month: 'short' });
  const uid = () => Math.random().toString(36).slice(2, 9);
  const clamp = (v, a, b) => Math.min(b, Math.max(a, v));

  const TONES = ['#8ec5ee', '#f5b88a', '#c8a8f4', '#8fcf9c', '#f29bb4', '#f3d98b'];
  const MOODS = ['Rough', 'Low', 'Okay', 'Good', 'Great'];
  const MOOD_TONE = ['#8f86a8', '#a9a0c8', '#e6c98f', '#f5b88a', '#f29a6b'];
  const LEVELS = ['Seed', 'Sprout', 'Seedling', 'Sapling', 'Young tree', 'Grove', 'Thicket', 'Woodland', 'Wildwood', 'Forest'];

  const starter = () => ({
    name: '',
    habits: [
      { id: 'water', name: 'Drink water', target: 8, unit: 'glasses' },
      { id: uid(), name: 'Move for 30 minutes', target: 1, unit: '' },
      { id: uid(), name: 'Read', target: 20, unit: 'pages', step: 5 },
      { id: uid(), name: 'Sleep 8 hours', target: 1, unit: '' },
    ],
    log: {}, journal: {}, goals: [], events: [],
  });
  let state;
  try { state = { ...starter(), ...JSON.parse(localStorage.getItem(KEY) || 'null') }; } catch { state = starter(); }
  const save = () => { try { localStorage.setItem(KEY, JSON.stringify(state)); } catch { toast('Could not save: storage is full or blocked'); } };

  /* ---------- derived numbers ---------- */
  const val = (day, id) => (state.log[day] || {})[id] || 0;
  const prog = (day, h) => clamp(val(day, h.id) / h.target, 0, 1);
  const doneCount = (day) => state.habits.filter((h) => prog(day, h) >= 1).length;
  const anyDone = (day) => Object.values(state.log[day] || {}).some((v) => v > 0);
  function habitStreak(h) {
    let k = dayKey(), n = 0;
    if (prog(k, h) < 1) k = addDays(k, -1);
    while (prog(k, h) >= 1) { n++; k = addDays(k, -1); }
    return n;
  }
  function dayStreak() {
    let k = dayKey(), n = 0;
    if (!anyDone(k)) k = addDays(k, -1);
    while (anyDone(k)) { n++; k = addDays(k, -1); }
    return n;
  }
  /** 10 XP for each habit finished on a day, 5 for each journal entry. Worked out from the log, never stored. */
  function xp() {
    let x = 0;
    for (const day of Object.keys(state.log)) x += 10 * state.habits.filter((h) => prog(day, h) >= 1).length;
    x += 5 * Object.values(state.journal).filter((j) => j.mood != null || j.text).length;
    return x;
  }
  const levelOf = (x) => Math.floor(Math.sqrt(x / 40)) + 1;
  const levelFloor = (l) => 40 * (l - 1) * (l - 1);
  const levelName = (l) => LEVELS[Math.min(l, LEVELS.length) - 1];

  /* ---------- icons and drawings ---------- */
  const IC = {
    today: '<path d="M4 11.5 12 4l8 7.5V20h-5.5v-5h-5v5H4z"/>',
    calendar: '<rect x="4" y="5.5" width="16" height="14.5" rx="3"/><path d="M4 10h16M8.5 3.5v4M15.5 3.5v4"/>',
    goals: '<circle cx="12" cy="12" r="8.5"/><circle cx="12" cy="12" r="4.5"/><circle cx="12" cy="12" r="1" fill="currentColor"/>',
    journal: '<path d="M6 4h10a2 2 0 0 1 2 2v14H8a2 2 0 0 1-2-2zM6 17.5a2 2 0 0 1 2-2h10M10 8.5h5"/>',
    plus: '<path d="M12 5v14M5 12h14"/>', minus: '<path d="M5 12h14"/>',
    left: '<path d="m14.5 5-7 7 7 7"/>', right: '<path d="m9.5 5 7 7-7 7"/>',
    flame: '<path d="M12 21c-3.6 0-6-2.5-6-5.8 0-2.6 1.7-4.3 3-6 .9 1.3 1.5 1.9 2.2 2.2C11 8.5 11.8 5.5 14 3c.5 3.2 4 5.6 4 10.2 0 4.3-2.4 7.8-6 7.8z"/>',
    more: '<circle cx="5" cy="12" r="1.5" fill="currentColor"/><circle cx="12" cy="12" r="1.5" fill="currentColor"/><circle cx="19" cy="12" r="1.5" fill="currentColor"/>',
  };
  const icon = (n) => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${IC[n]}</svg>`;

  /** A mood face drawn in SVG: the mouth curve carries the mood (0 rough … 4 great). */
  function face(m, tone = MOOD_TONE[m]) {
    const c = [-5, -2.5, 0, 3, 5.5][m];
    return `<svg viewBox="0 0 36 36" aria-hidden="true"><circle cx="18" cy="18" r="16" fill="${tone}"/><circle cx="12.5" cy="15" r="1.8" fill="#2a1f37"/><circle cx="23.5" cy="15" r="1.8" fill="#2a1f37"/><path d="M11.5 ${23 - c / 2} Q18 ${23 + c} 24.5 ${23 - c / 2}" stroke="#2a1f37" stroke-width="2" fill="none" stroke-linecap="round"/></svg>`;
  }

  /** One plant per habit. It grows with progress and only blooms when the habit is done. */
  function flower(i, x, p, tone, just) {
    const g = 250, h = 30 + 50 * p, top = g - h, sway = (i % 2 ? 1 : -1) * 6;
    const stem = `<path d="M${x} ${g} Q${x + sway} ${g - h / 2} ${x} ${top}" stroke="#5fae78" stroke-width="3.5" fill="none" stroke-linecap="round"/>
      <path d="M${x} ${g - h * 0.35} q-13 -3 -16 -14 q13 1 16 14zM${x} ${g - h * 0.55} q12 -4 14 -14 q-12 2 -14 14z" fill="#6fbf86"/>`;
    let head;
    if (p < 1) head = `<ellipse cx="${x}" cy="${top - 5}" rx="${5 + 3 * p}" ry="${8 + 3 * p}" fill="${p > 0 ? tone : '#7fbf8f'}" opacity="${0.55 + 0.45 * p}"/>`;
    else if (i % 4 === 0) head = Array.from({ length: 9 }, (_, k) => `<ellipse cx="${x}" cy="${top - 13}" rx="5" ry="12" fill="${tone}" transform="rotate(${k * 40} ${x} ${top})"/>`).join('') + `<circle cx="${x}" cy="${top}" r="6.5" fill="#f3d98b"/>`;
    else if (i % 4 === 1) head = `<path d="M${x - 13} ${top - 20} q4 6 8.5 1 q4.5 -9 4.5 -9 q0 0 4.5 9 q4.5 5 8.5 -1 q3 26 -13 28 q-16 -2 -13 -28z" fill="${tone}"/>`;
    else if (i % 4 === 2) head = [0, 1, 2, 3, 4].map((k) => `<ellipse cx="${x + (k % 2 ? 6 : -6)}" cy="${top + 4 - k * -9 - 30}" rx="7" ry="6" fill="${tone}" opacity="${1 - k * 0.08}"/>`).join('') + `<ellipse cx="${x}" cy="${top - 34}" rx="5" ry="7" fill="${tone}"/>`;
    else head = [0, 72, 144, 216, 288].map((a) => `<circle cx="${x}" cy="${top - 10}" r="8.5" fill="${tone}" transform="rotate(${a} ${x} ${top})"/>`).join('') + `<circle cx="${x}" cy="${top}" r="5" fill="#2a1f37"/>`;
    return `<g class="flower${just ? ' just' : ''}" style="--ox:${x}px">${stem}${head}</g>`;
  }

  /** The garden: the sky follows the real time of day; flowers follow today's habits. */
  function garden(day, justId) {
    const hr = new Date().getHours();
    const sky = hr < 5 || hr >= 20 ? ['#1d1a3d', '#3a2d63', '#5a4580'] : hr < 8 ? ['#3a3672', '#b0789f', '#f6c7a0'] : hr < 17 ? ['#27568f', '#6fa5d8', '#d6e9f2'] : ['#3b3072', '#b56c95', '#f5b88a'];
    const night = hr < 5 || hr >= 20, dusk = hr >= 17 && hr < 20;
    const n = state.habits.length, W = innerWidth < 860 ? 420 : 800, s = W / 800;
    const flowers = state.habits.map((h, i) => flower(i, n === 1 ? W / 2 : 46 + i * ((W - 92) / (n - 1)), prog(day, h), TONES[i % TONES.length], h.id === justId)).join('');
    const stars = night ? Array.from({ length: 34 }, (_, i) => `<circle cx="${(i * 197) % W}" cy="${(i * 71) % 150}" r="${i % 3 ? 1 : 1.6}" fill="#fff" opacity="${0.35 + (i % 5) * 0.12}"/>`).join('') : '';
    const orb = night ? `<circle cx="${W - 90}" cy="150" r="20" fill="#f4edf8"/><circle cx="${W - 97}" cy="145" r="4" fill="#d8cfe6"/><circle cx="${W - 84}" cy="156" r="3" fill="#d8cfe6"/>`
      : `<circle cx="${dusk ? W - 80 : hr < 8 ? 90 : W - 110}" cy="${dusk || hr < 8 ? 178 : 140}" r="${dusk || hr < 8 ? 40 : 24}" fill="${dusk || hr < 8 ? '#ffd7a8' : '#fff3c4'}" opacity="0.95"/>`;
    return `<svg viewBox="0 0 ${W} 300" preserveAspectRatio="xMidYMax meet" style="background:${sky[0]}" role="img" aria-label="Your garden: ${doneCount(day)} of ${n} habits in bloom">
      <defs><linearGradient id="sky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${sky[0]}"/><stop offset="0.42" stop-color="${sky[0]}"/><stop offset="0.7" stop-color="${sky[1]}"/><stop offset="1" stop-color="${sky[2]}"/></linearGradient></defs>
      <rect width="${W}" height="300" fill="url(#sky)"/>${stars}${orb}
      <path d="M0 196 Q${170 * s} 150 ${360 * s} 186 T${W} 168 V300 H0z" fill="${night ? '#3b3466' : '#8f7fb8'}" opacity="0.75"/>
      <g fill="${night ? '#2b2850' : '#5d5a8c'}">${[40, 96, 132, 560, 610, 700, 742].map((x, i) => `<path d="M${Math.round(x * s)} ${196 - (i % 3) * 4} l10 -30 l10 30z"/>`).join('')}</g>
      <g transform="translate(${Math.round(652 * s)} 168)"><path d="M0 14 l16 -14 l16 14z" fill="#3a2c48"/><rect x="3" y="14" width="26" height="16" fill="#4a3a5a"/><rect x="13" y="19" width="7" height="8" fill="${night || dusk ? '#ffd58a' : '#cfe3f2'}"/></g>
      <path d="M0 232 Q${200 * s} 204 ${420 * s} 226 T${W} 214 V300 H0z" fill="${night ? '#27324a' : '#4f7f6a'}"/>
      <path d="M0 256 Q${260 * s} 238 ${520 * s} 252 T${W} 246 V300 H0z" fill="${night ? '#1e2a3c' : '#3f6b5a'}"/>
      ${flowers}</svg>`;
  }

  /** The tree grows a fuller canopy with each level. */
  function tree(level) {
    const leaves = Math.min(70, 6 + level * 7), tones = ['#8fcf9c', '#f6c9d6', '#6fb884', '#fbe3ea', '#a9dbb3'];
    let s = 7; const rnd = () => { s = (s * 9301 + 49297) % 233280; return s / 233280; };
    const canopy = Array.from({ length: leaves }, (_, i) => {
      const a = rnd() * Math.PI * 2, r = Math.sqrt(rnd()) * (34 + Math.min(level, 10) * 5);
      return `<ellipse cx="${(140 + Math.cos(a) * r * 1.25).toFixed(1)}" cy="${(96 + Math.sin(a) * r * 0.8).toFixed(1)}" rx="${9 + (i % 3) * 2}" ry="${7 + (i % 2) * 2}" fill="${tones[i % tones.length]}" transform="rotate(${(rnd() * 90).toFixed(0)} 140 96)"/>`;
    }).join('');
    return `<svg viewBox="0 0 280 230" role="img" aria-label="Your tree at level ${level}">
      <ellipse cx="140" cy="210" rx="104" ry="16" fill="#3f6b5a"/>
      <path d="M132 210 C134 170 128 150 136 118 L146 118 C150 150 146 170 150 210z" fill="#7a5340"/>
      <path d="M138 140 Q112 120 104 98 M144 132 Q168 116 178 96" stroke="#7a5340" stroke-width="6" fill="none" stroke-linecap="round"/>
      ${canopy}</svg>`;
  }

  function glass(v, target) {
    const p = clamp(v / target, 0, 1), top = 196 - 150 * p;
    return `<svg viewBox="0 0 200 220" role="img" aria-label="${v} of ${target} glasses">
      <defs><clipPath id="gl"><path d="M46 30 H154 L142 202 H58z"/></clipPath></defs>
      <path d="M46 30 H154 L142 202 H58z" fill="rgba(142,197,238,0.1)"/>
      <rect class="lvl" x="40" y="${top}" width="120" height="${202 - top}" fill="#8ec5ee" opacity="0.85" clip-path="url(#gl)"/>
      ${p > 0 ? `<path d="M40 ${top} q15 -5 30 0 t30 0 t30 0 t30 0 v8 h-120z" fill="#c4e2f7" clip-path="url(#gl)"/>` : ''}
      <path d="M46 30 H154 L142 202 H58z" fill="none" stroke="#d9ecf9" stroke-width="3" stroke-linejoin="round"/>
      ${[1, 2, 3].map((k) => `<path d="M${141 - k * 2.6} ${196 - k * 37.5} h-12" stroke="#d9ecf9" stroke-width="2" opacity="0.6"/>`).join('')}</svg>`;
  }

  /* ---------- toast and dialog ---------- */
  let toastT;
  function toast(msg) { const t = $('#toast'); t.textContent = msg; t.hidden = false; clearTimeout(toastT); toastT = setTimeout(() => { t.hidden = true; }, 2400); }
  const dlg = $('#dlg');
  function openDialog(title, body) { dlg.innerHTML = `<h2 id="dlgTitle">${esc(title)}</h2>${body}`; dlg.showModal(); }
  dlg.addEventListener('click', (e) => { if (e.target === dlg) dlg.close(); });
  const swatches = (cur = 0) => `<div class="swatches" role="radiogroup" aria-label="Colour">${TONES.map((t, i) => `<label><input type="radio" name="tone" value="${i}" ${i === cur ? 'checked' : ''} aria-label="Colour ${i + 1}"><span style="--tone:${t}"></span></label>`).join('')}</div>`;

  /* ---------- views ---------- */
  const NAV = [['today', 'Today'], ['calendar', 'Calendar'], ['goals', 'Goals'], ['journal', 'Journal']];
  let route = 'today', weekOff = 0, jDay = dayKey(), justId = null;

  function greeting() {
    const h = new Date().getHours(), part = h < 5 ? 'Good night' : h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening';
    return state.name ? `${part}, ${esc(state.name)}` : part;
  }

  function habitTile(h, i, day) {
    const v = val(day, h.id), p = prog(day, h), done = p >= 1, c = 2 * Math.PI * 15, st = habitStreak(h);
    const count = h.target > 1;
    return `<button class="habit ${done ? 'done' : ''}" style="--tone:${TONES[i % TONES.length]}" data-act="habit" data-id="${h.id}" aria-pressed="${done}" aria-label="${esc(h.name)}: ${count ? `${v} of ${h.target} ${esc(h.unit)}` : done ? 'done' : 'not done'}. ${count && !done ? `Add ${h.step || 1}` : done && !count ? 'Tap to undo' : 'Mark done'}">
        <svg class="habit-ring" viewBox="0 0 36 36" aria-hidden="true"><circle class="bg" cx="18" cy="18" r="15"/><circle class="fill" cx="18" cy="18" r="13" fill="none"/><circle class="fg" cx="18" cy="18" r="15" stroke-dasharray="${c}" stroke-dashoffset="${c * (1 - p)}" transform="rotate(-90 18 18)"/>${done ? '<path d="m12 18.5 4 4 8-8.5"/>' : ''}</svg>
        ${st > 1 ? `<span class="streak">${st} days</span>` : ''}
        <b>${esc(h.name)}</b><span class="sub">${count ? `${v} / ${h.target} ${esc(h.unit)}` : done ? 'Done' : 'Not yet'}</span>
      </button>${count && v > 0 ? `<button class="less" data-act="habit-less" data-id="${h.id}" aria-label="Take ${h.step || 1} off ${esc(h.name)}">${icon('minus')}</button>` : ''}`;
  }

  function viewToday() {
    const day = dayKey(), n = state.habits.length, d = doneCount(day), x = xp(), lv = levelOf(x), lo = levelFloor(lv), hi = levelFloor(lv + 1);
    const water = state.habits.find((h) => h.id === 'water'), j = state.journal[day] || {}, st = dayStreak();
    return `
      <section class="scene">${garden(day, justId)}
        <div class="scene-copy"><h1>${greeting()}</h1><p>${fmtLong(day)}. ${n ? `${d} of ${n} in bloom.` : 'Plant your first habit below.'}</p></div>
        <div class="scene-stats">${st ? `<span class="pill" title="Days in a row with at least one habit">${st}-day streak</span>` : ''}<span class="pill">${x} XP</span></div>
      </section>
      <div class="today-grid">
        <div class="stack">
          <section class="card" aria-labelledby="hH">
            <div class="row between"><div><h2 id="hH">Habits</h2><p class="muted small">${n ? `${d} of ${n} done today` : 'Nothing planted yet'}</p></div>
              <span class="row"><button class="btn quiet" data-act="habit-manage">Edit</button><button class="icon-btn" data-act="habit-new" aria-label="Add a habit">${icon('plus')}</button></span></div>
            ${n ? `<div class="habits">${state.habits.map((h, i) => `<div style="position:relative;display:grid">${habitTile(h, i, day)}</div>`).join('')}</div>`
              : `<div class="empty" style="margin-top:16px">A habit becomes a plant in your garden. It blooms each day you do it.<br><button class="btn" data-act="habit-new">Add a habit</button></div>`}
          </section>
          <section class="card" aria-labelledby="gH">
            <div class="row between"><h2 id="gH">Goals</h2><a class="link" href="#/goals">See all</a></div>
            ${state.goals.length ? `<ul class="entries">${state.goals.slice(0, 3).map((g) => `<li><button data-go="goals"><span style="flex:1;min-width:0"><b>${esc(g.title)}</b><span class="txt" style="display:block">${goalLine(g)}</span></span><span class="muted small">${Math.round(goalPct(g) * 100)}%</span></button></li>`).join('')}</ul>`
              : `<p class="muted" style="margin-top:8px">No goals yet. <a class="link" href="#/goals">Set one</a> and track it here.</p>`}
          </section>
        </div>
        <div class="stack">
          ${water ? `<section class="card water" aria-labelledby="wH"><h2 id="wH">Drink water</h2><p class="muted small">${val(day, 'water')} of ${water.target} glasses</p>
            ${glass(val(day, 'water'), water.target)}
            <div class="row"><button class="icon-btn" data-act="habit-less" data-id="water" aria-label="Take a glass off" ${val(day, 'water') ? '' : 'disabled'}>${icon('minus')}</button><button class="btn" data-act="habit" data-id="water">${icon('plus')} Pour a glass</button></div></section>` : ''}
          <section class="card" aria-labelledby="mH"><h2 id="mH">How do you feel?</h2>
            <div class="moods">${MOODS.map((m, i) => `<button class="mood" data-act="mood" data-m="${i}" data-day="${day}" aria-pressed="${j.mood === i}">${face(i)}${m}</button>`).join('')}</div>
            <p class="small" style="margin-top:12px"><a class="link" href="#/journal">${j.text || (j.good || []).some(Boolean) ? 'Open today\'s entry' : 'Write a few lines'}</a></p></section>
          <section class="card tree" aria-labelledby="tH"><div class="row between"><h2 id="tH">${levelName(lv)}</h2><span class="muted small">Level ${lv}</span></div>
            ${tree(lv)}
            <div class="bar" role="progressbar" aria-label="Progress to the next level" aria-valuemin="0" aria-valuemax="${hi - lo}" aria-valuenow="${x - lo}"><span style="width:${((x - lo) / (hi - lo)) * 100}%"></span></div>
            <p class="muted small" style="margin-top:8px">${hi - x} XP until ${lv < LEVELS.length ? levelName(lv + 1) : `level ${lv + 1}`}. A finished habit is 10 XP, a journal entry 5.</p></section>
        </div>
      </div>`;
  }

  /* Calendar: one week, 06:00 to 22:00 */
  const H0 = 6, H1 = 22, HPX = 48;
  const mins = (t) => { const [h, m] = t.split(':').map(Number); return h * 60 + m; };
  function viewCalendar() {
    const today = dayKey(), base = fromKey(today); base.setDate(base.getDate() - ((base.getDay() + 6) % 7) + weekOff * 7);
    const days = Array.from({ length: 7 }, (_, i) => addDays(dayKey(base), i));
    const now = new Date(), nowTop = ((now.getHours() * 60 + now.getMinutes() - H0 * 60) / 60) * HPX;
    return `<div class="head"><div><h1>${fmt(days[0], { day: 'numeric', month: 'short' })} to ${fmt(days[6], { day: 'numeric', month: 'short' })}</h1><p class="muted">Tap a day to add something.</p></div>
        <span class="row"><button class="icon-btn" data-act="week" data-n="-1" aria-label="Previous week">${icon('left')}</button><button class="btn quiet" data-act="week" data-n="0">This week</button><button class="icon-btn" data-act="week" data-n="1" aria-label="Next week">${icon('right')}</button><button class="btn" data-act="event-new" data-day="${days.includes(today) ? today : days[0]}">Add event</button></span></div>
      <section class="card cal" aria-label="Week"><div class="cal-grid">
        <div class="cal-head"></div>${days.map((k) => `<div class="cal-head ${k === today ? 'today' : ''}">${fmt(k, { weekday: 'short' })}<b>${fromKey(k).getDate()}</b></div>`).join('')}
        <div class="cal-hours" style="height:${(H1 - H0) * HPX}px">${Array.from({ length: H1 - H0 }, (_, i) => i ? `<span style="top:${i * HPX}px">${pad(H0 + i)}:00</span>` : '').join('')}</div>
        ${days.map((k) => `<div class="cal-col ${k === today ? 'today' : ''}" style="height:${(H1 - H0) * HPX}px">
          <button class="slot" data-act="event-new" data-day="${k}" aria-label="Add an event on ${fmtShort(k)}"></button>
          ${k === today && nowTop > 0 && nowTop < (H1 - H0) * HPX ? `<span class="now-line" style="top:${nowTop}px"></span>` : ''}
          ${state.events.filter((e) => e.day === k).sort((a, b) => mins(a.start) - mins(b.start)).map((e) => {
            const top = clamp(((mins(e.start) - H0 * 60) / 60) * HPX, 0, (H1 - H0) * HPX - 24), h = Math.max(26, ((mins(e.end) - mins(e.start)) / 60) * HPX - 2);
            return `<button class="ev" style="--tone:${TONES[e.tone || 0]};top:${top}px;height:${h}px" data-act="event-edit" data-id="${e.id}" aria-label="${esc(e.title)}, ${e.start} to ${e.end}. Edit"><b>${esc(e.title)}</b>${e.start} to ${e.end}</button>`;
          }).join('')}</div>`).join('')}
      </div></section>`;
  }
  function eventDialog(e) {
    openDialog(e.id ? 'Edit event' : 'Add event', `<form method="dialog" id="evForm">
      <div class="field"><label for="evT">What</label><input class="input" id="evT" required maxlength="60" value="${esc(e.title || '')}" placeholder="e.g. Dentist"></div>
      <div class="field"><label for="evD">Day</label><input class="input" id="evD" type="date" required value="${e.day}"></div>
      <div class="row" style="gap:12px"><div class="field" style="flex:1"><label for="evS">From</label><input class="input" id="evS" type="time" required value="${e.start || '09:00'}"></div>
        <div class="field" style="flex:1"><label for="evE">To</label><input class="input" id="evE" type="time" required value="${e.end || '10:00'}"></div></div>
      <div class="field"><span class="lab">Colour</span>${swatches(e.tone || 0)}</div>
      <p class="small" id="evErr" role="alert" style="color:var(--rose);margin-top:10px" hidden></p>
      <div class="actions"><button class="btn" value="save">${e.id ? 'Save event' : 'Add event'}</button>${e.id ? '<button class="btn danger" type="button" data-act="event-del" data-id="' + e.id + '">Delete</button>' : ''}<button class="btn quiet" type="button" data-act="close">Cancel</button></div></form>`);
    $('#evForm').addEventListener('submit', (ev) => {
      const start = $('#evS').value, end = $('#evE').value;
      if (mins(end) <= mins(start)) { ev.preventDefault(); const er = $('#evErr'); er.textContent = 'The end time is before the start. Pick a later end time.'; er.hidden = false; return; }
      const rec = { id: e.id || uid(), title: $('#evT').value.trim(), day: $('#evD').value, start, end, tone: Number(new FormData(ev.target).get('tone')) };
      state.events = state.events.filter((x) => x.id !== rec.id).concat(rec); save(); render(); toast(e.id ? 'Event saved' : 'Event added');
    });
  }

  /* Goals */
  const goalPct = (g) => g.steps ? (g.steps.length ? g.steps.filter((s) => s.done).length / g.steps.length : 0) : clamp(g.value / g.target, 0, 1);
  const goalLine = (g) => g.steps ? `${g.steps.filter((s) => s.done).length} of ${g.steps.length} steps` : `${g.value} of ${g.target} ${esc(g.unit)}`;
  function viewGoals() {
    const done = state.goals.filter((g) => goalPct(g) >= 1).length;
    return `<div class="head"><div><h1>Where you're headed</h1><p class="muted">${state.goals.length ? `${state.goals.length - done} active, ${done} reached` : 'A goal with a number or a few steps is easier to keep.'}</p></div><button class="btn" data-act="goal-new">Add a goal</button></div>
      ${state.goals.length ? `<div class="goals">${state.goals.map((g, i) => {
        const p = goalPct(g), c = 2 * Math.PI * 23, tone = TONES[(g.tone ?? i) % TONES.length];
        return `<section class="card goal" style="--tone:${tone}" aria-label="${esc(g.title)}">
          <div class="row" style="align-items:flex-start;gap:14px"><div style="flex:1;min-width:0"><h3>${esc(g.title)}</h3>${g.why ? `<p class="why">${esc(g.why)}</p>` : ''}${g.due ? `<p class="muted small" style="margin-top:4px">By ${fmt(g.due, { day: 'numeric', month: 'short', year: 'numeric' })}</p>` : ''}</div>
            <svg class="ring" viewBox="0 0 56 56" role="img" aria-label="${Math.round(p * 100)} percent"><circle class="bg" cx="28" cy="28" r="23"/><circle class="fg" cx="28" cy="28" r="23" stroke-dasharray="${c}" stroke-dashoffset="${c * (1 - p)}" transform="rotate(-90 28 28)"/><text x="28" y="32.5" text-anchor="middle">${Math.round(p * 100)}%</text></svg></div>
          ${g.steps ? `<ul class="steps">${g.steps.map((s, k) => `<li><button data-act="goal-step" data-id="${g.id}" data-k="${k}" aria-pressed="${!!s.done}"><span class="box">${s.done ? '<svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="#1b1424" stroke-width="3.5" stroke-linecap="round" stroke-linejoin="round"><path d="m5 12.5 4.5 4.5L19 7.5"/></svg>' : ''}</span><span>${esc(s.t)}</span></button></li>`).join('')}</ul>`
            : `<div class="row between" style="margin-top:14px"><span><span class="num">${g.value}</span> <span class="muted">of ${g.target} ${esc(g.unit)}</span></span><span class="row"><button class="icon-btn" data-act="goal-add" data-id="${g.id}" data-n="-1" aria-label="One less" ${g.value ? '' : 'disabled'}>${icon('minus')}</button><button class="icon-btn" data-act="goal-add" data-id="${g.id}" data-n="1" aria-label="One more">${icon('plus')}</button></span></div>
              <div class="bar" style="margin-top:10px"><span style="width:${p * 100}%;background:${tone}"></span></div>`}
          <p style="margin-top:14px"><button class="link small" data-act="goal-del" data-id="${g.id}">Remove goal</button></p></section>`;
      }).join('')}</div>` : `<div class="empty">Nothing here yet. Start with one thing you'd be glad to have done by spring.<br><button class="btn" data-act="goal-new">Add a goal</button></div>`}`;
  }
  function goalDialog() {
    openDialog('Add a goal', `<form method="dialog" id="goalForm">
      <div class="field"><label for="gT">Goal</label><input class="input" id="gT" required maxlength="70" placeholder="e.g. Read 24 books"></div>
      <div class="field"><label for="gW">Why it matters (optional)</label><input class="input" id="gW" maxlength="90" placeholder="e.g. Less scrolling, more stories"></div>
      <div class="row" style="gap:12px"><div class="field" style="flex:1"><label for="gN">Target number</label><input class="input" id="gN" type="number" min="1" max="100000" inputmode="numeric" placeholder="24"></div>
        <div class="field" style="flex:1"><label for="gU">Counted in</label><input class="input" id="gU" maxlength="16" placeholder="books"></div></div>
      <div class="field"><label for="gS">Or list the steps, one per line</label><textarea class="input" id="gS" placeholder="Pick a name&#10;Write 3 issues ahead&#10;Hit send"></textarea></div>
      <div class="field"><label for="gD">Finish by (optional)</label><input class="input" id="gD" type="date"></div>
      <p class="small" id="gErr" role="alert" style="color:var(--rose);margin-top:10px" hidden></p>
      <div class="actions"><button class="btn" value="save">Add goal</button><button class="btn quiet" type="button" data-act="close">Cancel</button></div></form>`);
    $('#goalForm').addEventListener('submit', (ev) => {
      const steps = $('#gS').value.split('\n').map((s) => s.trim()).filter(Boolean), n = Number($('#gN').value);
      if (!steps.length && !(n > 0)) { ev.preventDefault(); const er = $('#gErr'); er.textContent = 'Give the goal a target number, or list its steps.'; er.hidden = false; return; }
      state.goals.push({ id: uid(), title: $('#gT').value.trim(), why: $('#gW').value.trim(), due: $('#gD').value || '', tone: state.goals.length % TONES.length,
        ...(steps.length ? { steps: steps.map((t) => ({ t, done: false })) } : { target: n, value: 0, unit: $('#gU').value.trim() }) });
      save(); render(); toast('Goal added');
    });
  }

  /* Journal */
  function viewJournal() {
    const j = state.journal[jDay] || {}, today = dayKey(), isToday = jDay === today;
    const first = fromKey(jDay); first.setDate(1); const lead = (first.getDay() + 6) % 7, dim = new Date(first.getFullYear(), first.getMonth() + 1, 0).getDate();
    const mk = (d) => `${first.getFullYear()}-${pad(first.getMonth() + 1)}-${pad(d)}`;
    const entries = Object.keys(state.journal).filter((k) => state.journal[k].mood != null || state.journal[k].text).sort().reverse();
    return `<div class="head"><div><h1>How are you, really?</h1><p class="muted">${entries.length ? `${entries.length} ${entries.length === 1 ? 'entry' : 'entries'} so far.` : ''} Two minutes a day is plenty.</p></div></div>
      <div class="journal">
        <section class="card" aria-labelledby="jH">
          <div class="row between"><div><p class="muted small">${isToday ? 'Today' : jDay > today ? 'Ahead' : 'Earlier'}</p><h2 id="jH">${fmtLong(jDay)}</h2></div>
            <span class="row"><button class="icon-btn" data-act="jday" data-n="-1" aria-label="Previous day">${icon('left')}</button><button class="icon-btn" data-act="jday" data-n="1" aria-label="Next day" ${isToday ? 'disabled' : ''}>${icon('right')}</button></span></div>
          <div class="field"><span class="lab">How are you feeling?</span><div class="moods" style="margin-top:4px">${MOODS.map((m, i) => `<button class="mood" data-act="mood" data-m="${i}" data-day="${jDay}" aria-pressed="${j.mood === i}">${face(i)}${m}</button>`).join('')}</div></div>
          <div class="field"><label for="jE">Energy: <span id="jEv">${j.energy ?? 5}</span> of 10</label><input type="range" id="jE" min="1" max="10" value="${j.energy ?? 5}" data-j="energy"></div>
          <div class="field"><span class="lab">Three good things</span><div class="good">${['Something small that made you smile', 'Someone you appreciate', 'Something you did well'].map((ph, i) => `<input class="input" data-j="good" data-i="${i}" maxlength="140" value="${esc((j.good || [])[i] || '')}" placeholder="${ph}" aria-label="Good thing ${i + 1}">`).join('')}</div></div>
          <div class="field"><label for="jT">On your mind</label><textarea class="input" id="jT" data-j="text" placeholder="Write freely. This stays on your device.">${esc(j.text || '')}</textarea></div>
          <p class="muted small" style="margin-top:10px" id="jSaved">Saved as you type.</p>
        </section>
        <div class="stack">
          <section class="card" aria-labelledby="mcH"><h2 id="mcH">${fmt(jDay, { month: 'long', year: 'numeric' })}</h2>
            <div class="mcal">${['M', 'T', 'W', 'T', 'F', 'S', 'S'].map((d) => `<span class="dow" aria-hidden="true">${d}</span>`).join('')}${'<span></span>'.repeat(lead)}
              ${Array.from({ length: dim }, (_, i) => { const k = mk(i + 1), m = (state.journal[k] || {}).mood; return `<button class="${m != null ? 'has' : ''} ${k === jDay ? 'sel' : ''}" ${m != null ? `style="background:${MOOD_TONE[m]}"` : ''} data-act="jgo" data-day="${k}" ${k > today ? 'disabled' : ''} aria-label="${fmtShort(k)}${m != null ? `, ${MOODS[m]}` : ''}">${i + 1}</button>`; }).join('')}</div></section>
          <section class="card" aria-labelledby="reH"><h2 id="reH">Recent entries</h2>
            ${entries.length ? `<ul class="entries">${entries.slice(0, 6).map((k) => { const e = state.journal[k]; return `<li><button data-act="jgo" data-day="${k}">${e.mood != null ? face(e.mood) : '<span style="width:28px"></span>'}<span style="min-width:0"><b>${fmtShort(k)}</b><span class="txt" style="display:block">${esc(e.text || (e.good || []).filter(Boolean)[0] || MOODS[e.mood] || '')}</span></span></button></li>`; }).join('')}</ul>`
              : '<p class="muted" style="margin-top:8px">Your entries appear here once you pick a mood or write something.</p>'}</section>
        </div>
      </div>`;
  }

  /* Habits: add and manage */
  function habitDialog() {
    openDialog('Add a habit', `<form method="dialog" id="habForm">
      <div class="field"><label for="hN">Habit</label><input class="input" id="hN" required maxlength="40" placeholder="e.g. Stretch"></div>
      <div class="row" style="gap:12px"><div class="field" style="flex:1"><label for="hT">Times a day</label><input class="input" id="hT" type="number" min="1" max="1000" value="1" inputmode="numeric" required></div>
        <div class="field" style="flex:1"><label for="hU">Counted in (optional)</label><input class="input" id="hU" maxlength="14" placeholder="pages"></div></div>
      <p class="muted small" style="margin-top:10px">Leave it at 1 for a simple done / not done habit.</p>
      <div class="actions"><button class="btn" value="save">Add habit</button><button class="btn quiet" type="button" data-act="close">Cancel</button></div></form>`);
    $('#habForm').addEventListener('submit', () => {
      const t = clamp(Number($('#hT').value) || 1, 1, 1000);
      state.habits.push({ id: uid(), name: $('#hN').value.trim(), target: t, unit: $('#hU').value.trim(), ...(t >= 20 ? { step: 5 } : {}) }); save(); render(); toast('Habit added');
    });
  }
  function manageDialog() {
    openDialog('Your planner', `<div class="field"><label for="pName">Your first name</label><input class="input" id="pName" maxlength="24" value="${esc(state.name)}" placeholder="Used in the greeting"></div>
      <h3 style="margin-top:22px">Habits</h3>
      ${state.habits.length ? `<ul class="manage">${state.habits.map((h) => `<li><span>${esc(h.name)} <span class="muted small">${h.target > 1 ? `${h.target} ${esc(h.unit)} a day` : 'once a day'}</span></span><button class="btn danger" data-act="habit-del" data-id="${h.id}" aria-label="Remove ${esc(h.name)}">Remove</button></li>`).join('')}</ul>` : '<p class="muted" style="margin-top:8px">No habits yet.</p>'}
      <div class="actions"><button class="btn" data-act="manage-save">Save</button><button class="btn quiet" data-act="close">Close</button></div>`);
  }

  /* ---------- render and events ---------- */
  function render(focus) {
    $('#nav').innerHTML = NAV.map(([id, label]) => `<a href="#/${id}" ${route === id ? 'aria-current="page"' : ''}>${icon(id)}<span>${label}</span></a>`).join('');
    $('#view').innerHTML = { today: viewToday, calendar: viewCalendar, goals: viewGoals, journal: viewJournal }[route]();
    document.title = `${NAV.find((n) => n[0] === route)[1]} · Mizan Planner`;
    justId = null;
    if (focus) $('#view').focus();
  }
  function onRoute() { const r = location.hash.replace('#/', ''); route = NAV.some((n) => n[0] === r) ? r : 'today'; render(true); scrollTo(0, 0); }
  addEventListener('hashchange', onRoute);

  const journalFor = (day) => (state.journal[day] = state.journal[day] || {});
  const ACT = {
    close: () => dlg.close(),
    habit(el) {
      const h = state.habits.find((x) => x.id === el.dataset.id), day = dayKey(), log = (state.log[day] = state.log[day] || {}), was = prog(day, h) >= 1;
      if (h.target === 1) log[h.id] = was ? 0 : 1; else if (!was) log[h.id] = Math.min(h.target, (log[h.id] || 0) + (h.step || 1)); else { toast(`${h.name} is done for today`); return; }
      if (!was && prog(day, h) >= 1) { justId = h.id; toast(doneCount(day) === state.habits.length ? 'Every plant is in bloom' : `${h.name}: in bloom`); }
      save(); render();
    },
    'habit-less'(el) { const h = state.habits.find((x) => x.id === el.dataset.id), log = (state.log[dayKey()] = state.log[dayKey()] || {}); log[h.id] = Math.max(0, (log[h.id] || 0) - (h.step || 1)); save(); render(); },
    'habit-new': habitDialog, 'habit-manage': manageDialog,
    'habit-del'(el) { const h = state.habits.find((x) => x.id === el.dataset.id); if (!confirm(`Remove "${h.name}"? Its history goes too.`)) return; state.habits = state.habits.filter((x) => x !== h); for (const d of Object.values(state.log)) delete d[h.id]; save(); render(); manageDialog(); },
    'manage-save'() { state.name = $('#pName').value.trim(); save(); dlg.close(); render(); toast('Saved'); },
    mood(el) { const j = journalFor(el.dataset.day), m = Number(el.dataset.m); j.mood = j.mood === m ? null : m; save(); render(); },
    week(el) { const n = Number(el.dataset.n); weekOff = n ? weekOff + n : 0; render(); },
    'event-new': (el) => eventDialog({ day: el.dataset.day }),
    'event-edit': (el) => eventDialog(state.events.find((e) => e.id === el.dataset.id)),
    'event-del'(el) { state.events = state.events.filter((e) => e.id !== el.dataset.id); save(); dlg.close(); render(); toast('Event deleted'); },
    'goal-new': goalDialog,
    'goal-add'(el) { const g = state.goals.find((x) => x.id === el.dataset.id); g.value = clamp(g.value + Number(el.dataset.n), 0, g.target); save(); render(); if (g.value === g.target) toast(`Goal reached: ${g.title}`); },
    'goal-step'(el) { const g = state.goals.find((x) => x.id === el.dataset.id), s = g.steps[Number(el.dataset.k)]; s.done = !s.done; save(); render(); if (goalPct(g) >= 1) toast(`Goal reached: ${g.title}`); },
    'goal-del'(el) { const g = state.goals.find((x) => x.id === el.dataset.id); if (!confirm(`Remove "${g.title}"?`)) return; state.goals = state.goals.filter((x) => x !== g); save(); render(); },
    jday(el) { const k = addDays(jDay, Number(el.dataset.n)); if (k <= dayKey()) { jDay = k; render(); } },
    jgo(el) { jDay = el.dataset.day; if (route !== 'journal') location.hash = '#/journal'; else render(); },
  };
  document.addEventListener('click', (e) => {
    const go = e.target.closest('[data-go]'); if (go) { location.hash = `#/${go.dataset.go}`; return; }
    const el = e.target.closest('[data-act]'); if (!el || el.disabled) return;
    if (el.type !== 'submit') e.preventDefault();
    ACT[el.dataset.act]?.(el);
  });
  // Journal fields save as you type, without redrawing (so the cursor stays put).
  document.addEventListener('input', (e) => {
    const f = e.target.dataset?.j; if (!f) return;
    const j = journalFor(jDay);
    if (f === 'energy') { j.energy = Number(e.target.value); $('#jEv').textContent = j.energy; }
    else if (f === 'good') { j.good = j.good || ['', '', '']; j.good[Number(e.target.dataset.i)] = e.target.value; }
    else j.text = e.target.value;
    save();
  });

  // A new day or a new hour changes the sky and resets today's habits: redraw when the tab comes back.
  let shown = dayKey() + new Date().getHours();
  document.addEventListener('visibilitychange', () => { const now = dayKey() + new Date().getHours(); if (!document.hidden && now !== shown && !dlg.open) { shown = now; render(); } });

  let wide = innerWidth >= 860;
  addEventListener('resize', () => { const w = innerWidth >= 860; if (w !== wide && !dlg.open) { wide = w; render(); } });

  onRoute();
})();
