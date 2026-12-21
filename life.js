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
      <h1 class="h1 m-0">More</h1>
      <p class="muted m-0 mt-1">Your journal, calendar, habits and settings</p>
      <h2 class="group-label">Your day</h2>
      <div class="list-group">
        ${link('#/journal', 'edit', 'Journal', j.mood != null ? `Today: ${MOODS[j.mood]}` : 'How are you, really?')}
        ${link('#/calendar', 'calendar', 'Calendar', up ? `${up} coming up` : 'Appointments and plans, shown in your Routine')}
        ${btn('life-habits', 'check', 'My habits', hs ? `${hs} of your own in My day` : 'Add your own, like reading or calling family')}
      </div>
      <h2 class="group-label">Planner</h2>
      <div class="list-group">
        ${link('planner/#/goals', 'trophy', 'Goals', 'What you are working towards')}
        ${link('planner/#/library', 'meal', 'Library', 'Books you are reading, want to read and finished')}
        ${link('planner/#/money', 'chart', 'Money', 'Spending against your budget')}
        ${link('planner/#/vision', 'star', 'Vision board', 'The life you are building')}
        ${link('planner/#/notes', 'edit', 'Notes', 'Quick notes and lists')}
        ${link('planner/#/reset', 'refresh', 'Sunday reset', 'A short weekly check-in')}
        ${link('planner/#/areas', 'heart', 'Life areas', 'How balanced your life feels')}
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
        <div class="field"><label for="jE">Energy: <span id="jEv">${j.energy ?? 5}</span> of 10</label><input type="range" class="range" id="jE" min="1" max="10" value="${j.energy ?? 5}" data-life-j="energy"></div>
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
    'life-event-del': (el) => { delete L()[`ev:${el.dataset.id}`]; save(); closeSheet(); rerender(); toast('Event deleted'); },
    'life-habits': () => habitsSheet(),
    'life-habit-add': () => {
      const name = $('#hbN').value.trim(), t = $('#hbT').value;
      if (!name) { habitsSheet('Give the habit a name first.'); return; }
      L()[`hab:${uid()}`] = { name, ...(t ? { at: t } : {}) }; save(); rerender(); habitsSheet(`${name} added. It is in My day from today.`);
    },
    'life-habit-del': (el) => { delete L()[`hab:${el.dataset.id}`]; save(); rerender(); habitsSheet('Habit removed.'); },
  };

  // Journal fields save as you type, without redrawing the page (so the cursor stays where it is).
  document.addEventListener('input', (e) => {
    const f = e.target.dataset && e.target.dataset.lifeJ; if (!f || !jDay) return;
    if (f === 'energy') { jSet(jDay, { energy: Number(e.target.value) }); const o = document.getElementById('jEv'); if (o) o.textContent = e.target.value; }
    else if (f === 'good') { const good = [...(jGet(jDay).good || ['', '', ''])]; good[Number(e.target.dataset.i)] = e.target.value; jSet(jDay, { good }); }
    else jSet(jDay, { text: e.target.value });
  });

  return { views: { more: viewMore, journal: viewJournal, calendar: viewCalendar }, actions, moodCard, timeline, plants, importPlanner, MOODS };
})();
