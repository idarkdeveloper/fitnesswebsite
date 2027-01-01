/* Planner features inside Mizan (step 1 of merging the planner into the app):
   the More menu, Journal with mood, Calendar events (shown in Routine) and your own habits (My day + garden).
   Loaded before app.js; every function reads app.js's globals (state, save, esc, icon, …) only when it is called.
   Data lives in one synced map, state.life:  "j:<day>" -> { mood, energy, good[3], text }
                                              "ev:<id>" -> { title, day, start, end }
                                              "hab:<id>" -> { name, at? }        (done days: hlog "<day>|rt:hab:<id>") */
window.PF_LIFE = (() => {
  const MOODS = ['Rough', 'Low', 'Okay', 'Good', 'Great'];
  const MOOD_TONE = ['#8f86a8', '#a9a0c8', '#e6c98f', '#f5b88a', '#f29a6b'];
  const L = () => (state.life = state.life || {});
  const uid = () => Math.random().toString(36).slice(2, 9);
  const list = (pre) => Object.entries(L()).filter(([k, v]) => k.startsWith(pre) && v).map(([k, v]) => ({ id: k.slice(pre.length), ...v }));
  const events = () => list('ev:'), habits = () => list('hab:');
  const jGet = (day) => L()[`j:${day}`] || {};
  const jHas = (j) => j.mood != null || !!j.text || (j.good || []).some(Boolean);
  /** Delete one entry at once, with Undo. It keeps its id, so a habit gets its done days back too. */
  function drop(key, msg, after = rerender) {
    const was = L()[key]; if (!was) return;
    delete L()[key]; save(); after();
    toast(msg, { label: 'Undo', run: () => { put(key, was); after(); } });
  }
  let saveT;
  function jSet(day, patch, now) {
    const j = { ...jGet(day), ...patch };
    if (jHas(j) || j.energy != null) L()[`j:${day}`] = j; else delete L()[`j:${day}`];
    clearTimeout(saveT); if (now) save(); else saveT = setTimeout(save, 500);   // typing: one save when you pause
  }
  const mins = (t) => { const [h, m] = t.split(':').map(Number); return h * 60 + m; };

  /** A mood face drawn in SVG: the mouth curve carries the mood (0 rough … 4 great). */
  function face(m) {
    const c = [-5, -2.5, 0, 3, 5.5][m];
    return `<svg class="face" viewBox="0 0 36 36" aria-hidden="true"><circle cx="18" cy="18" r="16" fill="${MOOD_TONE[m]}"/><circle cx="12.5" cy="15" r="1.8" fill="#2a1f37"/><circle cx="23.5" cy="15" r="1.8" fill="#2a1f37"/><path d="M11.5 ${23 - c / 2} Q18 ${23 + c} 24.5 ${23 - c / 2}" stroke="#2a1f37" stroke-width="2" fill="none" stroke-linecap="round"/></svg>`;
  }
  const moodRow = (day) => `<div class="mood-row" role="group" aria-label="How do you feel?">${MOODS.map((m, i) => `<button class="mood" data-action="life-mood" data-m="${i}" data-day="${day}" aria-pressed="${jGet(day).mood === i}">${face(i)}<span>${m}</span></button>`).join('')}</div>`;

  /** Today: mood in one tap, with a way into the journal. */
  function moodCard(day) {
    const j = jGet(day);
    return `<section class="card mood-card mt-4" aria-labelledby="moodH"><div class="row-between"><h2 class="h3 m-0" id="moodH">How do you feel?</h2><a class="link-btn small" href="#/journal">${j.text || (j.good || []).some(Boolean) ? "Today's entry" : 'Write a few lines'}</a></div>${moodRow(day)}</section>`;
  }

  /* ---------- More (#/more): everything that is not one of the five daily tabs ---------- */
  function viewMore() {
    const name = state.profile.name.trim(), tk = todayKey(), j = jGet(tk);
    const up = events().filter((e) => e.day >= tk).length, hs = habits().length;
    const link = (href, ic, title, sub) => `<a class="list-item more-item" href="${href}"><span class="more-ic">${icon(ic)}</span><span class="grow">${title}<span class="li-sub">${sub}</span></span>${icon('chevR')}</a>`;
    const btn = (action, ic, title, sub) => `<button class="list-item more-item" data-action="${action}"><span class="more-ic">${icon(ic)}</span><span class="grow">${title}<span class="li-sub">${sub}</span></span>${icon('chevR')}</button>`;
    return `
      <div class="row-between more-head"><div><h1 class="h1 m-0">More</h1>
      <p class="muted m-0 mt-1">Journal, goals, books, money, notes and settings</p></div>
      <a class="icon-btn round" href="#/profile" aria-label="Profile and settings">${icon('user')}</a></div>
      <h2 class="group-label">Your day</h2>
      <div class="list-group">
        ${link('#/journal', 'edit', 'Journal', j.mood != null ? `Today: ${MOODS[j.mood]}` : 'How are you, really?')}
        ${link('#/calendar', 'calendar', 'Calendar', up ? `${up} coming up` : 'Appointments and plans, shown in your Routine')}
        ${window.PF_PLUS ? link('#/fasting', 'moon', 'Ramadan and fasting', window.PF_PLUS.isFast(tk) ? 'Fasting today' : 'Suhoor, iftar and days to make up') : ''}
        ${window.PF_PLUS ? link('#/prayers', 'prayer', 'Daily prayers', `${window.PF_PLUS.prayCount(tk)} of 5 today`) : ''}
        ${btn('life-habits', 'check', 'My habits', hs ? `${hs} of your own in My day` : 'Add your own, like reading or calling family')}
      </div>
      ${window.PF_PLUS ? `<h2 class="group-label">Your progress</h2>
      <div class="list-group">
        ${link('#/report', 'chart', 'Weekly report', 'Your week against the one before')}
        ${link('#/records', 'award', 'Strength records', 'Best sets and weight moved')}
        ${link('#/photos', 'camera', 'Progress photos', 'Before and after, only on this device')}
      </div>` : ''}
      <h2 class="group-label">Plan and reflect</h2>
      <div class="list-group">
        ${link('#/goals', 'trophy', 'Goals', 'What you are working towards')}
        ${link('#/library', 'sprout', 'Library', 'Books you are reading, want to read and finished')}
        ${link('#/money', 'wallet', 'Money', 'Spending against your budget')}
        ${link('#/vision', 'star', 'Vision board', 'The life you are building')}
        ${link('#/notes', 'note', 'Notes', 'Quick notes and lists')}
        ${link('#/reset', 'refresh', 'Sunday reset', 'A short weekly check-in')}
        ${link('#/areas', 'heartPulse', 'Life areas', 'How balanced your life feels')}
        ${link('#/breathe', 'cloud', 'Breathe', 'In for 4, out for 6')}
      </div>
      <h2 class="group-label">You</h2>
      <div class="list-group">
        ${link('#/profile', 'user', 'Profile &amp; settings', name ? esc(name) : 'Training, targets, appearance, data')}
      </div>`;
  }

  /* ---------- Journal (#/journal) ---------- */
  let jDay = null;
  function viewJournal() {
    const tk = todayKey(); if (!jDay || jDay > tk) jDay = tk;
    const j = jGet(jDay), isToday = jDay === tk, d0 = fromKey(jDay);
    const first = new Date(d0.getFullYear(), d0.getMonth(), 1), lead = (first.getDay() + 6) % 7, dim = new Date(d0.getFullYear(), d0.getMonth() + 1, 0).getDate();
    const mk = (d) => dayKey(new Date(d0.getFullYear(), d0.getMonth(), d));
    const entries = Object.keys(L()).filter((k) => k.startsWith('j:') && jHas(L()[k])).map((k) => k.slice(2)).sort().reverse();
    return `
      <div class="topbar"><a class="icon-btn bare round" href="#/more" aria-label="Back to More">${icon('chevL')}</a><div class="title">Journal</div></div>
      <h1 class="h1 m-0">How are you, really?</h1>
      <p class="muted m-0 mt-1">${entries.length ? `${plural(entries.length, 'entry', 'entries')} so far. ` : ''}Two minutes a day is plenty.</p>
      <section class="card mt-4" aria-labelledby="jH">
        <div class="row-between"><div><div class="small muted">${isToday ? 'Today' : 'Earlier'}</div><h2 class="h3 m-0" id="jH">${esc(fmtLong(d0))}</h2></div>
          <span class="row gap-2"><button class="icon-btn round" data-action="life-jday" data-n="-1" aria-label="Previous day">${icon('chevL')}</button><button class="icon-btn round" data-action="life-jday" data-n="1" aria-label="Next day" ${isToday ? 'disabled' : ''}>${icon('chevR')}</button></span></div>
        ${moodRow(jDay)}
        <div class="field"><label for="jE">Energy: <span id="jEv">${of10(j.energy, 'not set')}</span></label><input type="range" class="range${j.energy == null ? ' unset" aria-valuetext="Not set' : ''}" id="jE" min="1" max="10" value="${j.energy ?? 5}" data-life-j="energy"></div>
        <div class="field"><label for="jG0">Three good things</label>${['Something small that made you smile', 'Someone you appreciate', 'Something you did well'].map((ph, i) => `<input class="input ${i ? 'mt-2' : ''}" id="jG${i}" data-life-j="good" data-i="${i}" maxlength="140" value="${esc((j.good || [])[i] || '')}" placeholder="${ph}" ${i ? `aria-label="Good thing ${i + 1}"` : ''}>`).join('')}</div>
        <div class="field"><label for="jT">On your mind</label><textarea class="input j-text" id="jT" data-life-j="text" placeholder="Write freely.">${esc(j.text || '')}</textarea></div>
        <p class="small muted m-0 mt-2">Saved as you type.</p>
      </section>
      <section class="card mt-4" aria-labelledby="mcH"><h2 class="h3 m-0" id="mcH">${esc(d0.toLocaleDateString('en-GB', { month: 'long', year: 'numeric' }))}</h2>
        <div class="mcal mt-3">${['M', 'T', 'W', 'T', 'F', 'S', 'S'].map((d) => `<span class="dow" aria-hidden="true">${d}</span>`).join('')}${'<span></span>'.repeat(lead)}${Array.from({ length: dim }, (_, i) => { const k = mk(i + 1), m = jGet(k).mood; return `<button class="${m != null ? 'has' : ''} ${k === jDay ? 'sel' : ''}" ${m != null ? `style="background:${MOOD_TONE[m]}"` : ''} data-action="life-jgo" data-day="${k}" ${k > tk ? 'disabled' : ''} aria-label="${esc(fmtShort(fromKey(k)))}${m != null ? `, ${MOODS[m]}` : ''}">${i + 1}</button>`; }).join('')}</div></section>
      ${entries.length ? `<h2 class="h2 mv-h">Recent entries</h2><div class="list-group">${entries.slice(0, 7).map((k) => { const e = L()[`j:${k}`]; return `<button class="list-item more-item" data-action="life-jgo" data-day="${k}">${e.mood != null ? face(e.mood) : '<span class="face"></span>'}<span class="grow">${esc(fmtShort(fromKey(k)))}<span class="li-sub">${esc((e.text || (e.good || []).filter(Boolean)[0] || MOODS[e.mood] || '').slice(0, 60))}</span></span></button>`; }).join('')}</div>` : ''}`;
  }

  /* ---------- Calendar (#/calendar): your own events; they also appear in Routine at their time ---------- */
  function viewCalendar() {
    const tk = todayKey(), all = events().sort((a, b) => a.day.localeCompare(b.day) || mins(a.start) - mins(b.start));
    const coming = all.filter((e) => e.day >= tk), past = all.filter((e) => e.day < tk).reverse().slice(0, 5);
    const byDay = {}; coming.forEach((e) => (byDay[e.day] = byDay[e.day] || []).push(e));
    const row = (e) => `<button class="list-item more-item" data-action="life-event" data-id="${e.id}" aria-label="${esc(e.title)}, ${e.start} to ${e.end}. Edit"><span class="ev-time">${e.start}</span><span class="grow">${esc(e.title)}<span class="li-sub">until ${e.end}</span></span>${icon('chevR')}</button>`;
    return `
      <div class="topbar"><a class="icon-btn bare round" href="#/more" aria-label="Back to More">${icon('chevL')}</a><div class="title">Calendar</div></div>
      <h1 class="h1 m-0">What is coming up</h1>
      <p class="muted m-0 mt-1">${coming.length ? `${plural(coming.length, 'event')} coming up` : 'Appointments and plans'}. They show in your Routine at their time.</p>
      <button class="btn block lg mt-4" data-action="life-event">${icon('plus')} Add event</button>
      ${coming.length ? Object.keys(byDay).map((k) => `<h2 class="group-label">${k === tk ? 'Today' : k === keyAdd(tk, 1) ? 'Tomorrow' : esc(fmtLong(fromKey(k)))}</h2><div class="list-group">${byDay[k].map(row).join('')}</div>`).join('')
        : '<p class="card soft muted mt-4 m-0">Nothing planned. Add a dentist visit, a lesson or dinner with a friend.</p>'}
      ${past.length ? `<h2 class="group-label">Earlier</h2><div class="list-group">${past.map((e) => `<button class="list-item more-item" data-action="life-event" data-id="${e.id}"><span class="ev-time">${e.start}</span><span class="grow">${esc(e.title)}<span class="li-sub">${esc(fmtShort(fromKey(e.day)))}</span></span>${icon('chevR')}</button>`).join('')}</div>` : ''}`;
  }
  function eventSheet(id) {
    const e = id ? events().find((x) => x.id === id) : { day: todayKey(), start: '09:00', end: '10:00', title: '' };
    openSheet(id ? 'Edit event' : 'Add event', `
      <div class="field" style="margin-top:0"><label for="evT">What</label><input class="input" id="evT" maxlength="60" value="${esc(e.title)}" placeholder="e.g. Dentist"></div>
      <div class="field"><label for="evD">Day</label><input class="input" id="evD" type="date" value="${e.day}"></div>
      <div class="row gap-3"><div class="field grow"><label for="evS">From</label><input class="input" id="evS" type="time" value="${e.start}"></div><div class="field grow"><label for="evE">To</label><input class="input" id="evE" type="time" value="${e.end}"></div></div>
      <p class="small c-warn m-0 mt-2" id="evErr" role="alert" hidden></p>
      <button class="btn block lg mt-4" data-action="life-event-save" data-id="${id || ''}">${id ? 'Save event' : 'Add event'}</button>
      ${id ? `<button class="btn ghost block mt-2" data-action="life-event-del" data-id="${id}">${icon('trash')} Delete event</button>` : ''}`);
  }

  /* ---------- My habits: your own daily habits, ticked in My day and grown in the garden ---------- */
  function habitsSheet(note) {
    const hs = habits();
    openSheet('My habits', `
      <p class="small muted m-0 sheet-meta">Workout, food, water, steps, sleep and care are already tracked. Add anything else you want to do every day.</p>
      ${note ? `<p class="small m-0 mt-2" role="status">${esc(note)}</p>` : ''}
      ${hs.length ? `<div class="list-group mt-3">${hs.map((h) => `<div class="list-item"><span>${esc(h.name)}<span class="li-sub">${h.at ? `at ${h.at}` : 'any time'}</span></span><button class="icon-btn round bare" data-action="life-habit-del" data-id="${h.id}" aria-label="Remove ${esc(h.name)}">${icon('trash')}</button></div>`).join('')}</div>` : ''}
      <div class="field"><label for="hbN">New habit</label><input class="input" id="hbN" maxlength="28" placeholder="e.g. Read 20 pages"></div>
      <div class="field"><label for="hbT">Time (optional)</label><input class="input" id="hbT" type="time"></div>
      <button class="btn block lg mt-4" data-action="life-habit-add">${icon('plus')} Add habit</button>`);
  }

  /** Routine timeline: events are pinned at their time (not tickable); habits are tickable like any other step. */
  function timeline(day, add, at, W) {
    events().filter((e) => e.day === day).forEach((e) => add(at(e.start), { key: `ev:${e.id}`, icon: 'calendar', title: e.title, sub: `${e.start} to ${e.end} · from your calendar`, info: true, event: true }));
    habits().forEach((h, i) => add(h.at ? at(h.at) : W + 90 + i * 20, { key: `hab:${h.id}`, icon: 'check', title: h.name, sub: 'Your habit' }));
  }
  /** Garden: one plant per habit of your own (a short label fits under the plant). */
  const plants = (day) => habits().slice(0, 3).map((h) => ({ label: h.name.split(' ')[0].slice(0, 8), p: hget(day, `rt:hab:${h.id}`) === 1 ? 1 : 0 }));

  /** One-time: bring journal entries, events and simple habits over from the separate planner page on this device. */
  function importPlanner() {
    if (state.lifeImported) return;
    state.lifeImported = true;
    try {
      const p = JSON.parse(localStorage.getItem('mizan_planner_v1') || 'null');
      if (p) {
        for (const [day, j] of Object.entries(p.journal || {})) if (!L()[`j:${day}`] && jHas(j)) L()[`j:${day}`] = { mood: j.mood ?? null, energy: j.energy, good: j.good, text: j.text };
        for (const e of p.events || []) if (e && e.title && e.day) L()[`ev:${e.id || uid()}`] = { title: e.title, day: e.day, start: e.start, end: e.end };
        for (const h of p.habits || []) if (h && h.id !== 'water' && h.name && !/sleep|move|workout/i.test(h.name)) L()[`hab:${h.id}`] = { name: h.name.slice(0, 28) };
      }
    } catch { /* nothing to import */ }
    save();
  }

  /* =====================================================================
     The rest of the planner, now inside the app (step 2):
     Goals, Library, Money, Vision board, Notes, Sunday reset, Life areas, Breathe.
     Same synced map, state.life:  "g:<id>" goal · "b:<id>" book · "m:<id>" money entry · "v:<id>" vision card
                                   "n:<id>" note · "r:<monday>" Sunday reset · "areas" ratings · "cfg" { budget }
     ===================================================================== */
  const TONES = ['#f5b88a', '#c8a8f4', '#8fcf9c', '#9ec5f5', '#f29bb4', '#f2d98a'];
  const AREAS = ['Health & body', 'Mind', 'Work & study', 'Money', 'Home', 'People'];
  const clamp = (v, a, b) => Math.min(b, Math.max(a, v));
  const eur = (n) => n.toLocaleString('en-GB', { style: 'currency', currency: 'EUR' });
  const back = (t) => `<div class="topbar"><a class="icon-btn bare round" href="#/more" aria-label="Back to More">${icon('chevL')}</a><div class="title">${t}</div></div>`;
  const bar = (p, label, tone, over) => `<div class="progress thin ${over ? 'over' : ''}" role="progressbar" aria-label="${esc(label)}" aria-valuemin="0" aria-valuemax="100" aria-valuenow="${Math.round(p * 100)}"><span style="width:${Math.round(p * 100)}%;${tone ? `background:${tone}` : ''}"></span></div>`;
  const put = (key, val) => { L()[key] = val; save(); };
  const tickBox = (on) => `<span class="tick ${on ? 'on' : ''}" aria-hidden="true">${on ? icon('check') : ''}</span>`;

  /* ---------- Goals (#/goals) ---------- */
  const goals = () => list('g:').sort((a, b) => (a.at || 0) - (b.at || 0));
  const goalPct = (g) => g.steps ? (g.steps.length ? g.steps.filter((s) => s.done).length / g.steps.length : 0) : clamp(g.value / g.target, 0, 1);
  const goalLine = (g) => g.steps ? `${g.steps.filter((s) => s.done).length} of ${g.steps.length} steps` : `${g.value} of ${g.target}${g.unit ? ` ${esc(g.unit)}` : ''}`;
  function viewGoals() {
    const gs = goals(), done = gs.filter((g) => goalPct(g) >= 1).length;
    return `${back('Goals')}
      <h1 class="h1 m-0">Where you're headed</h1>
      <p class="muted m-0 mt-1">${gs.length ? `${gs.length - done} active, ${done} reached` : 'A goal with a number or a few steps is easier to keep.'}</p>
      <button class="btn block lg mt-4" data-action="life-goal">${icon('plus')} Add a goal</button>
      ${gs.length ? gs.map((g, i) => {
        const p = goalPct(g), tone = TONES[(g.tone ?? i) % TONES.length];
        return `<section class="card mt-4" aria-label="${esc(g.title)}">
          <div class="row-between"><h2 class="h3 m-0">${esc(g.title)}</h2><span class="num-lg" style="color:${tone}">${Math.round(p * 100)}%</span></div>
          ${g.why ? `<p class="muted small m-0 mt-1">${esc(g.why)}</p>` : ''}
          ${g.due ? `<p class="muted small m-0 mt-1">By ${esc(fromKey(g.due).toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }))}${g.area ? ` · ${esc(g.area)}` : ''}</p>` : g.area ? `<p class="muted small m-0 mt-1">${esc(g.area)}</p>` : ''}
          <div class="mt-3">${bar(p, `${g.title}: ${goalLine(g).replace(/&amp;/g, '&')}`, tone)}</div>
          ${g.steps ? `<div class="list-group mt-3">${g.steps.map((s, k) => `<button class="list-item more-item" data-action="life-goal-step" data-id="${g.id}" data-k="${k}" aria-pressed="${!!s.done}">${tickBox(s.done)}<span class="grow ${s.done ? 'is-done' : ''}">${esc(s.t)}</span></button>`).join('')}</div>`
            : `<div class="row-between mt-3"><span>${goalLine(g)}</span><span class="row gap-2"><button class="icon-btn round" data-action="life-goal-add" data-id="${g.id}" data-n="-1" aria-label="One less" ${g.value ? '' : 'disabled'}>${icon('minus')}</button><button class="icon-btn round" data-action="life-goal-add" data-id="${g.id}" data-n="1" aria-label="One more">${icon('plus')}</button></span></div>`}
          <button class="btn ghost mt-3" data-action="life-goal-del" data-id="${g.id}">${icon('trash')} Remove goal</button></section>`;
      }).join('') : '<p class="card soft muted mt-4 m-0">Nothing here yet. Start with one thing you would be glad to have done by spring.</p>'}`;
  }
  function goalSheet() {
    openSheet('Add a goal', `
      <div class="field" style="margin-top:0"><label for="gT">Goal</label><input class="input" id="gT" maxlength="70" placeholder="e.g. Read 24 books"></div>
      <div class="field"><label for="gW">Why it matters (optional)</label><input class="input" id="gW" maxlength="90" placeholder="e.g. Less scrolling, more stories"></div>
      <div class="row gap-3"><div class="field grow"><label for="gN">Target number</label><input class="input" id="gN" type="number" min="1" max="100000" inputmode="numeric" placeholder="24"></div><div class="field grow"><label for="gU">Counted in</label><input class="input" id="gU" maxlength="16" placeholder="books"></div></div>
      <div class="field"><label for="gS">Or list the steps, one per line</label><textarea class="input" id="gS" rows="3" placeholder="Pick a name&#10;Write 3 issues ahead&#10;Hit send"></textarea></div>
      <div class="row gap-3"><div class="field grow"><label for="gD">Finish by (optional)</label><input class="input" id="gD" type="date"></div><div class="field grow"><label for="gA">Life area (optional)</label><select class="input" id="gA"><option value="">None</option>${AREAS.map((x) => `<option>${esc(x)}</option>`).join('')}</select></div></div>
      <p class="small c-warn m-0 mt-2" id="gErr" role="alert" hidden></p>
      <button class="btn block lg mt-4" data-action="life-goal-save">Add goal</button>`);
  }

  /* ---------- Library (#/library) ---------- */
  const books = () => list('b:').sort((a, b) => (a.at || 0) - (b.at || 0));
  function viewLibrary() {
    const yr = new Date().getFullYear(), by = (s) => books().filter((b) => b.status === s), done = by('done');
    const thisYear = done.filter((b) => (b.done || '').startsWith(String(yr)));
    const group = (title, items, empty) => `<h2 class="group-label">${title}</h2>${items.length ? `<div class="list-group">${items.map((b) => `<div class="list-item"><span class="grow">${esc(b.title)}${b.author ? `<span class="li-sub">${esc(b.author)}</span>` : ''}</span>
        ${b.status === 'want' ? `<button class="btn ghost" data-action="life-book-set" data-id="${b.id}" data-s="reading">Start</button>` : b.status === 'reading' ? `<button class="btn" data-action="life-book-set" data-id="${b.id}" data-s="done">Finished</button>` : ''}<button class="icon-btn round bare" data-action="life-book-del" data-id="${b.id}" aria-label="Remove ${esc(b.title)}">${icon('trash')}</button></div>`).join('')}</div>` : `<p class="card soft muted m-0">${empty}</p>`}`;
    return `${back('Library')}
      <h1 class="h1 m-0">Your shelf</h1>
      <p class="muted m-0 mt-1">${plural(thisYear.length, 'book')} finished in ${yr}.</p>
      <button class="btn block lg mt-4" data-action="life-book">${icon('plus')} Add a book</button>
      ${group('Reading now', by('reading'), 'Nothing on the go.')}${group('Want to read', by('want'), 'Add the next one you have in mind.')}${group('Finished', done, 'No finished books yet.')}`;
  }
  function bookSheet() {
    openSheet('Add a book', `
      <div class="field" style="margin-top:0"><label for="bT">Title</label><input class="input" id="bT" maxlength="80"></div>
      <div class="field"><label for="bA">Author (optional)</label><input class="input" id="bA" maxlength="60"></div>
      <div class="field"><label for="bS">Where is it?</label><select class="input" id="bS"><option value="reading">Reading now</option><option value="want">Want to read</option><option value="done">Finished</option></select></div>
      <p class="small c-warn m-0 mt-2" id="bErr" role="alert" hidden></p>
      <button class="btn block lg mt-4" data-action="life-book-save">Add book</button>`);
  }

  /* ---------- Money (#/money) ---------- */
  let mOff = 0;
  function viewMoney() {
    const d = new Date(); d.setDate(1); d.setMonth(d.getMonth() + mOff);
    const ym = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`;
    const rows = list('m:').filter((m) => m.day.startsWith(ym)).sort((a, b) => b.day.localeCompare(a.day));
    const sum = (k) => rows.filter((m) => m.kind === k).reduce((a, m) => a + m.amount, 0), inn = sum('in'), out = sum('out'), b = (L().cfg || {}).budget || 0;
    return `${back('Money')}
      <h1 class="h1 m-0">${esc(d.toLocaleDateString('en-GB', { month: 'long', year: 'numeric' }))}</h1>
      <p class="muted m-0 mt-1">Calm money: what came in, what went out.</p>
      <div class="row-between mt-4"><span class="row gap-2"><button class="icon-btn round" data-action="life-money-month" data-n="-1" aria-label="Previous month">${icon('chevL')}</button><button class="icon-btn round" data-action="life-money-month" data-n="1" aria-label="Next month" ${mOff >= 0 ? 'disabled' : ''}>${icon('chevR')}</button></span><button class="btn" data-action="life-money">${icon('plus')} Add entry</button></div>
      <div class="money-grid money-top mt-3"><section class="card"><p class="small muted m-0">In</p><p class="num-lg m-0">${eur(inn)}</p></section><section class="card"><p class="small muted m-0">Out</p><p class="num-lg m-0">${eur(out)}</p></section><section class="card"><p class="small muted m-0">Left</p><p class="num-lg m-0 ${inn - out < 0 ? 'c-warn' : 'c-success'}">${eur(inn - out)}</p></section></div>
      <section class="card mt-4" aria-label="Spending limit"><div class="row-between"><h2 class="h3 m-0">Spending limit</h2><button class="btn ghost" data-action="life-budget">${b ? 'Change' : 'Set a limit'}</button></div>
        ${b ? `<div class="mt-3">${bar(Math.min(1, out / b), 'Spent of your limit', '', out > b)}</div><p class="small muted m-0 mt-2">${eur(out)} of ${eur(b)} spent. ${out > b ? `${eur(out - b)} over.` : `${eur(b - out)} to go.`}</p>` : '<p class="muted m-0 mt-2">Set a monthly limit to see how much room is left.</p>'}</section>
      <h2 class="group-label">Entries</h2>
      ${rows.length ? `<div class="list-group">${rows.map((m) => `<div class="list-item"><span class="grow">${esc(m.label)}<span class="li-sub">${esc(fmtShort(fromKey(m.day)))}</span></span><b class="${m.kind === 'in' ? 'c-success' : ''}">${m.kind === 'in' ? '+' : '−'}${eur(m.amount)}</b><button class="icon-btn round bare" data-action="life-money-del" data-id="${m.id}" aria-label="Delete ${esc(m.label)}">${icon('trash')}</button></div>`).join('')}</div>` : '<p class="card soft muted m-0">Nothing this month. Add what you earned or spent.</p>'}`;
  }
  function moneySheet() {
    openSheet('Add entry', `
      <div class="field" style="margin-top:0"><label for="mL">What for</label><input class="input" id="mL" maxlength="50" placeholder="e.g. Groceries"></div>
      <div class="row gap-3"><div class="field grow"><label for="mA">Amount in €</label><input class="input" id="mA" type="number" min="0.01" step="0.01" inputmode="decimal"></div><div class="field grow"><label for="mK">Type</label><select class="input" id="mK"><option value="out">Spent</option><option value="in">Came in</option></select></div></div>
      <div class="field"><label for="mD">Day</label><input class="input" id="mD" type="date" value="${todayKey()}" max="${todayKey()}"></div>
      <p class="small c-warn m-0 mt-2" id="mErr" role="alert" hidden></p>
      <button class="btn block lg mt-4" data-action="life-money-save">Add entry</button>`);
  }
  function budgetSheet() {
    openSheet('Spending limit', `<div class="field" style="margin-top:0"><label for="bdA">Monthly limit in €</label><input class="input" id="bdA" type="number" min="0" step="1" inputmode="numeric" value="${(L().cfg || {}).budget || ''}" placeholder="Leave empty for no limit"></div>
      <button class="btn block lg mt-4" data-action="life-budget-save">Save limit</button>`);
  }

  /* ---------- Vision board (#/vision) ---------- */
  function viewVision() {
    const vs = list('v:').sort((a, b) => (a.at || 0) - (b.at || 0));
    return `${back('Vision board')}
      <h1 class="h1 m-0">Vision board</h1>
      <p class="muted m-0 mt-1">Pictures and words for the year you want.</p>
      <button class="btn block lg mt-4" data-action="life-vision">${icon('plus')} Add a card</button>
      ${vs.length ? `<div class="board mt-4">${vs.map((v, i) => `<figure class="pin" style="--tone:${TONES[i % TONES.length]}">${v.img ? `<img src="${v.img}" alt="">` : '<div class="pin-blank"></div>'}<figcaption>${esc(v.text)}</figcaption><button class="icon-btn round pin-x" data-action="life-vision-del" data-id="${v.id}" aria-label="Remove ${esc(v.text)}">${icon('trash')}</button></figure>`).join('')}</div>`
        : '<p class="card soft muted mt-4 m-0">An empty board. Add a photo or a few words for something you want this year.</p>'}`;
  }
  function visionSheet() {
    openSheet('Add a card', `
      <div class="field" style="margin-top:0"><label for="vT">Words</label><input class="input" id="vT" maxlength="60" placeholder="e.g. A week by the sea"></div>
      <div class="field"><label for="vF">Picture (optional)</label><input class="input" id="vF" type="file" accept="image/*"></div>
      <p class="small muted m-0 mt-2">The picture is made smaller before it is saved.</p>
      <p class="small c-warn m-0 mt-2" id="vErr" role="alert" hidden></p>
      <button class="btn block lg mt-4" data-action="life-vision-save">Add card</button>`);
  }

  /* ---------- Notes (#/notes) ---------- */
  let noteId = null;
  const notes = () => list('n:').sort((a, b) => (b.at || 0) - (a.at || 0));
  function viewNotes() {
    const ns = notes(), cur = ns.find((n) => n.id === noteId) || ns[0];
    if (cur) noteId = cur.id;
    return `${back('Notes')}
      <h1 class="h1 m-0">Notes</h1>
      <p class="muted m-0 mt-1">${ns.length ? plural(ns.length, 'note') : 'A place for loose thoughts.'}</p>
      <button class="btn block lg mt-4" data-action="life-note-new">${icon('plus')} New note</button>
      ${cur ? `<section class="card mt-4" aria-label="Note"><div class="field" style="margin-top:0"><label for="nT">Title</label><input class="input" id="nT" data-life-n="title" maxlength="80" value="${esc(cur.title || '')}" placeholder="Untitled"></div>
          <div class="field"><label for="nB">Note</label><textarea class="input j-text" id="nB" data-life-n="body" style="min-height:240px" placeholder="Write here. Saved as you type.">${esc(cur.body || '')}</textarea></div>
          <button class="btn ghost mt-3" data-action="life-note-del">${icon('trash')} Delete this note</button></section>
        ${ns.length > 1 ? `<h2 class="group-label">All notes</h2><div class="list-group">${ns.map((n) => `<button class="list-item more-item" data-action="life-note-open" data-id="${n.id}" ${n.id === cur.id ? 'aria-current="true"' : ''}><span class="grow">${esc(n.title || 'Untitled')}<span class="li-sub">${esc((n.body || '').split('\n')[0].slice(0, 60) || 'Empty')}</span></span>${icon('chevR')}</button>`).join('')}</div>` : ''}`
        : '<p class="card soft muted mt-4 m-0">No notes yet.</p>'}`;
  }

  /* ---------- Sunday reset (#/reset) ---------- */
  const RESET_STEPS = ["Look back at last week's calendar", 'Check each goal and update the numbers', 'Clear out your notes', "Put next week's events in the calendar", 'Pick three things that matter', 'Tidy your space for ten minutes'];
  const weekKey = () => { const d = new Date(); d.setDate(d.getDate() - ((d.getDay() + 6) % 7)); return dayKey(d); };
  const resetGet = () => L()[`r:${weekKey()}`] || {};
  function viewReset() {
    const wk = weekKey(), r = resetGet(), checks = r.checks || {}, tk = todayKey(), days = Array.from({ length: 7 }, (_, i) => keyAdd(tk, -i));
    const habitsDone = days.reduce((a, k) => a + habits().filter((h) => hget(k, `rt:hab:${h.id}`) === 1).length, 0);
    const moods = days.map((k) => jGet(k).mood).filter((m) => m != null), avg = moods.length ? Math.round(moods.reduce((a, b) => a + b, 0) / moods.length) : null;
    const n = RESET_STEPS.filter((_, i) => checks[i]).length, ns = keyAdd(wk, 7), nextEvents = events().filter((e) => e.day >= ns && e.day < keyAdd(ns, 7)).length;
    return `${back('Sunday reset')}
      <h1 class="h1 m-0">Sunday reset</h1>
      <p class="muted m-0 mt-1">Week of ${esc(fromKey(wk).toLocaleDateString('en-GB', { day: 'numeric', month: 'long' }))}. ${n} of ${RESET_STEPS.length} done.</p>
      <div class="money-grid mt-4"><section class="card"><p class="small muted m-0">Your habits done, last 7 days</p><p class="num-lg m-0">${habitsDone}</p></section><section class="card"><p class="small muted m-0">Average mood</p><p class="num-lg m-0">${avg != null ? MOODS[avg] : 'No entries'}</p></section><section class="card"><p class="small muted m-0">Events next week</p><p class="num-lg m-0">${nextEvents}</p></section></div>
      <h2 class="group-label">The reset</h2>
      <div class="list-group">${RESET_STEPS.map((s, i) => `<button class="list-item more-item" data-action="life-reset-step" data-i="${i}" aria-pressed="${!!checks[i]}">${tickBox(checks[i])}<span class="grow ${checks[i] ? 'is-done' : ''}">${esc(s)}</span></button>`).join('')}</div>
      <section class="card mt-4"><h2 class="h3 m-0">Three things that matter</h2>${[0, 1, 2].map((i) => `<input class="input ${i ? 'mt-2' : 'mt-3'}" data-life-r="${i}" maxlength="100" value="${esc((r.top || [])[i] || '')}" placeholder="Next week I will…" aria-label="Thing ${i + 1}">`).join('')}<p class="small muted m-0 mt-2">Saved as you type.</p></section>`;
  }

  /* ---------- Life areas (#/areas) ---------- */
  const areaVal = (a) => (L().areas || {})[a] ?? null;                 // null = not rated yet
  const of10 = (v, none) => (v == null ? none : `${v} of 10`);
  function wheel() {
    const cx = 150, cy = 150, R = 110, pt = (i, v) => { const a = (Math.PI * 2 * i) / AREAS.length - Math.PI / 2, r = (R * v) / 10; return [(cx + Math.cos(a) * r).toFixed(1), (cy + Math.sin(a) * r).toFixed(1)]; };
    return `<svg class="wheel-svg" viewBox="0 0 300 300" role="img" aria-label="Life areas: ${AREAS.map((a) => `${a} ${of10(areaVal(a), 'not rated')}`).join(', ')}">
      ${[2.5, 5, 7.5, 10].map((v) => `<polygon points="${AREAS.map((_, i) => pt(i, v).join(',')).join(' ')}" fill="none" style="stroke:var(--border)"/>`).join('')}
      ${AREAS.map((_, i) => `<line x1="${cx}" y1="${cy}" x2="${pt(i, 10)[0]}" y2="${pt(i, 10)[1]}" style="stroke:var(--border)"/>`).join('')}
      <polygon points="${AREAS.map((a, i) => pt(i, areaVal(a) ?? 0).join(',')).join(' ')}" style="fill:var(--accent);fill-opacity:.3;stroke:var(--accent)" stroke-width="2.5" stroke-linejoin="round"/>
      ${AREAS.map((a, i) => areaVal(a) == null ? '' : `<circle cx="${pt(i, areaVal(a))[0]}" cy="${pt(i, areaVal(a))[1]}" r="4.5" fill="${TONES[i]}"/>`).join('')}</svg>`;
  }
  function viewAreas() {
    return `${back('Life areas')}
      <h1 class="h1 m-0">Life areas</h1>
      <p class="muted m-0 mt-1">Rate each area from 1 to 10. A round wheel rolls best.</p>
      <section class="card mt-4" aria-label="Your ratings">${AREAS.map((a, i) => { const gs = goals().filter((g) => g.area === a); return `<div class="field" ${i ? '' : 'style="margin-top:0"'}><label for="ar${i}"><span style="color:${TONES[i]}" aria-hidden="true">●</span> ${esc(a)}: <span id="arv${i}">${of10(areaVal(a), 'not rated')}</span></label><input type="range" class="range${areaVal(a) == null ? ' unset" aria-valuetext="Not rated' : ''}" id="ar${i}" min="1" max="10" value="${areaVal(a) ?? 5}" data-life-a="${i}">${gs.length ? `<p class="small muted m-0">Goals: ${gs.map((g) => esc(g.title)).join(', ')}</p>` : ''}</div>`; }).join('')}
        <p class="small muted m-0 mt-3">Tie a goal to an area when you <a class="link-btn" href="#/goals">add a goal</a>.</p></section>
      <section class="card mt-4" aria-label="Wheel"><h2 class="h3 m-0">Your wheel</h2><div id="lifeWheel" class="wheel" role="presentation">${wheel()}</div></section>`;
  }

  /* ---------- Breathe (#/breathe) ---------- */
  let breathT = null;
  const breathBtns = () => [1, 3, 5].map((m) => `<button class="btn ghost" data-action="life-breathe" data-m="${m}">${m} min</button>`).join('');
  function viewBreathe() {
    clearInterval(breathT); breathT = null;
    return `${back('Breathe')}
      <h1 class="h1 m-0">Breathe</h1>
      <p class="muted m-0 mt-1">In for 4, out for 6. A few minutes slows your heart rate.</p>
      <section class="card mt-4 breathe-card"><div class="breath-orb" id="lbOrb" aria-hidden="true"></div><p class="h3 m-0 mt-3" id="lbText" role="status" aria-live="polite">Pick how long.</p><div class="row gap-2 mt-4" id="lbBtns" style="justify-content:center">${breathBtns()}</div></section>`;
  }
  function stopBreath(msg) {
    clearInterval(breathT); breathT = null;
    const o = document.getElementById('lbOrb'); if (!o) return;
    o.className = 'breath-orb'; document.getElementById('lbText').textContent = msg || 'Pick how long.'; document.getElementById('lbBtns').innerHTML = breathBtns();
  }

  /* One-time: bring the rest of the separate planner's data over from this device. */
  function importPlanner2() {
    if (state.lifeImported2) return;
    state.lifeImported2 = true;
    try {
      const p = JSON.parse(localStorage.getItem('mizan_planner_v1') || 'null');
      if (p) {
        (p.goals || []).forEach((g, i) => { if (g && g.title) L()[`g:${g.id || uid()}`] = { title: g.title, why: g.why || '', due: g.due || '', area: g.area || '', tone: g.tone ?? i, at: i, ...(g.steps ? { steps: g.steps } : { target: g.target || 1, value: g.value || 0, unit: g.unit || '' }) }; });
        (p.books || []).forEach((b, i) => { if (b && b.title) L()[`b:${b.id || uid()}`] = { title: b.title, author: b.author || '', status: b.status || 'want', done: b.done || '', at: i }; });
        (p.money || []).forEach((m) => { if (m && m.label && m.day) L()[`m:${m.id || uid()}`] = { label: m.label, amount: Number(m.amount) || 0, kind: m.kind === 'in' ? 'in' : 'out', day: m.day }; });
        if (p.budget) L().cfg = { ...(L().cfg || {}), budget: Number(p.budget) || 0 };
        (p.vision || []).forEach((v, i) => { if (v && v.text) L()[`v:${v.id || uid()}`] = { text: v.text, img: v.img || null, at: i }; });
        (p.notes || []).forEach((n) => { if (n && (n.title || n.body)) L()[`n:${n.id || uid()}`] = { title: n.title || '', body: n.body || '', at: n.at || Date.now() }; });
        for (const [wk, r] of Object.entries(p.reset || {})) if (r) L()[`r:${wk}`] = { checks: r.checks || {}, top: r.top || [] };
        if (p.areas && Object.keys(p.areas).length) L().areas = { ...p.areas };
      }
    } catch { /* nothing to import */ }
    save();
  }

  const actions2 = {
    'life-goal': () => goalSheet(),
    'life-goal-save': () => {
      const title = $('#gT').value.trim(), steps = $('#gS').value.split('\n').map((s) => s.trim()).filter(Boolean), n = Number($('#gN').value), err = $('#gErr');
      const bad = !title ? 'Give the goal a name.' : !steps.length && !(n > 0) ? 'Give the goal a target number, or list its steps.' : '';
      if (bad) { err.textContent = bad; err.hidden = false; return; }
      L()[`g:${uid()}`] = { title, why: $('#gW').value.trim(), due: $('#gD').value || '', area: $('#gA').value, tone: goals().length % TONES.length, at: Date.now(), ...(steps.length ? { steps: steps.map((t) => ({ t, done: false })) } : { target: n, value: 0, unit: $('#gU').value.trim() }) };
      save(); closeSheet(); rerender(); toast('Goal added');
    },
    'life-goal-step': (el) => { const g = L()[`g:${el.dataset.id}`], k = Number(el.dataset.k); if (!g) return; put(`g:${el.dataset.id}`, { ...g, steps: g.steps.map((s, i) => (i === k ? { ...s, done: !s.done } : s)) }); rerender(); },
    'life-goal-add': (el) => { const g = L()[`g:${el.dataset.id}`]; if (!g) return; put(`g:${el.dataset.id}`, { ...g, value: clamp(g.value + Number(el.dataset.n), 0, g.target * 10) }); rerender(); },
    'life-goal-del': (el) => drop(`g:${el.dataset.id}`, 'Goal removed'),
    'life-book': () => bookSheet(),
    'life-book-save': () => {
      const title = $('#bT').value.trim(), s = $('#bS').value, err = $('#bErr');
      if (!title) { err.textContent = 'Give the book a title.'; err.hidden = false; return; }
      L()[`b:${uid()}`] = { title, author: $('#bA').value.trim(), status: s, at: Date.now(), ...(s === 'done' ? { done: todayKey() } : {}) }; save(); closeSheet(); rerender(); toast('Book added');
    },
    'life-book-set': (el) => { const b = L()[`b:${el.dataset.id}`]; if (!b) return; put(`b:${el.dataset.id}`, { ...b, status: el.dataset.s, ...(el.dataset.s === 'done' ? { done: todayKey() } : {}) }); rerender(); toast(el.dataset.s === 'done' ? 'Finished. Well done.' : 'Started'); },
    'life-book-del': (el) => drop(`b:${el.dataset.id}`, 'Book removed'),
    'life-money': () => moneySheet(),
    'life-money-save': () => {
      const label = $('#mL').value.trim(), amount = Math.round(Number($('#mA').value) * 100) / 100, day = $('#mD').value, err = $('#mErr');
      const bad = !label ? 'Say what it was for.' : !(amount > 0) ? 'Enter an amount above zero.' : !day ? 'Pick a day.' : '';
      if (bad) { err.textContent = bad; err.hidden = false; return; }
      L()[`m:${uid()}`] = { label, amount, kind: $('#mK').value, day }; save(); closeSheet(); rerender(); toast('Entry added');
    },
    'life-money-del': (el) => drop(`m:${el.dataset.id}`, 'Entry deleted'),
    'life-money-month': (el) => { mOff = Math.min(0, mOff + Number(el.dataset.n)); rerender(); },
    'life-budget': () => budgetSheet(),
    'life-budget-save': () => { put('cfg', { ...(L().cfg || {}), budget: Math.max(0, Number($('#bdA').value) || 0) }); closeSheet(); rerender(); toast('Limit saved'); },
    'life-vision': () => visionSheet(),
    'life-vision-save': async () => {
      const text = $('#vT').value.trim(), f = $('#vF').files[0], err = $('#vErr'); let img = null;
      if (!text) { err.textContent = 'Add a few words for the card.'; err.hidden = false; return; }
      if (f) try { const bmp = await createImageBitmap(f), k = Math.min(1, 420 / Math.max(bmp.width, bmp.height)), c = document.createElement('canvas'); c.width = Math.round(bmp.width * k); c.height = Math.round(bmp.height * k); c.getContext('2d').drawImage(bmp, 0, 0, c.width, c.height); img = c.toDataURL('image/jpeg', 0.7); } catch { toast('That picture could not be read. The card was added without it.'); }
      L()[`v:${uid()}`] = { text, img, at: Date.now() }; save(); closeSheet(); rerender(); toast('Card added');
    },
    'life-vision-del': (el) => drop(`v:${el.dataset.id}`, 'Card removed'),
    'life-note-new': () => { const id = uid(); L()[`n:${id}`] = { title: '', body: '', at: Date.now() }; noteId = id; save(); rerender(); },
    'life-note-open': (el) => { noteId = el.dataset.id; rerender(); window.scrollTo({ top: 0, behavior: reducedMotion() ? 'auto' : 'smooth' }); },
    'life-note-del': () => { const id = noteId; noteId = null; drop(`n:${id}`, 'Note deleted', () => { if (L()[`n:${id}`]) noteId = id; rerender(); }); },
    'life-reset-step': (el) => { const wk = weekKey(), r = resetGet(), i = Number(el.dataset.i); put(`r:${wk}`, { ...r, checks: { ...(r.checks || {}), [i]: !(r.checks || {})[i] } }); rerender(); },
    'life-breathe': (el) => {
      const m = Number(el.dataset.m), end = Date.now() + m * 60000, o = document.getElementById('lbOrb'), txt = document.getElementById('lbText');
      clearInterval(breathT);
      document.getElementById('lbBtns').innerHTML = '<button class="btn ghost" data-action="life-breathe-stop">Stop</button>';
      const tick = () => {
        if (!document.getElementById('lbOrb')) { clearInterval(breathT); breathT = null; return; }
        const left = end - Date.now(); if (left <= 0) { stopBreath('Done. Notice how you feel.'); return; }
        const inhale = ((m * 60000 - left) / 1000) % 10 < 4; o.className = `breath-orb ${inhale ? 'in' : 'out'}`; txt.textContent = inhale ? 'Breathe in' : 'Breathe out';
      };
      tick(); breathT = setInterval(tick, 500);
    },
    'life-breathe-stop': () => stopBreath(),
  };

  const actions = {
    'life-mood': (el) => { const day = el.dataset.day, m = Number(el.dataset.m), was = jGet(day).mood; jSet(day, { mood: was === m ? null : m }, true); rerender(); if (was !== m) { popOnce(document.querySelector(`.mood[data-m="${m}"] .face`)); toast(`Feeling ${MOODS[m].toLowerCase()}: noted`); } },
    'life-jday': (el) => { const k = keyAdd(jDay, Number(el.dataset.n)); if (k <= todayKey()) { jDay = k; rerender(); } },
    'life-jgo': (el) => { jDay = el.dataset.day; rerender(); window.scrollTo({ top: 0, behavior: reducedMotion() ? 'auto' : 'smooth' }); },
    'life-event': (el) => eventSheet(el.dataset.id || null),
    'life-event-save': (el) => {
      const title = $('#evT').value.trim(), day = $('#evD').value, start = $('#evS').value, end = $('#evE').value, err = $('#evErr');
      const bad = !title ? 'Give the event a name.' : !day || !start || !end ? 'Pick a day, a start and an end time.' : mins(end) <= mins(start) ? 'The end time is before the start. Pick a later end time.' : '';
      if (bad) { err.textContent = bad; err.hidden = false; return; }
      L()[`ev:${el.dataset.id || uid()}`] = { title, day, start, end }; save(); closeSheet(); rerender(); toast(el.dataset.id ? 'Event saved' : 'Event added');
    },
    'life-event-del': (el) => { closeSheet(); drop(`ev:${el.dataset.id}`, 'Event deleted'); },
    'life-habits': () => habitsSheet(),
    'life-habit-add': () => {
      const name = $('#hbN').value.trim(), t = $('#hbT').value;
      if (!name) { habitsSheet('Give the habit a name first.'); return; }
      L()[`hab:${uid()}`] = { name, ...(t ? { at: t } : {}) }; save(); rerender(); habitsSheet(`${name} added. It is in My day from today.`);
    },
    'life-habit-del': (el) => drop(`hab:${el.dataset.id}`, 'Habit removed', () => { rerender(); if (document.querySelector('dialog.sheet[open] #hbN')) habitsSheet(); }),
    ...actions2,
  };

  // Journal fields save as you type, without redrawing the page (so the cursor stays where it is).
  let noteT;
  // A slider nobody has moved has no value yet. Letting go of it where it stands counts as choosing that number.
  document.addEventListener('pointerup', (e) => { if (e.target.matches && e.target.matches('.range.unset')) e.target.dispatchEvent(new Event('input', { bubbles: true })); });
  document.addEventListener('input', (e) => {
    const d = e.target.dataset || {};
    if (e.target.classList && e.target.classList.contains('unset')) { e.target.classList.remove('unset'); e.target.removeAttribute('aria-valuetext'); }
    if (d.lifeN && noteId && L()[`n:${noteId}`]) { L()[`n:${noteId}`] = { ...L()[`n:${noteId}`], [d.lifeN]: e.target.value, at: Date.now() }; clearTimeout(noteT); noteT = setTimeout(save, 500); return; }
    if (d.lifeR != null && d.lifeR !== '') { const r = resetGet(), top = [...(r.top || ['', '', ''])]; top[Number(d.lifeR)] = e.target.value; L()[`r:${weekKey()}`] = { ...r, top }; clearTimeout(noteT); noteT = setTimeout(save, 500); return; }
    if (d.lifeA != null && d.lifeA !== '') { const a = AREAS[Number(d.lifeA)]; L().areas = { ...(L().areas || {}), [a]: Number(e.target.value) }; const o = document.getElementById(`arv${d.lifeA}`); if (o) o.textContent = of10(e.target.value); const w = document.getElementById('lifeWheel'); if (w) w.innerHTML = wheel(); clearTimeout(noteT); noteT = setTimeout(save, 500); return; }
    const f = d.lifeJ; if (!f || !jDay) return;
    if (f === 'energy') { jSet(jDay, { energy: Number(e.target.value) }); const o = document.getElementById('jEv'); if (o) o.textContent = of10(e.target.value); }
    else if (f === 'good') { const good = [...(jGet(jDay).good || ['', '', ''])]; good[Number(e.target.dataset.i)] = e.target.value; jSet(jDay, { good }); }
    else jSet(jDay, { text: e.target.value });
  });

  return { views: { more: viewMore, journal: viewJournal, calendar: viewCalendar, goals: viewGoals, library: viewLibrary, money: viewMoney, vision: viewVision, notes: viewNotes, reset: viewReset, areas: viewAreas, breathe: viewBreathe }, actions, moodCard, timeline, plants, importPlanner: () => { importPlanner(); importPlanner2(); }, MOODS };
})();
