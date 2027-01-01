/* Tests of plus.js (weekly report, fasting, records, photos) in the real website.
   Run: python3 -m http.server 8765 &   then   node tools/test-plus.js */
const { chromium } = require('playwright');
const assert = require('assert');
const BASE = process.env.BASE || 'http://localhost:8765/index.html';
(async () => {
  const b = await chromium.launch(); let n = 0;
  const ok = (name, a, e) => { assert.deepStrictEqual(a, e, name); n++; };
  const c = await b.newContext({ timezoneId: 'Europe/Berlin', viewport: { width: 412, height: 900 }, reducedMotion: 'reduce' });
  const p = await c.newPage(), errs = []; p.on('pageerror', (e) => errs.push(e.message));
  await p.clock.install({ time: new Date('2027-02-10T12:00:00') });       // a Wednesday in Ramadan
  // Used before (no first-time setup), with shifts that take turns every week
  await p.addInitScript(() => { if (!localStorage.getItem('pf2_state')) localStorage.setItem('pf2_state', JSON.stringify({ setupDone: true, hprofile: { 'shift|2026-11-23': 'evening', shiftDays: '1,2,3,4,5' } })); });
  await p.goto(BASE); await p.clock.runFor(800);
  const go = async (r) => { await p.evaluate(() => save()); await p.goto(`${BASE}#/${r}`); await p.reload(); await p.clock.runFor(600); };

  // Groceries around Christmas: shops are closed from Friday to Sunday
  { const q = await (await b.newContext({ timezoneId: 'Europe/Berlin', viewport: { width: 412, height: 900 }, reducedMotion: 'reduce' })).newPage(); q.on('pageerror', (e) => errs.push(e.message));
    await q.addInitScript(() => localStorage.setItem('pf2_state', JSON.stringify({ setupDone: true })));
    const at = async (t, route) => { await q.clock.setFixedTime(new Date(t)); await q.goto(`${BASE}#/${route}`); await q.reload(); await q.waitForTimeout(400); };
    const banner = () => q.evaluate(() => [...document.querySelectorAll('.banner')].map((x) => x.innerText).filter((x) => /meal plan is ready/.test(x)).map((x) => x.split('\n')[0]));
    await q.clock.install({ time: new Date('2026-12-23T18:30:00') });
    await at('2026-12-18T18:30:00', 'today'); ok('an ordinary Friday', await banner(), ["Next week's meal plan is ready. Shop tomorrow: shops are closed on Sunday."]);
    await at('2026-12-23T18:30:00', 'today'); ok('reminder before Christmas', await banner(), ["Next week's meal plan is ready. Shop tomorrow: shops are closed after that until Monday. Many close around 14:00 on 24 December."]);
    await at('2026-12-25T10:00:00', 'today'); ok('Christmas Day', await banner(), ["Next week's meal plan is ready. Shops are closed until Monday, so shop then."]);
    await q.click('[data-action="open-groceries"]'); await q.waitForTimeout(300);
    ok('said on the list too', await q.textContent('.note-box'), 'Shops are closed until Monday, so shop then.');
    await at('2026-12-28T09:00:00', 'today'); ok('open again on Monday', await banner(), ["This week's meal plan is ready. Shops are open again today."]);
    // The holidays of one state, chosen under Profile: All Saints' Day on Monday 1 November 2027
    await at('2027-10-30T09:00:00', 'today'); const all = await q.evaluate(() => window.PF_SHOPS.advice(todayKey()));
    await q.goto(`${BASE}#/profile`); await q.waitForTimeout(400); await q.click('[data-action="holidays"]'); await q.selectOption('#hoLand', 'NW'); await q.waitForTimeout(200);
    ok('state holidays', [all, await q.evaluate(() => [window.PF_SHOPS.advice(todayKey()), state.hprofile.land, document.querySelector('[data-action="holidays"]').innerText.replace(/\s+/g, ' ')])],
      ['Shops are closed tomorrow, so shop today.', ['Shops are closed from tomorrow until Tuesday, so shop today.', 'NW', 'Public holidays North Rhine-Westphalia']]);
    await q.evaluate(() => { state.hprofile.land = ''; save(); }); await at('2026-12-28T09:00:00', 'today');
    // What is left unticked counts as not bought: nothing until the first tick, then meals use what there is
    const day = () => q.evaluate(() => { const wk = weekStart(todayKey()); return { left: untickedFor(wk).length, text: [0, 1, 2, 3, 4, 5, 6].map((i) => dayInfo(i, wk).meals.map((m) => m.text).join('|')).join('\n'), needs: [0, 1, 2, 3, 4, 5, 6].flatMap((i) => stillNeeds(dayInfo(i, wk))) }; });
    const before = await day(); ok('nothing ticked, nothing changes', [before.left, before.needs], [0, []]);
    await q.evaluate(() => { const wk = weekStart(todayKey()); for (const s of groceryList(wk).sections) for (const i of s.items) if (!['eggs', 'chicken'].includes(i.id)) state.grocery[`${wk}|${i.id}`] = 1; save(); });
    const after = await day(); ok('two left unticked', after.left, 2); assert.notStrictEqual(after.text, before.text); assert.ok(!/Boiled eggs|omelette/.test(after.text), after.text);
    await q.evaluate(() => { location.hash = '#/meals/grocery'; }); await q.waitForTimeout(300);
    ok('the list says so', (await q.locator('.note-box').allTextContents()).some((x) => x === '2 not ticked. They count as not bought, so your meals use other food where they can.'), true);
    const t = await q.evaluate(() => { unticked.sig = ''; const a = performance.now(); dayInfo(0); const b = performance.now(); for (let i = 0; i < 7; i++) dayInfo(i); return [b - a, performance.now() - b]; }); console.log('  first / next seven days (ms)', t.map(Math.round).join(' / '));
    await q.context().close(); }

  // Dates: Umm al-Qura, with your own shift
  ok('Ramadan 2027', await p.evaluate(() => PF_PLUS.ramadan('2026-12-24')), { start: '2027-02-08', end: '2027-03-08', days: 29 });
  ok('off by default', await p.evaluate(() => PF_PLUS.isFast('2027-02-10')), false);
  await p.evaluate(() => { state.hprofile.prayer = { on: true, method: 'mwl', asr: 'hanafi', lat: 52.52, lon: 13.405, place: 'Berlin' }; state.hprofile.ramadan = { on: true, shift: 1 }; save(); });
  ok('a day later', await p.evaluate(() => [PF_PLUS.isFast('2027-02-08'), PF_PLUS.isFast('2027-02-09'), PF_PLUS.isFast('2027-03-09'), PF_PLUS.isFast('2027-03-10')]), [false, true, true, false]);
  await p.evaluate(() => { state.hprofile.ramadan.shift = 0; save(); });

  // Every fasting day: nothing to eat or drink between Fajr and Maghrib, meals all still there, iftar on time, work not moved
  const bad = await p.evaluate(() => { const out = [];
    for (let k = '2027-02-08'; k <= '2027-03-08'; k = keyAdd(k, 1)) for (const days of [[0, 1, 2, 3, 4, 5, 6], []]) { state.trainingDays = days;
      const f = PF_PLUS.fastTimes(k), T = dayTimeline(k), at = (x) => T.find((i) => i.key === x), sh = shiftOn(k);
      for (const i of T) if (i.meal && i.min >= f.fajr && i.min < f.maghrib) out.push(`${k} ${i.title} at ${rtClock(i.min)} during the fast`);
      if (T.filter((i) => i.meal).length !== 4) out.push(`${k} meals missing`);
      if (at('iftar').min !== f.maghrib) out.push(`${k} iftar at ${rtClock(at('iftar').min)}`);
      if (sh && at('leave').min > at('work').min - 15) out.push(`${k} leaves too late, ${rtClock(at('leave').min)}`);
      if (sh && rtClock(at('work').min) !== SHIFTS[sh].hours.split('–')[0]) out.push(`${k} work moved`);
      const w = at('workout'); if (w && sh !== 'evening' && Math.abs(w.min + 35 - f.maghrib) > 60) out.push(`${k} workout far from iftar, ${rtClock(w.min)}`);
      for (const c2 of T.filter((i) => i.cookFor)) if (c2.min >= at(c2.key.replace('cookm:', 'meal:')).min) out.push(`${k} cooks after eating`); }
    return out; });
  ok('29 fasting days, with and without training', bad, []);
  // A make-up or extra fast on any day of the year, on every shift: long summer days and short winter ones
  const year = await p.evaluate(() => { const out = [];
    for (let k = '2027-01-01'; k <= '2027-12-31'; k = keyAdd(k, 1)) for (const days of [[0, 1, 2, 3, 4, 5, 6], []]) { state.trainingDays = days; state.hlog[`${k}|fast`] = 3;
      const f = PF_PLUS.fastTimes(k), T = dayTimeline(k), at = (x) => T.find((i) => i.key === x), sh = shiftOn(k), tag = `${k} ${sh || 'off'} ${days.length ? 'training' : ''}`, bed = at('sleep').min;
      const work = sh ? SHIFTS[sh].hours.split('–').map(toMin) : null; if (work && work[1] < work[0]) work[1] += 1440;
      for (const i of T.filter((x) => x.meal)) { if (i.min >= f.fajr && i.min < f.maghrib) out.push(`${tag}: ${i.title} at ${rtClock(i.min)} during the fast`); if (i.min > bed) out.push(`${tag}: ${i.title} after bedtime`); }
      if (at('iftar').min !== f.maghrib) out.push(`${tag}: iftar moved`);
      const c2 = T.find((i) => i.key === 'cookm:Dinner'), d = at('meal:Dinner'), w = at('workout');
      if (c2 && c2.cookFor && d.min - c2.min < c2.cookFor) out.push(`${tag}: ${d.min - c2.min} of ${c2.cookFor} min to cook`);
      if (c2 && sh === 'morning' && c2.min < work[1]) out.push(`${tag}: cooks at work`);
      if (w && c2 && c2.cookFor && c2.min < w.min + 35 && c2.min >= w.min) out.push(`${tag}: cooks while training`);
      if (bed - d.min < 45) out.push(`${tag}: bed ${bed - d.min} min after iftar meal`);
      delete state.hlog[`${k}|fast`]; }
    return [out.length, out.slice(0, 8)]; });
  ok('a fast on any day of the year', year, [0, []]);
  ok('normal after Ramadan', await p.evaluate(() => dayTimeline('2027-03-09').some((i) => i.key === 'iftar')), false);
  ok('no water reminder while fasting', await p.evaluate(() => ['05:00', '12:00', '17:30'].map((t) => PF_PLUS.dryAt('2027-02-10', toMin(t)))), [false, true, false]);

  // Prayers during a shift, every work day of a year: "in your break" only when the break is inside the prayer's own time
  const pray = await p.evaluate(() => { const out = []; let n = 0, brk = 0; const M = (hm) => toMin(hm); state.hprofile.ramadan.on = false;
    for (let k = '2027-01-01'; k <= '2027-12-31'; k = keyAdd(k, 1)) { const sh = shiftOn(k); if (!sh) continue; const t = prayerFor(fromKey(k)), T = dayTimeline(k), [b0, b1] = SHIFTS[sh].pause.split('–').map(M), [w0, w1x] = SHIFTS[sh].hours.split('–').map(M), w1 = w1x < w0 ? w1x + 1440 : w1x;
      for (const [q, nx] of [['fajr', 'sunrise'], ['dhuhr', 'asr'], ['asr', 'maghrib'], ['maghrib', 'isha'], ['isha', null]]) { const it = T.find((i) => i.key === `pray:${q}`), s = it.min; let e = nx ? t[nx] : 9999; while (e < s) e += 1440;
        const inBreak = Math.min(b1, e) - Math.max(b0, s) >= 10, says = /in your break/.test(it.sub), during = s >= w0 && s < w1;
        if (during !== /during your shift/i.test(it.sub)) out.push(`${k} ${q} during`); if (!during) continue; n++; if (says) brk++;
        if (says !== inBreak) out.push(`${k} ${q}: ${it.sub}`);
        if (!says && /between/.test(it.sub) && !it.sub.endsWith(`between ${rtClock(s)} and ${rtClock(e)}`)) out.push(`${k} ${q}: ${it.sub}`);
        if (/when you are home/.test(it.sub) && e - w1 < 10) out.push(`${k} ${q}: ${it.sub}`); } }
    state.hprofile.ramadan.on = true; return [out.slice(0, 5), n > 300, brk > 0 && brk < n]; });
  ok('prayer advice on every shift day', pray, [[], true, true]);
  // Meal, Daily log and Care show the times Routine shows, on every kind of day, also while Routine previews another day
  const same = await p.evaluate(() => { const out = []; state.hprofile.ramadan.on = false;
    for (let k = '2027-01-01'; k <= '2027-06-30'; k = keyAdd(k, 1)) for (const pv of [null, 'off']) { rtPreview = null; const T = dayTimeline(k), clock = (key) => rtClock(T.find((i) => i.key === key).min); rtPreview = pv;
      if (shiftOn(k)) shownMeals(k, dayInfo(planIdx(k), weekStart(k)).meals).forEach((x) => { if (!x.when.startsWith(clock(`meal:${x.m.label}`))) out.push(`${k} ${x.name} ${x.when}`); });
      const ct = careTimes(k); if (Object.keys(ct).sort().join() !== careIds(k).sort().join()) out.push(`${k} care ids`); for (const id in ct) if (ct[id] !== clock(`care:${id}`)) out.push(`${k} ${id}`); }
    rtPreview = null; state.hprofile.ramadan.on = true; return out.slice(0, 5); });
  ok('one time for each meal and routine', same, []);

  // Marking days
  await go('today'); await p.click('[data-action="fast-mark"][data-v="2"]'); await p.clock.runFor(200);
  ok('cannot fast today', await p.evaluate(() => [hget('2027-02-10', 'fast'), PF_PLUS.isFast('2027-02-10'), PF_PLUS.owed(), dayTimeline('2027-02-10').some((i) => i.key === 'iftar')]), [2, false, 1, false]);
  await p.evaluate(() => { hset('2027-02-09', 'fast', 3); save(); }); ok('made up', await p.evaluate(() => PF_PLUS.owed()), 0);
  await p.evaluate(() => { hset('2027-02-09', 'fast', null); hset('2027-02-10', 'fast', null); save(); });

  // Weekly report
  const rep = await p.evaluate(() => { for (let i = 0; i < 7; i++) { const d = keyAdd('2027-02-01', i); hset(d, 'steps', 4000 + i * 100); hset(d, 'sleep', 450); hset(d, 'weight', 100); hset(keyAdd(d, -7), 'weight', 101); } hset('2027-02-01', 'water', 2500); save();
    const w = PF_PLUS.week('2027-02-01'); return { steps: w.steps, weight: w.weight, before: PF_PLUS.week('2027-01-25').weight, water: w.water, waterDays: w.logged.water, focus: PF_PLUS.focus({ ...w, planned: 0 }) }; });
  ok('week numbers', rep, { steps: 4300, weight: 100, before: 101, water: 2500, waterDays: 1, focus: 'steps' });
  await go('report'); const txt = await p.textContent('.page');
  assert(/1\.0 kg down from the week before/.test(txt), 'weight sentence'); assert(/4,300/.test(txt), 'steps'); n += 2;

  // The same meal names everywhere on a fasting day, in the order they are eaten; the plan's own names on other days
  const names = async (r, sel) => { await go(r); return p.$$eval(sel, (e) => e.map((x) => x.firstChild.textContent)); };
  const fastNames = await p.evaluate(() => dayTimeline('2027-02-10').filter((i) => i.meal).map((i) => i.title));
  assert(fastNames.includes('Suhoor') && fastNames.includes('Iftar meal'), 'routine names'); n++;
  ok('names on Today', await names('today', '.meal-ticks b'), fastNames);
  ok('names under Meal', await names('meals', '.pt-list .plan-k, #panel-1 .plan-list .plan-k'), fastNames);
  await go('today'); await p.click('.meal-ticks button'); await p.clock.runFor(300);
  ok('first tick logs suhoor, stored as breakfast', await p.evaluate(() => [planLogged('2027-02-10', 'Breakfast'), foodName(state.meals[state.meals.length - 1]).split(':')[0]]), [true, 'Suhoor']);
  await p.evaluate(() => { state.meals = []; state.hprofile.ramadan.on = false; save(); });
  ok('names on another day', (await names('today', '.meal-ticks b')).slice().sort(), ['Breakfast', 'Dinner', 'Lunch', 'Snack']);
  await p.evaluate(() => { state.hprofile.ramadan.on = true; save(); });

  // Layout: plant names, exercise names, the side menu, and keyboard focus above the bottom bar
  await p.evaluate(() => { ['Meditate', 'Quran', 'Stretch'].forEach((name, i) => { state.life[`hab:${i}`] = { id: `hab:${i}`, name, at: i }; }); state.trainingDays = [0, 1, 2, 3, 4, 5, 6]; save(); });
  for (const width of [320, 360, 412]) { await p.setViewportSize({ width, height: 900 }); await go('today');
    ok(`plant names apart at ${width}`, await p.evaluate(() => { const r = [...document.querySelectorAll('.garden-hero svg text')].map((e) => e.getBoundingClientRect()), h = document.querySelector('.garden-hero').getBoundingClientRect(); const hit = r.some((a, i) => r.some((b, j) => j > i && a.left < b.right && b.left < a.right && a.top + 2 < b.bottom && b.top + 2 < a.bottom)); return [r.length, hit, r.some((a) => a.left < h.left || a.right > h.right || a.bottom > h.bottom)]; }), [9, false, false]); }
  await go('progress'); ok('exercise names in full', await p.$$eval('.lad-row .nm', (e) => [e.length > 30, e.filter((x) => x.scrollWidth > x.clientWidth).length]), [true, 0]);
  await go('fasting'); const hidden = [];
  for (let i = 0; i < 40; i++) { await p.keyboard.press('Tab'); await p.clock.runFor(50); const h = await p.evaluate(() => { const e = document.activeElement, q = e.getBoundingClientRect(), t = document.querySelector('.tabbar'); return !t.contains(e) && e !== document.body && e.id !== 'main' && q.bottom > t.getBoundingClientRect().top + 1 ? e.innerText : null; }); if (h) hidden.push(h); }
  ok('focus never behind the bottom bar', hidden, []);
  await go('records'); ok('one title', await p.$eval('.topbar .title', (e) => e.textContent), '');
  await p.setViewportSize({ width: 1440, height: 900 }); await go('today');
  ok('side menu icons in line', await p.$$eval('.sidebar .tab svg', (e) => new Set(e.map((x) => Math.round(x.getBoundingClientRect().left))).size), 1);
  await p.setViewportSize({ width: 412, height: 900 });

  // The old Android app is retired: nothing in a browser, a way to move inside the old shell, and one download address
  await go('today'); ok('no moving notice in a browser', await p.$$eval('[data-action="move-app"]', (e) => e.length), 0);
  await p.evaluate(() => { window.androidBridge = {}; rerender(); }); await p.click('[data-action="move-app"]'); await p.clock.runFor(600);
  ok('old app says how to move', await p.evaluate(() => [/not signed in here/.test(document.body.innerText), [...document.querySelectorAll('a[href$=".apk"]')].map((a) => a.href)]), [true, ['https://github.com/idarkdeveloper/fitnesswebsite/releases/download/native/mizan-native.apk']]);
  if (process.env.SHOT) await p.screenshot({ path: process.env.SHOT });
  await p.evaluate(() => { delete window.androidBridge; }); await p.reload(); await p.clock.runFor(900);

  // Where you are: a postcode or a city, looked up on the device (the same cases are in RoutineTest.kt)
  const find = (q) => p.evaluate(async (q) => PF_PRAYER.findPlaces(await loadPlaces(), q).map((h) => `${h.place.name} | ${h.note}`), q);
  ok('a postcode', await find('50667'), ['Köln | 50667, North Rhine-Westphalia']);
  ok('with the city after it', await find('D-50667 Köln'), ['Köln | 50667, North Rhine-Westphalia']);
  for (const q of ['köln', 'Koeln', 'koln', 'COLOGNE']) ok(q, (await find(q))[0], 'Köln | North Rhine-Westphalia');
  ok('cities elsewhere', [(await find('delhi'))[0], (await find('mecca'))[0], (await find('wien')).length > 0], ['Delhi | India', 'Makkah | Saudi Arabia', true]);
  ok('too short, or nowhere', [await find('k'), await find('99999'), await find('Xyzzy')], [[], [], []]);
  { const was = await p.evaluate(() => JSON.stringify(state.hprofile.prayer)), city = () => p.evaluate(() => { const c = state.hprofile.prayer || {}; return [c.place, c.lat, c.lon]; });
    const sheet = async (from) => { await p.evaluate((c) => { closeSheet(); state.hprofile.prayer = c; save(); prayerSheet(); }, from); await p.waitForTimeout(150); };
    const said = () => p.textContent('#prHits p');
    await sheet(null); await p.click('[data-action="pray-save"]'); await p.waitForTimeout(100); ok('a place is needed', await said(), 'Type your postcode or city, or use your location.');
    await p.fill('#prCity', 'Neustadt'); await p.waitForSelector('#prHits .opt'); await p.click('[data-action="pray-save"]'); await p.waitForTimeout(100);
    ok('not clear which one', [await said(), (await city())[0]], ['Tap your place in the list.', undefined]);
    await p.fill('#prCity', 'qqqq'); await p.waitForTimeout(100); ok('nothing found', await said(), 'No place found. Check the spelling, try the postcode, or use your location.');
    await p.fill('#prCity', '80331'); await p.waitForSelector('#prHits .opt'); await p.click('#prHits .opt'); ok('picked', [await p.inputValue('#prCity'), await said()], ['München', 'München, Bavaria. Tap Save to use it.']);
    await p.click('[data-action="pray-save"]'); ok('and saved', await city(), ['München', 48.15, 11.57]);
    await sheet(JSON.parse(was)); await p.fill('#prCity', '50667'); await p.waitForSelector('#prHits .opt'); await p.click('[data-action="pray-save"]'); ok('one match needs no tap', (await city())[0], 'Köln');
    await sheet(JSON.parse(was)); await p.click('[data-action="pray-save"]'); ok('saving again keeps the place', await city(), ['Berlin', 52.52, 13.405]);
    await p.evaluate((c) => { closeSheet(); state.hprofile.prayer = JSON.parse(c); save(); }, was); }

  // Daily prayers: one record with Routine's ticks; missed ones are owed until made up
  await p.evaluate(() => { for (const k of Object.keys(state.hlog)) if (k.includes('|rt:')) delete state.hlog[k]; save(); });
  await go('today'); const tap = async (sel) => { await p.click(sel); await p.clock.runFor(300); };
  await tap('.pray-card [data-k="fajr"]');
  ok('a tick on Today is Routine\'s tick', await p.evaluate(() => [hget('2027-02-10', 'rt:pray:fajr'), rtDone('2027-02-10', { key: 'pray:fajr' })]), [1, true]);
  await go('prayers'); await tap('.pray-line [data-k="dhuhr"][data-v="2"]');
  ok('one prayed, one owed', await p.evaluate(() => [PF_PLUS.prayCount('2027-02-10'), PF_PLUS.prayOwed().dhuhr]), [1, ['2027-02-10']]);
  await tap('[data-action="pray-day"][data-day="2027-02-08"]'); await tap('.pray-line [data-k="dhuhr"][data-v="2"]'); await tap('[data-action="pray-rest"]');
  ok('the rest leaves a missed one alone', await p.evaluate(() => [PF_PLUS.prayCount('2027-02-08'), hget('2027-02-08', 'rt:pray:dhuhr')]), [4, 2]);
  await tap('[data-action="pray-made"][data-k="dhuhr"]');
  ok('the oldest is made up first', await p.evaluate(() => [hget('2027-02-08', 'rt:pray:dhuhr'), PF_PLUS.prayOwed().dhuhr, PF_PLUS.prayCount('2027-02-08')]), [3, ['2027-02-10'], 5]);
  await tap('[data-action="pray-day"][data-day="2027-02-09"]'); await tap('[data-action="pray-rest"]');
  ok('full days in a row, today still open', await p.evaluate(() => PF_PLUS.prayStreak()), 2);
  await tap('[data-action="pray-month"][data-n="-1"]'); ok('month before', await p.$$eval('.pray-d', (e) => e.length), 31);
  ok('Friday', await p.evaluate(() => { document.querySelector('[data-day="2027-01-08"]').click(); return document.querySelectorAll('.pray-line b')[1].textContent; }), "Jumu'ah");
  await go('prayers'); if (process.env.SHOT_PRAY) { await p.screenshot({ path: `${process.env.SHOT_PRAY}-page.png`, fullPage: true }); await go('today'); await p.$eval('.pray-card', (e) => e.scrollIntoView({ block: 'center' })); await p.setViewportSize({ width: 320, height: 700 }); await p.screenshot({ path: `${process.env.SHOT_PRAY}-today.png` }); await p.setViewportSize({ width: 412, height: 900 }); }
  await p.evaluate(() => { for (const k of Object.keys(state.hlog)) if (k.includes('|rt:pray')) delete state.hlog[k]; save(); });

  // Records
  const rec = await p.evaluate(() => { const ids = Object.keys(PROG).filter((k) => PROG[k].p.weight === 10), id = ids[0]; const e = (v) => [{ progId: id, level: 1, values: v, passed: false }];
    state.workouts = [{ id: 'a', at: '2027-02-01T10:00:00Z', routineName: 'x', entries: e([8, 8]) }, { id: 'b', at: '2027-02-08T10:00:00Z', routineName: 'x', entries: e([10, 9]) }]; save();
    const r = PF_PLUS.records(), per = PROG[id].p.perSide ? 2 : 1; return { best: r.best[0].by[id].v, est: Math.round(r.best[0].est.v * 10) / 10, news: r.news.map((x) => [x.v, x.was]), beat: PF_PLUS.beats(id, 11), same: PF_PLUS.beats(id, 10), first: PF_PLUS.beats('wall-pushups', 50), vol: PF_PLUS.volume(2).map((x) => x.kg / per) }; });
  ok('records', rec, { best: 10, est: 13.3, news: [[10, 8]], beat: 10, same: null, first: null, vol: [160, 190] });

  // Photos: stored on the device, not in the saved state or a backup, and gone after a reset
  await go('photos'); await p.waitForSelector('[data-ph-file]', { state: 'attached' });
  const png = Buffer.from(await p.evaluate(() => { const x = document.createElement('canvas'); x.width = 600; x.height = 800; x.getContext('2d').fillRect(0, 0, 600, 800); return x.toDataURL('image/png').split(',')[1]; }), 'base64');
  for (const i of [1, 2]) { await p.setInputFiles('[data-ph-file]', { name: 'a.png', mimeType: 'image/png', buffer: png }); await p.waitForFunction((k) => document.querySelectorAll('.ph-th').length === k, i); }
  ok('compare shown', await p.$$eval('.ph-cmp', (e) => e.length), 2);
  ok('photo not in saved data', await p.evaluate(() => /image\/jpeg|blob:/.test(JSON.stringify(state)) || Object.keys(localStorage).some((k) => /photo/i.test(k))), false);
  // The lock, with a made-up fingerprint reader: closed until it says yes, closed again after leaving the page or the app
  const cdp = await c.newCDPSession(p); await cdp.send('WebAuthn.enable');
  const { authenticatorId } = await cdp.send('WebAuthn.addVirtualAuthenticator', { options: { protocol: 'ctap2', transport: 'internal', hasResidentKey: true, hasUserVerification: true, isUserVerified: true, automaticPresenceSimulation: true } });
  const locked = () => p.waitForFunction(() => /photos are locked/.test(document.body.textContent) && !document.querySelector('.ph-th, .ph-cmp, [data-ph-file]'));
  const opened = () => p.waitForFunction(() => document.querySelectorAll('.ph-th').length === 2);
  await go('photos'); await locked(); n++;
  await p.click('[data-action="ph-unlock"]'); await opened(); n++;                                            // the first time: sets it up
  await p.evaluate(() => { location.hash = '#/more'; }); await p.clock.runFor(300); await p.evaluate(() => { location.hash = '#/photos'; }); await p.clock.runFor(300); await locked(); n++;
  await cdp.send('WebAuthn.setUserVerified', { authenticatorId, isUserVerified: false });                      // the wrong finger
  await p.click('[data-action="ph-unlock"]'); await p.waitForFunction(() => /Not unlocked/.test(document.body.textContent)); await locked(); n++;
  await cdp.send('WebAuthn.setUserVerified', { authenticatorId, isUserVerified: true });
  await p.click('[data-action="ph-unlock"]'); await opened(); n++;
  const away = (on) => p.evaluate((h) => { Object.defineProperty(document, 'hidden', { configurable: true, get: () => h }); document.dispatchEvent(new Event('visibilitychange')); }, on);
  p.on('filechooser', () => {});                                                                                // a picker that stays open
  await p.evaluate(() => document.querySelector('[data-ph-file]').dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true })));
  await away(true); await away(false); await opened(); n++;                                                    // the camera does not lock it
  await away(true); await away(false); await locked(); n++;
  await cdp.send('WebAuthn.clearCredentials', { authenticatorId });                                            // the passkey is gone: set it up again
  await p.click('[data-action="ph-relock"]'); await opened(); n++;
  await cdp.send('WebAuthn.removeVirtualAuthenticator', { authenticatorId }); await cdp.send('WebAuthn.disable');
  await p.evaluate(() => PF_PLUS.wipePhotos()); await go('more'); await go('photos'); await p.waitForFunction(() => /No front photos yet/.test(document.body.textContent)); n++;
  // Nothing is rated until you rate it, and letting go where the slider stands counts
  await go('areas'); ok('areas not rated', await p.evaluate(() => [document.querySelectorAll('.range.unset').length === document.querySelectorAll('[data-life-a]').length, document.getElementById('arv0').textContent, document.querySelectorAll('.wheel-svg circle').length]), [true, 'not rated', 0]);
  await p.dispatchEvent('#ar0', 'pointerup'); ok('rated 5', await p.evaluate(() => [document.getElementById('arv0').textContent, Object.values(state.life.areas), document.querySelectorAll('.wheel-svg circle').length]), ['5 of 10', [5], 1]);
  await go('journal'); ok('energy not set', await p.evaluate(() => document.getElementById('jEv').textContent), 'not set');
  // A whole dish left out: gone from the plan, named on the Meal page, and the long list stays where you tapped
  await go('plan'); const wk = (w) => p.evaluate((x) => JSON.stringify(PF_MEALS.weekPlan(x)), w);
  const week = await p.evaluate(() => { for (let d = '2026-11-30'; ; d = keyAdd(d, 7)) if (JSON.stringify(PF_MEALS.weekPlan(d)).includes('"lemonrice"')) return d; });
  const was = JSON.parse(await wk(week));
  await p.click('[data-action="dislike-sheet"]'); await p.click('[data-action="dislike-tab"][data-tab="dish"]');
  const chip = '#dislikeRest [data-ing="dish:lemonrice"]:not([data-from])'; await p.$eval(chip, (e) => e.scrollIntoView({ block: 'center' }));
  const y = () => p.$eval(chip, (e) => Math.round(e.getBoundingClientRect().top)); const y0 = await y();
  await p.$eval(chip, (e) => e.click()); await p.clock.runFor(300);
  if (process.env.SHOT_DISH) await p.screenshot({ path: process.env.SHOT_DISH });
  ok('the list stays', Math.abs((await y()) - y0) < 60, true);
  const now = JSON.parse(await wk(week)); let kept = 0, gone = 0;
  was.forEach((d, i) => d.forEach(([, items], k) => { if (items.some(([x]) => x === 'lemonrice')) gone += now[i][k][1].some(([x]) => x === 'lemonrice') ? 0 : 1; else if (JSON.stringify(items) === JSON.stringify(now[i][k][1])) kept++; }));
  ok('only the lemon rice meal changes', [gone, kept], [1, 27]);
  await p.fill('#dislikeSearch', 'peanut'); if (process.env.SHOT_DISH) await p.screenshot({ path: process.env.SHOT_DISH.replace('.png', '2.png') });
  ok('search finds both', await p.$$eval('#dislikeHits .chip', (e) => e.map((x) => x.textContent)), ['Not for me: Lemon rice with peanuts', 'Peanuts, unsalted']);
  await p.click('#dislikeHits [data-ing="peanuts"]'); await p.clock.runFor(300);
  ok('typed and added', await p.evaluate(() => [dislikes().includes('peanuts'), document.activeElement.id, document.getElementById('dislikeSearch').value, /Peanuts, unsalted/.test(document.querySelector('[data-left-out]').textContent)]), [true, 'dislikeSearch', '', true]);
  if (process.env.SHOT_DISH) await p.screenshot({ path: process.env.SHOT_DISH.replace('.png', '3.png') });
  await p.fill('#dislikeSearch', 'olives'); ok('says when there is nothing', await p.$eval('#dislikeHits', (e) => /Nothing in your meal plan has “olives”/.test(e.textContent)), true);
  await p.fill('#dislikeSearch', 'bhindi masala'); await p.press('#dislikeSearch', 'Enter'); await p.clock.runFor(300);
  ok('Enter adds the only match', await p.evaluate(() => dislikes().includes('dish:bhindi')), true);
  await p.click('[data-action="close-sheet"]'); await p.clock.runFor(600);
  ok('named on the Meal page', await p.$eval('[data-action="dislike-sheet"]', (e) => /Lemon rice with peanuts/.test(e.textContent)), true);
  // Every planner delete has Undo, and it brings back the same entry under the same id
  await p.evaluate(() => { Object.assign(state.life, { 'g:t': { title: 'Read', target: 5, value: 1, at: 1 }, 'b:t': { title: 'Piranesi', status: 'reading', at: 1 }, 'm:t': { label: 'Bus', amount: 3, kind: 'out', day: todayKey(), at: 1 }, 'v:t': { text: 'Sea', at: 1 }, 'n:t': { title: 'List', body: 'Oats', at: 1 }, 'ev:t': { title: 'Dentist', day: todayKey(), start: '14:00', end: '15:00' }, 'hab:t': { name: 'Read' } }); save(); });
  for (const [route, act, key, msg] of [['goals', 'goal', 'g:t', 'Goal removed'], ['library', 'book', 'b:t', 'Book removed'], ['money', 'money', 'm:t', 'Entry deleted'], ['vision', 'vision', 'v:t', 'Card removed'], ['notes', 'note', 'n:t', 'Note deleted'], ['calendar', 'event', 'ev:t', 'Event deleted'], ['today', 'habit', 'hab:t', 'Habit removed']]) {
    await go(route);
    const [before, gone, text] = await p.evaluate(([a, k]) => {
      const was = JSON.stringify(state.life[k]);
      const own = [...document.querySelectorAll(`[data-action="life-${a}-del"]`)].find((e) => !e.dataset.id || k.endsWith(`:${e.dataset.id}`));
      const el = own || Object.assign(document.createElement('button'), { type: 'button' });
      if (a === 'note') { const open = document.querySelector('[data-action="life-note-open"][data-id="t"]'); if (open) open.click(); document.querySelector('[data-action="life-note-del"]').click(); }
      else if (own) own.click();
      else { el.dataset.action = `life-${a}-del`; el.dataset.id = 't'; document.body.append(el); el.click(); el.remove(); }
      return [was, state.life[k] === undefined, document.querySelector('#toast span').textContent];
    }, [act, key]);
    ok(`${act}: deleted`, [gone, text], [true, msg]);
    await p.evaluate(() => document.querySelector('.toast-btn').click());
    ok(`${act}: undone`, await p.evaluate((k) => [JSON.stringify(state.life[k]), JSON.stringify(JSON.parse(localStorage.pf2_state).life[k])], key), [before, before]);
  }
  // Small controls can be hit in a 44px square
  for (const [route, sel] of [['meals', 'button.chip'], ['meals/grocery', '.grocery .check'], ['profile', '.btn.sm'], ['progress', '.segmented button']]) {
    await go(route); const h = await p.$$eval(sel, (e) => e.filter((x) => x.offsetParent).map((x) => Math.round(Math.min(x.offsetWidth, x.offsetHeight))));
    ok(`${route} ${sel}`, h.filter((x) => x < 44), []);
  }
  await p.setViewportSize({ width: 768, height: 1024 }); await go('today');
  ok('a tablet has the side menu', await p.evaluate(() => [getComputedStyle(document.querySelector('.tabbar')).display, document.querySelector('.sidebar').offsetWidth, document.documentElement.scrollWidth]), ['none', 96, 768]);
  // The workout is on a phone's first screen, before the prayers, My day and the mood card
  await p.setViewportSize({ width: 390, height: 844 }); await go('today');
  ok('workout first', await p.evaluate(() => { const all = [...document.querySelectorAll('.today-main > *')], at = (c) => all.findIndex((e) => e.classList.contains(c)); return at('workout-card') < at('myday-row') && at('workout-card') < at('mood-card') && document.querySelector('.garden-hero').offsetHeight < 290; }), true);
  // The sky: sun by the real sunrise and sunset, moon by its real phase (the same cases are in PlusTest.kt)
  const at = (now) => p.evaluate((n) => { const s = PF_GARDEN.skyAt(n, 480, 1000), r = (v) => (v == null ? null : Math.round(v * 100) / 100); return [r(s.dark), r(s.sun), r(s.moon)]; }, now);
  ok('sunrise', await at(480), [0, 0, null]); ok('midday', await at(740), [0, 0.5, null]); ok('sunset', await at(1000), [0, 1, null]);
  ok('dusk', await at(1030), [0.5, 1.5, 0.03]); ok('middle of the night', await at(20), [1, null, 0.5]); ok('before dawn', await at(450), [0.5, -0.5, 0.97]);
  ok('moon phases', await p.evaluate(() => ['2026-12-24T01:28', '2027-01-01T20:00', '2027-01-07T20:24', '2027-01-15T20:34', '2027-01-19T20:00', '2027-01-22T12:17'].map((t) => { const m = PF_GARDEN.moonAt(Date.parse(t + 'Z')); return `${m.name} ${Math.round(m.lit * 100)}`; })),
    ['Full moon 100', 'Waning crescent 30', 'New moon 0', 'First quarter 50', 'Waxing gibbous 90', 'Full moon 100']);
  ok('sunrise in Berlin', await p.evaluate(() => { const was = state.hprofile.prayer, d = new Date(2027, 0, 1, 12); state.hprofile.prayer = { lat: 52.52, lon: 13.405 }; const a = sunTimes(d); state.hprofile.prayer = null; const b = sunTimes(d); state.hprofile.prayer = was; return [a, Math.abs(b[0] - a[0]) < 30 && Math.abs(b[1] - a[1]) < 30]; }), [[497, 963], true]);
  // A tick buzzes once; taking it back does not
  ok('buzz on done only', await p.evaluate(() => {
    const log = []; Object.defineProperty(navigator, 'vibrate', { configurable: true, value: (v) => { log.push(v); return true; } });
    const tap = (d) => { const b = Object.assign(document.createElement('button'), { type: 'button' }); Object.assign(b.dataset, d); document.body.append(b); b.click(); b.remove(); };
    tap({ action: 'rt-tick', k: 'hab:zz', day: todayKey() }); tap({ action: 'rt-tick', k: 'hab:zz', day: todayKey() }); const habit = log.length;
    hset(todayKey(), 'rt:pray:asr', null); tap({ action: 'pray-mark', k: 'asr', day: todayKey(), v: '1' }); tap({ action: 'pray-mark', k: 'asr', day: todayKey(), v: '1' });
    return [habit, log.length, log[0]];
  }), [1, 2, 12]);
  // Mastery ladders: started first, the rest folded; the fold is remembered when you come back
  await p.evaluate(() => { state.current = { pushups: 0 }; state.levels = {}; });
  await go('progress');
  ok('ladders folded', await p.evaluate(() => [document.querySelector('.lad-list').querySelectorAll('.lad-row').length, document.querySelectorAll('#ladRest .lad-row').length === CATS.length - 1, document.getElementById('ladRest').open]), [1, true, false]);
  await p.click('#ladRest > summary'); await p.clock.runFor(100); for (const r of ['money', 'progress']) { await p.evaluate((x) => { location.hash = `#/${x}`; }, r); await p.clock.runFor(600); }
  ok('fold remembered', await p.$eval('#ladRest', (e) => e.open), true);
  await p.evaluate(() => { state.life['m:z'] = { label: 'Pay', amount: 12345.5, kind: 'in', day: todayKey(), at: 1 }; }); await go('money');
  ok('In and Out side by side, Left below', await p.$$eval('.money-top > *', (c) => { const r = c.map((e) => e.getBoundingClientRect()); return [r[0].top === r[1].top, r[2].top > r[0].bottom, Math.round(r[2].width) === Math.round(r[1].right - r[0].left), c[2].querySelector('.num-lg').scrollWidth <= c[2].clientWidth]; }), [true, true, true, true]);
  ok('page errors', errs, []);
  await b.close(); console.log(`${n} passed`);
})().catch((e) => { console.error('FAILED', e.message); process.exit(1); });
