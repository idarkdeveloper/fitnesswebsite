/* Weekly report, Ramadan and fasting, daily prayers, strength records and progress photos.
   Loaded before app.js; every function reads app.js's globals (state, save, hget, icon, …) only when it is called.
   Data:  hprofile.ramadan = { on, shift }        shift: -1 | 0 | 1 days from the calculated start
          hlog "<day>|fast" = 1 fasted | 2 could not fast | 3 make-up (or extra) fast
          hlog "<day>|rt:pray:<fajr|dhuhr|asr|maghrib|isha>" = 1 prayed | 2 missed | 3 made up later
                                             (1 is the tick the prayer has in Routine, so the two always agree)
          The report and the records are worked out from what is already logged; nothing extra is stored.
          Photos stay in this browser's own database (IndexedDB "mizan-photos"): never in state, so never synced or exported. */
window.PF_PLUS = (() => {
  const back = (t) => `<div class="topbar"><button class="icon-btn bare round" data-action="back" aria-label="Back">${icon('chevL')}</button><div class="title">${t}</div><span class="topbar-spacer"></span></div>`;
  const mean = (a) => (a.length ? a.reduce((x, y) => x + y, 0) / a.length : null);
  const r1 = (n) => Math.round(n * 10) / 10;
  const clock = (m) => rtClock(((Math.round(m) % 1440) + 1440) % 1440);
  const plural1 = (n, w) => `${n} ${w}${n === 1 ? '' : 's'}`;

  /* ---------- Ramadan and fasting (#/fasting) ---------- */
  let hf;
  const hijri = (key) => {
    hf = hf || new Intl.DateTimeFormat('en-u-ca-islamic-umalqura', { month: 'numeric', day: 'numeric', year: 'numeric', timeZone: 'UTC' });
    const o = {}; hf.formatToParts(new Date(`${key}T12:00:00Z`)).forEach((p) => { if (p.type !== 'literal') o[p.type] = parseInt(p.value, 10); });
    return o;
  };
  const cache = {};
  /** The Ramadan that is running on this day, or the next one: { start, end, days } by the Umm al-Qura calendar. */
  function ramadanCalc(key) {
    if (cache[key]) return cache[key];
    let k = key, h = hijri(k);
    if (h.month === 9) k = keyAdd(k, 1 - h.day);
    else for (let i = 0; i < 400 && !(h.month === 9 && h.day === 1); i++) { k = keyAdd(k, 1); h = hijri(k); }
    const days = hijri(keyAdd(k, 29)).month === 9 ? 30 : 29;
    return (cache[key] = { start: k, end: keyAdd(k, days - 1), days });
  }
  const rcfg = () => hp().ramadan || null;
  /** The same with your own shift, for a mosque that announced a day earlier or later. */
  function ramadan(key = todayKey()) {
    const s = (rcfg() || {}).shift || 0;
    const r = ramadanCalc(keyAdd(key, -s));
    return { start: keyAdd(r.start, s), end: keyAdd(r.end, s), days: r.days };
  }
  const inRamadan = (day) => { const r = ramadan(day); return day >= r.start && day <= r.end; };
  const dayNo = (day) => Math.round((fromKey(day) - fromKey(ramadan(day).start)) / 864e5) + 1;
  /** Is this a fasting day in your plan? */
  function isFast(day) {
    const v = hget(day, 'fast');
    if (v === 2) return false;
    return v === 3 || v === 1 || (!!(rcfg() || {}).on && inRamadan(day));
  }
  const place = () => { const c = prayerCfg(); return c && c.lat != null ? c : null; };
  /** Fajr and Maghrib of a fasting day (also when prayer times are hidden in Routine); null without a place. */
  function fastTimes(day) {
    const c = place();
    if (!c || !window.PF_PRAYER || !isFast(day)) return null;
    const t = window.PF_PRAYER.times(fromKey(day), c);
    return t ? { fajr: t.fajr, maghrib: t.maghrib } : null;
  }
  /** Minutes [from, to) of the day in which you fast: no water reminders then. */
  const dryAt = (day, min) => { const f = fastTimes(day); return !!f && min >= f.fajr && min < f.maghrib; };

  /**
   * Turn a normal day of Routine into a fasting day. `items` is the unsorted list; c = { day, W, S, sh, at } (minutes; S after W).
   * Breakfast becomes suhoor, dinner the iftar meal; lunch goes to suhoor on a shift day (its dish is already cooked)
   * and to the late evening on a day off, when the evening is long enough. The workout ends shortly before iftar, or stays
   * light on an evening shift. In summer iftar is late, so bedtime moves too.
   */
  function fastDay(items, c) {
    const f = fastTimes(c.day);
    if (!f) return items;
    const { W, S, sh, at } = c, F = f.fajr, M = f.maghrib, until = clock(M);
    const work = sh ? SHIFTS[sh].hours.split('–').map((x) => at(x)) : null, brk = sh ? at(SHIFTS[sh].pause.split('–')[0]) : null;
    const atWork = (m) => !!work && m >= work[0] && m < work[1];
    const r5 = (m) => Math.round(m / 5) * 5, up5 = (m) => Math.ceil(m / 5) * 5;
    const get = (k) => items.find((it) => it.key === k);
    // The workout: an hour before iftar (home from an early shift first). A late shift keeps it in the morning.
    const w = get('workout'), wAt = sh === 'morning' ? Math.max(at('16:45'), r5(M - 60)) : r5(M - 60);
    const trains = !!w && sh !== 'evening';
    // The iftar meal: soon after Maghrib, but never before it can be cooked: after work and after the workout.
    const cookD = get('cookm:Dinner'), cookLen = (cookD && cookD.cookFor) || 0;
    const iftarMeal = sh === 'evening' ? (atWork(M) && brk >= M ? brk : r5(M + 10))
      : Math.max(r5(M + 25), work ? up5(work[1] + 10 + cookLen) : 0, trains ? up5(wAt + 35 + cookLen) : 0);
    // Bed: at least an hour after the iftar meal, so in summer it gets later than usual.
    const bed = Math.max(S, iftarMeal + 60), room = !sh && iftarMeal + 150 <= bed - 60;   // room for a late meal as well
    if (bed > S) items.forEach((it) => { if ((it.care && it.min >= S - 30) || it.key === 'wind' || it.key === 'sleep') it.min += bed - S; });
    const suhoor = r5(sh === 'morning' ? Math.min(at(SHIFTS.morning.at.Breakfast[0]), F - 25) : F - 40);
    const late = Math.min(iftarMeal + 180, bed - 75), snack = sh === 'evening' ? Math.max(M + 5, (get('meal:Snack') || {}).min || 0) : r5(room ? (iftarMeal + late) / 2 : iftarMeal + 20);
    const asleep = suhoor < W ? ' Wake for it, then sleep again.' : '';
    const drop = new Set(['cookm:Breakfast', ...(room ? [] : ['cookm:Lunch'])]);
    const move = (label, t) => {
      const m = get(`meal:${label}`), cook = get(`cookm:${label}`);
      if (!m) return null;
      if (cook) cook.min = t - (m.min - cook.min);
      m.min = t;
      return m;
    };
    const b = move('Breakfast', suhoor);
    if (b) { b.pin = true; b.title = 'Suhoor'; b.sub = `Stop eating and drinking at ${clock(F)}.${asleep} ${b.sub}`; }
    const l = move('Lunch', room ? r5(late) : suhoor + 5);
    if (l) { l.pin = !room; l.title = room ? 'Late meal' : 'Suhoor, second plate'; if (!room) l.sub = `${sh ? 'Cooked the day before, so only warm it' : 'Cook it the evening before, so you only warm it'}. ${l.sub}`; }
    const d = move('Dinner', iftarMeal);
    if (d) d.title = 'Iftar meal';
    if (cookD) cookD.title = cookD.cookFor ? 'Start cooking for iftar' : 'Warm up the iftar meal';
    move('Snack', snack);

    const say = (k, sub, title) => { const it = get(k); if (it) { it.sub = sub; if (title) it.title = title; } };
    if (W >= F) say('wake', `Open the curtains: daylight sets your body clock. No water until ${until}.`);
    const next = keyAdd(c.day, 1), dish = (k, l) => (dayInfo(planIdx(k), weekStart(k)).meals.find((m) => m.label === l) || {}).text;
    if (get('cook')) say('cook', `For tonight's break: ${dish(c.day, 'Dinner')}.${isFast(next) && shiftOn(next) ? ` For the next suhoor: ${dish(next, 'Lunch')}.` : ''}`, 'Cook iftar and suhoor');
    say('pack', 'Dates, a water bottle, your iftar box and the snack for the way home.');
    const pk = get('pack'); if (pk) pk.min = at('12:05');   // before Dhuhr
    const cookL = get('cookm:Lunch'); if (cookL) cookL.title = cookL.cookFor ? 'Start cooking the late meal' : 'Warm up the late meal';
    say('prep', 'Suhoor ready in the fridge, uniform out. 03:00 comes fast.');
    if (sh) {
      say('leave', sh === 'morning' ? 'Blotting papers, keys. No lunchbox today.' : 'Dates, water and your iftar box.');
      say('work', `${SHIFTS[sh].hours} (with travel) · break ${SHIFTS[sh].pause}${sh === 'evening' && atWork(M) ? (brk >= M ? `: your iftar meal. Dates and water already at ${until}.` : `: rest and pray. Ask for a few minutes at ${until} for iftar.`) : `: rest and pray. No food or water until ${until}.`}`);
    }
    if (w && sh === 'evening') w.sub = `Keep it light: you cannot drink until ${until}. Stop if you feel dizzy.`;
    else if (w) { w.min = wAt; w.sub = `${w.sub.split(',')[0]}, about 35 min${wAt < M ? ', so water and food come right after it. Keep it light.' : '. Drink some water first.'}`; }
    const walk = get('walk');
    if (walk && sh === 'evening') walk.sub = `An easy ${/^\d+/.exec(walk.sub)[0]} minutes, slow enough not to get thirsty.${walkWeather(c.day, walk.min)}`;
    else if (walk) {
      const after = iftarMeal + 90 <= bed - 45;                     // else an easy one before the workout or iftar
      walk.min = after ? iftarMeal + 60 : (trains ? wAt : M) - 60;
      walk.sub = `${after ? '30 minutes after iftar' : 'An easy 30 minutes in the shade'} towards ${nf(hp().stepGoal || HDEF.stepGoal)} steps.${walkWeather(c.day, walk.min)}`;
    }
    const zz = get('sleep'); if (zz && bed > S) zz.sub = `Later than usual, because iftar is at ${until}. ${fmtSleep(Math.max(0, W + 1440 - bed))} until you wake: nap in the day if you can.`;
    const pf = get('pray:fajr'); if (pf) pf.sub = `Your fast starts. ${pf.sub}`;
    const out = items.filter((it) => !drop.has(it.key));
    if (!pf) out.unshift({ min: F, key: 'fast', icon: 'moon', title: 'Your fast starts', sub: `Until ${until}.`, info: true, pin: true });
    out.unshift({ min: M, key: 'iftar', icon: 'moon', title: 'Iftar', pin: true, sub: `Break your fast with dates and water${atWork(M) ? ': you are at work, so carry them with you' : ''}. Then ${L1(waterGoal())} L of water, a glass at a time, until suhoor.` });
    return out;
  }

  const FAST_WORD = { 1: 'Fasted', 2: 'Not fasted', 3: 'Make-up fast' };
  /** Missed days still to make up: every "could not fast" minus every make-up day already past or today. */
  function owed() {
    let miss = 0, made = 0; const tk = todayKey();
    for (const [k, v] of Object.entries(state.hlog)) if (k.endsWith('|fast')) { if (v === 2) miss++; else if (v === 3 && k.slice(0, 10) <= tk) made++; }
    return Math.max(0, miss - made);
  }
  const span = (min) => (min >= 60 ? `${Math.floor(min / 60)} h ${Math.round(min % 60)} min` : `${Math.round(min)} min`);
  function countdown(day = todayKey()) {
    const f = fastTimes(day); if (!f) return '';
    const n = new Date(), now = n.getHours() * 60 + n.getMinutes();
    return now < f.fajr ? `Suhoor ends in ${span(f.fajr - now)}` : now < f.maghrib ? `Iftar in ${span(f.maghrib - now)}` : 'Fast complete for today';
  }
  /** Today: the fast's times on a fasting day, or a heads-up in the two weeks before Ramadan. */
  function fastCard(day) {
    if (isFast(day)) {
      const f = fastTimes(day), v = hget(day, 'fast');
      const head = v === 3 ? 'Make-up fast' : inRamadan(day) ? `Ramadan, day ${dayNo(day)}` : 'Fasting';
      if (!f) return `<section class="card mt-4" aria-label="Fasting"><b>${head}</b><p class="small muted m-0 mt-1">Pick your city to see when suhoor ends and iftar starts.</p><button class="btn ghost sm mt-3" data-action="pray-sheet">Choose city</button></section>`;
      return `<section class="card fast-card mt-4" aria-label="Fasting">
        <div class="row-between"><a class="fast-head" href="#/fasting">${icon('moon')} ${head}</a><span class="small muted" id="fastLeft">${countdown(day)}</span></div>
        <div class="fast-times"><div><span class="small muted">Suhoor until</span><b class="num-lg">${clock(f.fajr)}</b></div><div><span class="small muted">Iftar at</span><b class="num-lg">${clock(f.maghrib)}</b></div></div>
        ${v === 3 ? '' : `<div class="chips m-0" role="group" aria-label="How did today go?">${[1, 2].map((n) => `<button class="chip ${v === n ? 'on' : ''}" aria-pressed="${v === n}" data-action="fast-mark" data-day="${day}" data-v="${n}">${n === 1 ? 'I fasted' : 'I can\'t fast today'}</button>`).join('')}</div>`}
      </section>`;
    }
    if (hget(day, 'fast') === 2) return `<section class="card mt-4 row-between" aria-label="Fasting"><span><b>Not fasting today</b><span class="d-block small muted">Your day is back to normal times.</span></span><button class="btn ghost sm" data-action="fast-mark" data-day="${day}" data-v="2">Undo</button></section>`;
    const r = ramadan(day), n = Math.round((fromKey(r.start) - fromKey(day)) / 864e5);
    if (!rcfg() && n >= 0 && n <= 14) return `<div class="banner">${icon('moon')}<span class="grow">Ramadan starts ${n === 0 ? 'today' : n === 1 ? 'tomorrow' : `in ${n} days`}. Mizan can move your meals, water and workouts to suhoor and iftar.</span><a class="btn subtle sm" href="#/fasting">Set up</a></div>`;
    return '';
  }
  function viewFasting() {
    const tk = todayKey(), on = !!(rcfg() || {}).on, r = ramadan(), c = place(), now = tk >= r.start && tk <= r.end, ow = owed();
    const date = (k) => fromKey(k).toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric' });
    const days = Array.from({ length: r.days }, (_, i) => keyAdd(r.start, i));
    const kept = days.filter((k) => hget(k, 'fast') === 1).length;
    const show = now ? tk : r.start, t = c && window.PF_PRAYER ? window.PF_PRAYER.times(fromKey(show), c) : null;
    const made = Object.entries(state.hlog).filter(([k, v]) => k.endsWith('|fast') && v === 3).map(([k]) => k.slice(0, 10)).sort().reverse();
    return `${back('Fasting')}
      <h1 class="h1 m-0">Ramadan and fasting</h1>
      <p class="muted m-0 mt-1">${now ? `Day ${dayNo(tk)} of ${r.days}. ${plural1(kept, 'fast')} kept so far.` : `Next Ramadan: ${date(r.start)}.`}</p>
      <section class="card mt-4"><div class="row-between gap-3 nowrap-row"><span class="grow"><b>Ramadan mode</b><span class="d-block small muted">Moves meals to suhoor and iftar, keeps workouts light and stops water reminders while you fast.</span></span>
        <button class="toggle" role="switch" aria-checked="${on}" data-action="fast-toggle" aria-label="Ramadan mode"></button></div>
        <p class="small m-0 mt-3">${date(r.start)} to ${date(r.end)}, ${r.days} days, by the calculated calendar.</p>
        <p class="small muted m-0 mt-1">Your mosque decides by the moon. Move the dates if it announced something else.</p>
        <div class="chips mt-2 mb-0" role="group" aria-label="Start of Ramadan">${[[-1, 'A day earlier'], [0, 'As calculated'], [1, 'A day later']].map(([n, w]) => { const s = (rcfg() || {}).shift || 0; return `<button class="chip ${s === n ? 'on' : ''}" aria-pressed="${s === n}" data-action="fast-shift" data-n="${n}">${w}</button>`; }).join('')}</div></section>
      <section class="card mt-4"><h2 class="h3 m-0">${now ? 'Today' : 'First day'}</h2>
        ${t ? `<div class="fast-times"><div><span class="small muted">Suhoor until</span><b class="num-lg">${clock(t.fajr)}</b></div><div><span class="small muted">Iftar at</span><b class="num-lg">${clock(t.maghrib)}</b></div></div><p class="small muted m-0">${esc(c.place || 'Your place')} · ${span(t.maghrib - t.fajr)} of fasting. Compare with your mosque's timetable: many stop a few minutes before Fajr.</p>` : '<p class="small muted m-0 mt-2">Pick your city first. The times come from your prayer settings.</p>'}
        <button class="btn ghost sm mt-3" data-action="pray-sheet">${t ? 'Change city or method' : 'Choose city'}</button></section>
      <section class="card mt-4"><h2 class="h3 m-0">Your fasts</h2>
        <p class="small muted m-0 mt-1">Tap a day: fasted, not fasted, clear.</p>
        <div class="fast-grid">${days.map((k, i) => { const v = hget(k, 'fast'), fut = k > tk; return `<button class="fast-d ${v === 1 || v === 3 ? 'ok' : v === 2 ? 'no' : ''} ${k === tk ? 'now' : ''}" data-action="fast-cycle" data-day="${k}" ${fut ? 'disabled' : ''} aria-label="Day ${i + 1}, ${esc(fmtShort(fromKey(k)))}: ${FAST_WORD[v] || 'not marked'}">${v === 1 || v === 3 ? icon('check') : v === 2 ? icon('minus') : i + 1}</button>`; }).join('')}</div></section>
      <section class="card mt-4"><div class="row-between"><h2 class="h3 m-0">Days to make up</h2><b class="num-lg">${ow}</b></div>
        <p class="small muted m-0 mt-1">${ow ? 'Counted from the days marked not fasted.' : 'Nothing owed.'} Fasting on another day, like a Monday or Thursday? Add it here and that day's plan moves too.</p>
        <div class="row gap-2 mt-3 wrap">${[[tk, 'Today'], [keyAdd(tk, 1), 'Tomorrow']].map(([k, w]) => (now && k <= r.end ? '' : `<button class="btn ghost sm" data-action="fast-extra" data-day="${k}" aria-pressed="${hget(k, 'fast') === 3}">${hget(k, 'fast') === 3 ? `${icon('check')} Fasting ${w.toLowerCase()}` : `Fast ${w.toLowerCase()}`}</button>`)).join('')}</div>
        ${made.length ? `<p class="small muted m-0 mt-3">Done or planned: ${made.slice(0, 6).map((k) => esc(fmtShort(fromKey(k)))).join(', ')}${made.length > 6 ? ` and ${made.length - 6} more` : ''}</p>` : ''}</section>
      <p class="small muted mt-4">Ill, travelling, pregnant, or on medicine such as for diabetes? Ask your doctor before fasting, and break the fast if you feel faint. Your calorie goal stays the same; eat it between iftar and suhoor.</p>`;
  }

  /* ---------- Daily prayers (#/prayers) ---------- */
  const PRAY = ['fajr', 'dhuhr', 'asr', 'maghrib', 'isha'];
  const PRAY_NAME = { fajr: 'Fajr', dhuhr: 'Dhuhr', asr: 'Asr', maghrib: 'Maghrib', isha: 'Isha' };
  const prayName = (day, k) => (k === 'dhuhr' && fromKey(day).getDay() === 5 ? "Jumu'ah" : PRAY_NAME[k]);
  const prayed = (day, k) => hget(day, `rt:pray:${k}`);
  const kept = (v) => v === 1 || v === 3;
  /** How many of the day's five prayers are prayed or made up. */
  const prayCount = (day) => PRAY.filter((k) => kept(prayed(day, k))).length;
  /** The five times of a day in order (Isha can fall after midnight in summer); null without a place. */
  function prayTimes(day) {
    const c = place(), t = c && window.PF_PRAYER ? window.PF_PRAYER.times(fromKey(day), c) : null;
    return t && { ...t, isha: t.isha < t.maghrib ? t.isha + 1440 : t.isha };
  }
  /** Days in a row with all five, up to today; today only counts once it is complete. */
  function prayStreak(day = todayKey()) {
    let n = 0, k = prayCount(day) === 5 ? day : keyAdd(day, -1);
    while (prayCount(k) === 5) { n++; k = keyAdd(k, -1); }
    return n;
  }
  /** The missed days of each prayer that are still to make up, oldest first. */
  const prayOwed = () => Object.fromEntries(PRAY.map((k) => [k, Object.entries(state.hlog).filter(([id, v]) => v === 2 && id.endsWith(`|rt:pray:${k}`)).map(([id]) => id.slice(0, 10)).sort()]));
  function prayNext(day = todayKey()) {
    const t = prayTimes(day), n = new Date(), now = n.getHours() * 60 + n.getMinutes(), k = t && PRAY.find((x) => t[x] > now);
    return k ? `${prayName(day, k)} in ${span(t[k] - now)}` : `${prayCount(day)} of 5 prayed`;
  }
  /** Today: the five prayers to tick, once prayer times are set up or you have marked one this week. */
  function prayCard(day) {
    if (!(prayerCfg() || {}).on && !Array.from({ length: 7 }, (_, i) => keyAdd(day, -i)).some((d) => PRAY.some((k) => prayed(d, k) != null))) return '';
    const t = prayTimes(day);
    return `<section class="card pray-card mt-4" aria-label="Prayers">
      <div class="row-between"><a class="fast-head" href="#/prayers">${icon('prayer')} Prayers</a><span class="small muted" id="prayLeft">${prayNext(day)}</span></div>
      <div class="pray-row">${PRAY.map((k) => { const v = prayed(day, k), on = kept(v), name = prayName(day, k); return `<button class="pray-t" data-action="pray-mark" data-day="${day}" data-k="${k}" data-v="1" aria-pressed="${on}" aria-label="${name}${t ? `, ${clock(t[k])}` : ''}: ${on ? 'prayed, tap to undo' : v === 2 ? 'missed, tap to mark prayed' : 'mark prayed'}">
        <span class="rt-tick sm ${on ? 'on' : ''}">${on ? icon('check') : v === 2 ? icon('minus') : ''}</span><b>${name}</b>${t ? `<span class="muted">${clock(t[k])}</span>` : ''}</button>`; }).join('')}</div>
    </section>`;
  }
  let prayDay = null, prayMon = 0;   // the day picked on the page, and months back from this one
  function viewPrayers() {
    if (lastRouteKey !== location.hash) { prayDay = null; prayMon = 0; }
    const tk = todayKey(), day = prayDay || tk, t = prayTimes(day), c = place(), run = prayStreak(), ow = prayOwed(), owN = PRAY.reduce((a, k) => a + ow[k].length, 0);
    const first = new Date(fromKey(tk).getFullYear(), fromKey(tk).getMonth() + prayMon, 1, 12), m = first.getMonth(), start = dayKey(first);
    const days = Array.from({ length: new Date(first.getFullYear(), m + 1, 0).getDate() }, (_, i) => keyAdd(start, i)), full = days.filter((k) => prayCount(k) === 5).length;
    const blank = day < tk && PRAY.some((k) => prayed(day, k) == null);
    return `${back('Prayers')}
      <h1 class="h1 m-0">Daily prayers</h1>
      <p class="muted m-0 mt-1">${prayCount(tk)} of 5 today. ${run ? `${plural1(run, 'full day')} in a row.` : 'Mark all five to start a run of full days.'}</p>
      <section class="card mt-4"><h2 class="h3 m-0">${day === tk ? 'Today' : esc(fmtLong(fromKey(day)))}</h2>
        ${PRAY.map((k) => { const v = prayed(day, k), name = prayName(day, k); return `<div class="pray-line"><span class="grow"><b class="d-block">${name}</b>${t ? `<span class="small muted">${clock(t[k])}</span>` : ''}</span>
          <span class="pray-pick" role="group" aria-label="${name}"><button class="chip ${kept(v) ? 'on' : ''}" aria-pressed="${kept(v)}" data-action="pray-mark" data-day="${day}" data-k="${k}" data-v="1">${v === 3 ? 'Made up' : 'Prayed'}</button><button class="chip miss ${v === 2 ? 'on' : ''}" aria-pressed="${v === 2}" data-action="pray-mark" data-day="${day}" data-k="${k}" data-v="2">Missed</button></span></div>`; }).join('')}
        <div class="row gap-2 mt-3 wrap">${blank ? `<button class="btn subtle sm" data-action="pray-rest" data-day="${day}">Mark the rest prayed</button>` : ''}${day === tk ? '' : `<button class="btn ghost sm" data-action="pray-day" data-day="${tk}">Back to today</button>`}
        <button class="btn ghost sm" data-action="pray-sheet">${c ? 'Change city or method' : 'Choose city for the times'}</button></div></section>
      <section class="card mt-4"><div class="row-between"><button class="icon-btn round bare" data-action="pray-month" data-n="-1" aria-label="Month before">${icon('chevL')}</button>
          <h2 class="h3 m-0">${MONTHS[m]} ${first.getFullYear()}</h2><button class="icon-btn round bare" data-action="pray-month" data-n="1" aria-label="Month after" ${prayMon >= 0 ? 'disabled' : ''}>${icon('chevR')}</button></div>
        <p class="small muted m-0 mt-1 text-center">${plural1(full, 'full day')}. Tap a day to change it.</p>
        <div class="fast-grid">${['M', 'T', 'W', 'T', 'F', 'S', 'S'].map((w) => `<span class="pray-wd" aria-hidden="true">${w}</span>`).join('')}${'<span></span>'.repeat(planIdx(start))}${days.map((k, i) => { const n = prayCount(k), miss = PRAY.filter((x) => prayed(k, x) === 2).length; return `<button class="fast-d pray-d ${n === 5 ? 'ok' : ''} ${k === day ? 'now' : ''}" data-action="pray-day" data-day="${k}" aria-pressed="${k === day}" ${k > tk ? 'disabled' : ''} aria-label="${esc(fmtShort(fromKey(k)))}: ${n || miss ? `${n} of 5 prayed${miss ? `, ${miss} missed` : ''}` : 'not marked'}">${n === 5 ? icon('check') : `${i + 1}${n || miss ? `<small>${n}/5</small>` : ''}`}</button>`; }).join('')}</div></section>
      <section class="card mt-4"><div class="row-between"><h2 class="h3 m-0">Prayers to make up</h2><b class="num-lg">${owN}</b></div>
        <p class="small muted m-0 mt-1">${owN ? 'Counted from the prayers marked missed, oldest first.' : 'Nothing owed.'} A prayer you leave unmarked is not counted.</p>
        ${PRAY.filter((k) => ow[k].length).map((k) => `<div class="pray-line"><span class="grow"><b class="d-block">${PRAY_NAME[k]}</b><span class="small muted">${ow[k].length} to make up</span></span><button class="btn ghost sm" data-action="pray-made" data-k="${k}" aria-label="I made up one ${PRAY_NAME[k]}">Made one up</button></div>`).join('')}</section>`;
  }

  /* ---------- Weekly report (#/report) ---------- */
  /** Numbers of the week that starts on this Monday. Averages use only the days you logged. */
  function week(mon) {
    const tk = todayKey(), all = Array.from({ length: 7 }, (_, i) => keyAdd(mon, i)), days = all.filter((k) => k <= tk);
    const vals = (f) => all.map((k) => (k <= tk ? hget(k, f) : null)).map((v) => (v == null ? null : v));
    const avg = (f) => mean(vals(f).filter((v) => v != null && v > 0));
    const food = days.map((k) => { const m = state.meals.filter((x) => x.day === k); return m.length ? { kcal: m.reduce((a, x) => a + x.kcal, 0), protein: m.reduce((a, x) => a + (x.protein || 0), 0) } : null; }).filter(Boolean);
    const LF = state.life || {}, moods = days.map((k) => (LF[`j:${k}`] || {}).mood).filter((m) => m != null);
    const habits = Object.entries(LF).filter(([k, v]) => k.startsWith('hab:') && v).map(([k, v]) => ({ name: v.name, n: days.filter((d) => hget(d, `rt:${k}`) === 1).length }));
    const trained = all.filter((k) => workoutsOn(k).length).length;
    return { mon, n: days.length, over: all[6] < tk, weight: avg('weight'), steps: avg('steps'), sleep: avg('sleep'), water: avg('water'),
      logged: { weight: vals('weight').filter((v) => v > 0).length, steps: vals('steps').filter((v) => v > 0).length, sleep: vals('sleep').filter((v) => v > 0).length, water: vals('water').filter((v) => v > 0).length, food: food.length, mood: moods.length },
      bars: { steps: vals('steps'), sleep: vals('sleep'), water: vals('water') },
      kcal: mean(food.map((x) => x.kcal)), protein: mean(food.map((x) => x.protein)), mood: mean(moods), habits,
      trained, planned: all.filter((k) => sessionFor(fromKey(k)).length).length, fasts: days.filter((k) => [1, 3].includes(hget(k, 'fast'))).length, prayers: days.reduce((a, k) => a + prayCount(k), 0),
      open: all.includes(tk) && sessionFor(fromKey(tk)).length > 0 && !workoutsOn(tk).length };   // today's session can still be done
  }
  /** The one thing to work on: whatever was furthest below its goal. Null when nothing was, or too little is logged. */
  function focus(w) {
    const h = hp(), c = [];
    const add = (id, have, goal, days) => { if (have != null && goal && days >= 3 && have < goal * 0.95) c.push({ id, r: have / goal }); };
    add('steps', w.steps, h.stepGoal || HDEF.stepGoal, w.logged.steps);
    add('sleep', w.sleep, h.sleepGoal || HDEF.sleepGoal, w.logged.sleep);
    add('water', w.water, waterGoal(), w.logged.water);
    if (w.planned && w.over && w.trained < w.planned) c.push({ id: 'workouts', r: w.trained / w.planned });
    return c.sort((a, b) => a.r - b.r)[0]?.id || null;
  }
  const FOCUS = {
    steps: () => `Steps. One more 15-minute walk a day is about 1,500 steps.`,
    sleep: () => `Sleep. Put the phone away 20 minutes earlier each night.`,
    water: () => `Water. Drink a glass before each meal: that is up to a litre a day.`,
    workouts: () => `Workouts. A short session beats a skipped one: do the first two exercises, then decide.`,
  };
  let repOff = null;   // weeks back from this one; null = the last full week (from Monday to Saturday), or this one on Sunday
  const thisMon = () => weekStart(todayKey());
  const repDefault = () => (planIdx(todayKey()) === 6 ? 0 : -1);
  const weekName = (mon) => `${esc(fmtShort(fromKey(mon)).slice(4))} – ${esc(fmtShort(fromKey(keyAdd(mon, 6))).slice(4))}`;
  function reportBanner(day) {
    const i = planIdx(day);
    if (i !== 6 && i !== 0) return '';
    const w = week(i === 6 ? weekStart(day) : keyAdd(weekStart(day), -7)), any = w.trained || Object.values(w.logged).some((n) => n >= 2);
    return any ? `<a class="intro-row mt-3" href="#/report">${icon('chart')}<span class="grow">Your <b>weekly report</b> is ready</span>${icon('chevR')}</a>` : '';
  }
  function viewReport() {
    const off = repOff ?? repDefault(), mon = keyAdd(thisMon(), off * 7), w = week(mon), p = week(keyAdd(mon, -7));
    const h = hp(), foc = focus(w), any = w.trained || Object.values(w.logged).some(Boolean) || w.habits.some((x) => x.n);
    const diff = (a, b, fmt, unit = '') => (a == null || b == null ? 'No week before to compare' : Math.abs(a - b) < 1e-9 || fmt(Math.abs(a - b)) === fmt(0) ? 'Same as the week before' : `${fmt(Math.abs(a - b))}${unit} ${a > b ? 'more' : 'less'} than the week before`);
    const bars = (vals, goal, f, what) => { const max = Math.max(goal, ...vals.map((v) => v || 0)); return `<div class="wk-bars" role="img" aria-label="${what} by day: ${vals.map((v, i) => `${WEEKDAY_LONG[(i + 1) % 7]} ${v ? f(v) : 'nothing logged'}`).join(', ')}"><span class="goal" style="bottom:${(goal / max) * 100}%"></span>${vals.map((v) => `<i class="${v >= goal ? 'hit' : ''}" style="height:${v ? Math.max(4, (v / max) * 100) : 0}%"></i>`).join('')}</div><div class="wk-bars-l small muted" aria-hidden="true">${['M', 'T', 'W', 'T', 'F', 'S', 'S'].map((x) => `<span>${x}</span>`).join('')}</div>`; };
    const card = (title, big, sub, extra = '') => `<section class="card mt-4 rep"><div class="row-between"><h2 class="h3 m-0">${title}</h2><b class="num-lg">${big}</b></div><p class="small muted m-0 mt-1">${sub}</p>${extra}</section>`;
    const n = (k) => `${w.logged[k]} of ${w.n} days logged`;
    const hs = [...w.habits].sort((a, b) => b.n - a.n), best = hs[0], weak = hs[hs.length - 1];
    const dw = w.weight != null && p.weight != null ? w.weight - p.weight : null;
    return `${back('Weekly report')}
      <h1 class="h1 m-0">${off === 0 ? 'This week' : off === -1 ? 'Last week' : 'Week report'}</h1>
      <div class="day-nav card flat soft mt-3">
        <button class="icon-btn round bare" data-action="report-week" data-n="-1" aria-label="Week before">${icon('chevL')}</button>
        <div class="text-center"><div class="fw-bold">${weekName(mon)}</div><div class="muted small">${off === 0 && w.n < 7 ? `${w.n} of 7 days so far` : 'Monday to Sunday'}</div></div>
        <button class="icon-btn round bare" data-action="report-week" data-n="1" aria-label="Week after" ${off >= 0 ? 'disabled' : ''}>${icon('chevR')}</button></div>
      ${!any ? `<section class="card soft mt-4"><p class="muted m-0">Nothing logged in this week.</p><a class="btn block mt-3" href="#/track/habits">Open daily log</a></section>` : `
      <section class="card mt-4 rep-focus"><h2 class="h3 m-0">${foc ? 'One thing for next week' : 'Keep going'}</h2><p class="m-0 mt-1">${foc ? FOCUS[foc]() : w.logged.steps + w.logged.sleep + w.logged.water < 6 ? 'Log steps, sleep or water on a few more days, and this page can tell you what to work on.' : 'Everything you logged was at or close to its goal.'}</p></section>
      ${w.weight != null ? card('Weight', `${r1(w.weight).toFixed(1)} kg`, `${dw == null ? 'No week before to compare' : Math.abs(dw) < 0.05 ? 'Same as the week before' : `${Math.abs(r1(dw)).toFixed(1)} kg ${dw < 0 ? 'down' : 'up'} from the week before`} · average of ${plural1(w.logged.weight, 'weigh-in')}`) : ''}
      ${w.planned || w.trained ? card('Workouts', `${w.trained} of ${w.planned}`, w.trained >= w.planned ? 'Every planned session done.' : w.over ? `${plural1(w.planned - w.trained, 'planned session')} missed.` : w.n === 7 ? [w.planned - w.trained - (w.open ? 1 : 0) > 0 ? `${plural1(w.planned - w.trained - (w.open ? 1 : 0), 'planned session')} missed.` : '', w.open ? "Today's is still open." : ''].filter(Boolean).join(' ') : `${w.planned - w.trained} still to go this week.`) : ''}
      ${w.steps != null ? card('Steps', nf(w.steps), `A day · ${diff(w.steps, p.steps, nf)} · ${n('steps')}`, bars(w.bars.steps, h.stepGoal || HDEF.stepGoal, nf, 'Steps')) : ''}
      ${w.sleep != null ? card('Sleep', fmtSleep(w.sleep), `A night · ${diff(w.sleep, p.sleep, (v) => `${Math.round(v)}`, ' min')} · ${n('sleep')}`, bars(w.bars.sleep, h.sleepGoal || HDEF.sleepGoal, fmtSleep, 'Sleep')) : ''}
      ${w.water != null ? card('Water', `${L1(w.water)} L`, `A day · ${diff(w.water, p.water, L1, ' L')} · ${n('water')}`, bars(w.bars.water, waterGoal(), (v) => `${L1(v)} litres`, 'Water')) : ''}
      ${w.kcal != null ? card('Food', `${nf(w.kcal)} kcal`, `A day with ${nf(w.protein)} g protein · ${n('food')}`) : ''}
      ${w.mood != null ? card('Mood', ['Rough', 'Low', 'Okay', 'Good', 'Great'][Math.round(w.mood)], `Average of ${plural1(w.logged.mood, 'day')}`) : ''}
      ${hs.length ? card('Your habits', `${hs.reduce((a, x) => a + x.n, 0)} done`, hs.length > 1 && best.n !== weak.n ? `Best: ${esc(best.name)}, ${best.n} of ${w.n} days. Needs a push: ${esc(weak.name)}, ${weak.n} of ${w.n}.` : `${hs.map((x) => `${esc(x.name)} ${x.n} of ${w.n} days`).join(', ')}.`) : ''}
      ${w.fasts ? card('Fasting', plural1(w.fasts, 'fast'), 'Marked as fasted this week.') : ''}
      ${w.prayers ? card('Prayers', `${w.prayers} of ${w.n * 5}`, 'Prayed or made up.') : ''}`}`;
  }

  /* ---------- Strength records (#/records) ---------- */
  /** Estimated one-rep max (Epley) for one dumbbell; only from sets of 12 reps or fewer, where the estimate holds. */
  const est1 = (kg, reps) => (kg > 0 && reps > 0 && reps <= 12 ? kg * (reps === 1 ? 1 : 1 + reps / 30) : null);
  const byTime = () => [...state.workouts].sort((a, b) => (a.at < b.at ? -1 : 1));
  /** The best single set of this exercise before now, or null. */
  function bestSet(progId, list = state.workouts) {
    let b = null;
    for (const w of list) for (const e of w.entries || []) if (e.progId === progId) for (const v of e.values || []) if (v > 0 && (b == null || v > b)) b = v;
    return b;
  }
  /** Did this set beat your best? The first time you do an exercise is not a record: there is nothing to beat. */
  const beats = (progId, v, list) => { const b = bestSet(progId, list); return b != null && v > b ? b : null; };
  function records() {
    const best = {}, news = [];
    for (const w of byTime()) for (const e of w.entries || []) {
      const ref = PROG[e.progId]; if (!ref) continue;
      const top = Math.max(0, ...(e.values || [])); if (!top) continue;
      const kg = ref.p.weight || 0, o = est1(kg, Math.max(0, ...e.values.filter((v) => v <= 12))), id = ref.cat.id;
      const r = (best[id] = best[id] || { cat: ref.cat, by: {}, est: null });
      const had = r.by[e.progId];
      if (had && top > had.v) news.push({ p: ref.p, v: top, was: had.v, at: w.at });
      if (!had || top > had.v) r.by[e.progId] = { v: top, at: w.at };
      if (o && (!r.est || o > r.est.v)) r.est = { v: o, at: w.at };
      if (r.idx == null || ref.idx > r.idx) { r.idx = ref.idx; r.top = ref.p; }
    }
    return { best: Object.values(best), news: news.reverse() };
  }
  const moved = (e) => { const ref = PROG[e.progId]; return ref && ref.p.weight ? ref.p.weight * (ref.p.perSide ? 2 : 1) * (e.values || []).reduce((a, v) => a + (Number(v) || 0), 0) : 0; };
  /** Kilos moved per week: dumbbell weight times reps, both sides counted for one-sided exercises. */
  function volume(weeks = 8) {
    const mon = thisMon(), out = Array.from({ length: weeks }, (_, i) => ({ mon: keyAdd(mon, -7 * (weeks - 1 - i)), kg: 0 }));
    for (const w of state.workouts) { const k = weekStart(dayKey(new Date(w.at))), row = out.find((x) => x.mon === k); if (!row) continue;
      for (const e of w.entries || []) row.kg += moved(e); }
    return out;
  }
  /** The week before, up to the same weekday as today: an unfinished week is not compared with a full one. */
  function movedByNow() {
    const from = keyAdd(thisMon(), -7), to = keyAdd(todayKey(), -7);
    return Math.round(state.workouts.reduce((sum, w) => { const k = dayKey(new Date(w.at)); return k < from || k > to ? sum : sum + (w.entries || []).reduce((a, e) => a + moved(e), 0); }, 0) * 1e6) / 1e6;
  }
  const amount = (p, v) => (p.type === 'hold' ? `${v} s` : plural1(v, 'rep'));
  function viewRecords() {
    const { best, news } = records(), vol = volume(), max = Math.max(...vol.map((x) => x.kg)), cur = vol[vol.length - 1].kg, i = planIdx(todayKey()), sunday = i === 6, prev = sunday ? vol[vol.length - 2].kg : movedByNow();
    const db = best.filter((b) => b.top.weight != null), bw = best.filter((b) => b.top.weight == null);
    const line = (b) => { const s = b.by[b.top.id]; return `<a class="list-item more-item" href="#/exercise/${b.top.id}"><span class="grow">${esc(b.cat.name)}<span class="li-sub">${esc(b.top.weight ? `${b.top.weight} kg` : b.top.name)} · ${esc(fmtShort(new Date(s.at)))}</span></span><span class="text-right"><b>${amount(b.top, s.v)}</b>${b.est ? `<span class="li-sub">max about ${r1(b.est.v)} kg</span>` : ''}</span></a>`; };
    return `${back('Strength records')}
      <h1 class="h1 m-0">Strength records</h1>
      <p class="muted m-0 mt-1">Your best set of the hardest version of each exercise.</p>
      ${!best.length ? `<section class="card soft mt-4"><p class="muted m-0">Finish a workout and your best sets appear here.</p>${selectedDay === todayKey() && sessionFor(new Date()).length ? `<button class="btn block mt-3" data-action="start-workout">${icon('play')} Start workout</button>` : '<a class="btn block mt-3" href="#/exercises">Choose an exercise</a>'}</section>` : `
      ${news.length ? `<h2 class="group-label">Latest records</h2><div class="list-group">${news.slice(0, 5).map((r) => `<div class="list-item static gap-3">${icon('trophy', 'class="c-warn"')}<span class="grow">${esc(r.p.name)}<span class="li-sub">${esc(fmtShort(new Date(r.at)))} · was ${amount(r.p, r.was)}</span></span><b>${amount(r.p, r.v)}</b></div>`).join('')}</div>` : ''}
      ${max ? `<section class="card mt-4"><div class="row-between"><h2 class="h3 m-0">Weight moved this week${sunday ? '' : ' so far'}</h2><b class="num-lg">${nf(cur)} kg</b></div><p class="small muted m-0 mt-1">${prev ? `${nf(prev)} kg ${sunday ? 'the week before' : `by ${WEEKDAY_LONG[(i + 1) % 7]} last week`}. ` : ''}Dumbbell weight times reps, last 8 weeks.</p>
        <div class="wk-bars" role="img" aria-label="Weight moved by week: ${vol.map((x) => `${fmtShort(fromKey(x.mon)).slice(4)} ${nf(x.kg)} kg`).join(', ')}">${vol.map((x, i) => `<i class="${i === vol.length - 1 ? 'hit' : ''}" style="height:${x.kg ? Math.max(4, (x.kg / max) * 100) : 0}%"></i>`).join('')}</div><div class="wk-bars-l small muted" aria-hidden="true">${vol.map((x) => `<span>${esc(fmtShort(fromKey(x.mon)).slice(4))}</span>`).join('')}</div></section>` : ''}
      ${db.length ? `<h2 class="group-label">Dumbbells</h2><div class="list-group">${db.map(line).join('')}</div>` : ''}
      ${bw.length ? `<h2 class="group-label">Bodyweight</h2><div class="list-group">${bw.map(line).join('')}</div>` : ''}
      <p class="small muted mt-3">"Max" is an estimate for one rep with one dumbbell, worked out from your sets of 12 or fewer. You never need to test it.</p>`}`;
  }

  /* ---------- Progress photos (#/photos), only on this device ---------- */
  const POSES = [['front', 'Front'], ['side', 'Side'], ['back', 'Back']];
  let shots = null, pose = 'front', pickA = null, pickB = null, urls = {};
  const db = () => new Promise((ok, no) => { const q = indexedDB.open('mizan-photos', 1); q.onupgradeneeded = () => q.result.createObjectStore('photos', { keyPath: 'id' }); q.onsuccess = () => ok(q.result); q.onerror = () => no(q.error); });
  const tx = async (mode, fn) => { const d = await db(); try { return await new Promise((ok, no) => { const t = d.transaction('photos', mode), r = fn(t.objectStore('photos')); t.oncomplete = () => ok(r && r.result); t.onerror = t.onabort = () => no(t.error); }); } finally { d.close(); } };
  async function loadShots() {
    try { shots = (await tx('readonly', (s) => s.getAll())).sort((a, b) => (a.day + a.at < b.day + b.at ? -1 : 1)); } catch { shots = []; shots.failed = true; }
    if (onPhotos()) rerender();
  }
  const url = (s) => (urls[s.id] = urls[s.id] || URL.createObjectURL(s.blob));
  const wipePhotos = async () => { Object.values(urls).forEach((u) => URL.revokeObjectURL(u)); urls = {}; shots = null; pickA = pickB = null; localStorage.removeItem(KEY); try { await tx('readwrite', (s) => s.clear()); } catch { /* no database, nothing to delete */ } };
  /* The lock: the device's own fingerprint, face or PIN, asked through the browser (WebAuthn). Mizan only hears yes or no.
     It asks each time you open the page and again after you leave it. Browsers and devices without it show the page as before.
     Nothing can lock you out: "Set it up again" also needs the fingerprint or PIN. A website cannot block screenshots. */
  const KEY = 'mizan-photo-lock';
  let canLock = null, unlocked = false, busyAt = 0;
  const onPhotos = () => parseRoute().name === 'photos';
  const askDevice = async () => { try { canLock = !!(window.PublicKeyCredential && navigator.credentials && await PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable()); } catch { canLock = false; } if (onPhotos()) rerender(); };
  const b64 = (buf) => btoa(String.fromCharCode(...new Uint8Array(buf))), bytes = (s) => Uint8Array.from(atob(s), (c) => c.charCodeAt(0));
  const random = (n) => crypto.getRandomValues(new Uint8Array(n));
  async function unlock(fresh) {
    const id = fresh ? null : localStorage.getItem(KEY);
    try {
      if (id) {
        const r = await navigator.credentials.get({ publicKey: { challenge: random(32), allowCredentials: [{ type: 'public-key', id: bytes(id), transports: ['internal'] }], userVerification: 'required', timeout: 60000 } });
        if (!(new Uint8Array(r.response.authenticatorData)[32] & 4)) throw new Error('not verified');      // bit 4: fingerprint, face or PIN was checked
      } else {
        const r = await navigator.credentials.create({ publicKey: { challenge: random(32), rp: { name: 'Mizan' }, user: { id: random(16), name: 'Progress photos', displayName: 'Progress photos' },
          pubKeyCredParams: [{ type: 'public-key', alg: -7 }, { type: 'public-key', alg: -257 }], authenticatorSelection: { authenticatorAttachment: 'platform', residentKey: 'discouraged', userVerification: 'required' }, timeout: 60000 } });
        localStorage.setItem(KEY, b64(r.rawId));
      }
      unlocked = true;
    } catch { toast('Not unlocked. Try again.'); }
    if (onPhotos()) rerender();
  }
  function lockPhotos() {
    if (!unlocked) return;
    unlocked = false; busyAt = 0; Object.values(urls).forEach((u) => URL.revokeObjectURL(u)); urls = {}; shots = null;
    if (onPhotos()) { if (sheetOpen()) closeSheet(); rerender(); }
  }
  // Leaving the page or the app locks it, except while you are in the camera or the picture picker (five minutes at most).
  window.addEventListener('hashchange', () => { if (!onPhotos()) lockPhotos(); });
  document.addEventListener('visibilitychange', () => { if (document.hidden) { if (!busyAt) lockPhotos(); } else { if (busyAt && Date.now() - busyAt > 300000) lockPhotos(); busyAt = 0; } });
  document.addEventListener('click', (e) => { if (e.target.dataset && 'phFile' in e.target.dataset) busyAt = Date.now(); });
  document.addEventListener('cancel', (e) => { if (e.target.dataset && 'phFile' in e.target.dataset) busyAt = 0; }, true);
  const viewLocked = () => `${back('Progress photos')}
      <section class="card mt-4 ph-lock">${icon('lock', 'class="icon-xl"')}<h1 class="h2 m-0 mt-3">Your photos are locked</h1>
        <p class="muted m-0 mt-1">Open them with this device's fingerprint, face or PIN.</p>
        <button class="btn block lg mt-4" data-action="ph-unlock">Unlock</button>
        ${localStorage.getItem(KEY) ? '<button class="link-btn mt-2" data-action="ph-relock">Does it not work? Set it up again</button>' : '<p class="small muted m-0 mt-3">The first time, your browser asks to save a passkey. That is what it checks your fingerprint with.</p>'}</section>`;
  function viewPhotos() {
    if (canLock === null) { askDevice(); return `${back('Progress photos')}<h1 class="h1 m-0">Progress photos</h1><p class="muted">Opening your photos…</p>`; }
    if (canLock && !unlocked) return viewLocked();
    if (!shots) { loadShots(); return `${back('Progress photos')}<h1 class="h1 m-0">Progress photos</h1><p class="muted">Opening your photos…</p>`; }
    const mine = shots.filter((s) => s.pose === pose), a = mine.find((s) => s.id === pickA) || mine[0], b = mine.find((s) => s.id === pickB) || mine[mine.length - 1];
    const kgOn = (d) => { for (let i = 0; i < 7; i++) { const v = hget(keyAdd(d, -i), 'weight'); if (v) return `${r1(v)} kg`; } return ''; };
    const label = (s) => `${esc(fmtShort(fromKey(s.day)))} ${s.day.slice(0, 4)}`;
    const side = (s, w) => `<figure class="ph-cmp"><img src="${url(s)}" alt="${w}, ${label(s)}"><figcaption><b>${w}</b> ${label(s)}${kgOn(s.day) ? ` · ${kgOn(s.day)}` : ''}</figcaption></figure>`;
    const gap = a && b ? Math.round((fromKey(b.day) - fromKey(a.day)) / 864e5) : 0;
    return `${back('Progress photos')}
      <h1 class="h1 m-0">Progress photos</h1>
      <p class="muted m-0 mt-1">Only on this device. Never uploaded, synced or part of a backup.</p>
      <p class="small muted m-0 mt-1">${canLock ? 'Locks again when you leave this page. ' : 'This browser has no fingerprint or PIN check, so the page is not locked. '}A website cannot block screenshots; the Mizan app for Android can.</p>
      ${shots.failed ? '<p class="card soft mt-4">This browser does not let Mizan keep photos (private window?). Open Mizan in a normal window.</p>' : `
      <div class="segmented mt-3" role="tablist" aria-label="Pose" style="--n:3;--i:${POSES.findIndex(([k]) => k === pose)}">${POSES.map(([k, l]) => `<button role="tab" aria-selected="${pose === k}" data-action="ph-pose" data-k="${k}">${l}</button>`).join('')}</div>
      <label class="btn block lg mt-4 ph-add">${icon('plus')} Add a ${pose} photo<input type="file" accept="image/*" data-ph-file class="sr-only"></label>
      ${!mine.length ? `<p class="card soft muted mt-4">No ${pose} photos yet. Stand in the same spot with the same light, once every two weeks.</p>` : `
      ${a !== b ? `<section class="card mt-4"><h2 class="h3 m-0">${gap ? `${plural1(gap, 'day')} apart` : 'Same day'}</h2><div class="ph-pair">${side(a, 'Before')}${side(b, 'After')}</div></section>` : ''}
      <h2 class="group-label">All ${pose} photos</h2>
      <div class="ph-grid">${[...mine].reverse().map((s) => `<button class="ph-th" data-action="ph-open" data-id="${s.id}" aria-label="Photo of ${label(s)}"><img src="${url(s)}" alt=""><span>${label(s)}</span></button>`).join('')}</div>`}`}`;
  }
  function photoSheet(id) {
    const s = (shots || []).find((x) => x.id === id); if (!s) return;
    const many = shots.filter((x) => x.pose === s.pose).length > 1;
    openSheet(fmtShort(fromKey(s.day)), `<img class="ph-big" src="${url(s)}" alt="${esc(s.pose)} photo">
      <div class="field"><label for="phD">Date</label><input class="input" id="phD" type="date" max="${todayKey()}" value="${s.day}"></div>
      <button class="btn block mt-3" data-action="ph-date" data-id="${s.id}">Save date</button>
      ${many ? `<div class="row gap-2 mt-3"><button class="btn ghost grow" data-action="ph-pick" data-s="a" data-id="${s.id}">Use as before</button><button class="btn ghost grow" data-action="ph-pick" data-s="b" data-id="${s.id}">Use as after</button></div>` : ''}
      <button class="btn ghost block mt-3" data-action="ph-del" data-id="${s.id}">${icon('trash')} Delete photo</button>`);
  }
  async function addPhoto(file) {
    try {
      // Redrawing the picture makes it smaller and drops what the camera wrote into it (place, device).
      const bmp = await createImageBitmap(file, { imageOrientation: 'from-image' }), k = Math.min(1, 1280 / Math.max(bmp.width, bmp.height)), c = document.createElement('canvas');
      c.width = Math.round(bmp.width * k); c.height = Math.round(bmp.height * k); c.getContext('2d').drawImage(bmp, 0, 0, c.width, c.height);
      const blob = await new Promise((r) => c.toBlob(r, 'image/jpeg', 0.82));
      if (!blob) throw new Error('no picture');
      await tx('readwrite', (s) => s.put({ id: Math.random().toString(36).slice(2, 10), day: todayKey(), at: new Date().toISOString(), pose, blob }));
      pickB = null; if (navigator.storage && navigator.storage.persist) navigator.storage.persist().catch(() => {});   // ask the browser not to clear them
      await loadShots(); toast('Photo added');
    } catch { toast('That photo could not be saved. Try another one.'); }
  }
  document.addEventListener('change', (e) => { const f = e.target.dataset && 'phFile' in e.target.dataset && e.target.files[0]; if (f) addPhoto(f); });
  setInterval(() => { const o = document.getElementById('fastLeft'); if (o) o.textContent = countdown(); const q = document.getElementById('prayLeft'); if (q) q.textContent = prayNext(); }, 30000);

  const setCfg = (patch) => { state.hprofile.ramadan = { on: false, shift: 0, ...(rcfg() || {}), ...patch }; save(); rerender(); };
  const setFast = (day, v) => { hset(day, 'fast', v); save(); rerender(); };
  const setPray = (day, k, v) => { hset(day, `rt:pray:${k}`, v); save(); rerender(); };
  const actions = {
    // Tapping what is already chosen clears it; "Made up" sits in Prayed's place, so it clears the same way.
    'pray-mark': (el) => { const { day, k } = el.dataset, v = Number(el.dataset.v), was = prayed(day, k); if (v === 1 && !kept(was)) tapBuzz(); setPray(day, k, was === v || (v === 1 && was === 3) ? null : v); },
    'pray-rest': (el) => { const d = el.dataset.day; PRAY.forEach((k) => { if (prayed(d, k) == null) hset(d, `rt:pray:${k}`, 1); }); save(); rerender(); },
    'pray-day': (el) => { prayDay = el.dataset.day; if (prayDay === todayKey()) prayMon = 0; rerender(); },
    'pray-month': (el) => { prayMon = Math.min(0, prayMon + Number(el.dataset.n)); rerender(); },
    'pray-made': (el) => { const k = el.dataset.k, d = prayOwed()[k][0]; if (!d) return; setPray(d, k, 3); tapBuzz(); toast(`${PRAY_NAME[k]} of ${fmtShort(fromKey(d))} made up`); },
    'fast-toggle': () => { const on = !(rcfg() || {}).on; setCfg({ on }); toast(on ? 'Ramadan mode is on' : 'Ramadan mode is off'); },
    'fast-shift': (el) => setCfg({ shift: Number(el.dataset.n) }),
    'fast-mark': (el) => { const v = Number(el.dataset.v), d = el.dataset.day; setFast(d, hget(d, 'fast') === v ? null : v); },
    'fast-cycle': (el) => { const d = el.dataset.day, v = hget(d, 'fast'); setFast(d, v == null ? 1 : v === 2 ? null : 2); },
    'fast-extra': (el) => { const d = el.dataset.day, on = hget(d, 'fast') !== 3; setFast(d, on ? 3 : null); toast(on ? 'Fast added. Routine follows it.' : 'Fast removed'); },
    'report-week': (el) => { repOff = Math.min(0, (repOff ?? repDefault()) + Number(el.dataset.n)); rerender(); },
    'ph-unlock': () => unlock(false),
    'ph-relock': () => unlock(true),
    'ph-pose': (el) => { pose = el.dataset.k; pickA = pickB = null; rerender(); },
    'ph-open': (el) => photoSheet(el.dataset.id),
    'ph-pick': (el) => { if (el.dataset.s === 'a') pickA = el.dataset.id; else pickB = el.dataset.id; closeSheet(); rerender(); },
    'ph-date': async (el) => { const s = shots.find((x) => x.id === el.dataset.id), d = $('#phD').value; if (!s || !d || d > todayKey()) { toast('Pick a day up to today.'); return; } await tx('readwrite', (st) => st.put({ ...s, day: d })); closeSheet(); await loadShots(); },
    'ph-del': (el) => { const id = el.dataset.id; askConfirm({ title: 'Delete this photo?', text: 'It is only on this device, so it cannot be brought back.', ok: 'Delete photo', cancel: 'Keep it', danger: true }, async () => { await tx('readwrite', (s) => s.delete(id)); if (urls[id]) { URL.revokeObjectURL(urls[id]); delete urls[id]; } await loadShots(); toast('Photo deleted'); }); },
  };
  return { views: { report: viewReport, fasting: viewFasting, prayers: viewPrayers, records: viewRecords, photos: viewPhotos }, actions,
    prayCard, prayCount, prayStreak, prayOwed, fastDay, fastCard, isFast, fastTimes, dryAt, ramadan, owed, week, focus, reportBanner, amount, est1, bestSet, beats, records, volume, wipePhotos };
})();
