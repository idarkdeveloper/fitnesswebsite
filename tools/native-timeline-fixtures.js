#!/usr/bin/env node
/* Writes the day timeline the web app itself computes ("My day"), for the native app's tests to compare against:
     node tools/native-timeline-fixtures.js
   It loads the web app's data files, life.js and plus.js (fasting) and runs the real dayTimeline cut out of app.js, not a copy.
   Pinned: "today" is 2026-12-22 and the time zone (for the prayer times) is Europe/Berlin. No weather and no room
   thermometer (the native app has neither).
   Output: native/app/src/test/resources/web-timeline.json */
process.env.TZ = 'Europe/Berlin';
const fs = require('fs'), path = require('path'), vm = require('vm');
const root = path.join(__dirname, '..');
const APP = fs.readFileSync(path.join(root, 'app.js'), 'utf8');

/** The source of one top-level declaration of app.js. */
function grab(name) {
  const head = APP.match(new RegExp(`^function ${name}\\(.*$`, 'm'));
  const fn = head && (/\{.*\}\s*(\/\/.*)?$/.test(head[0]) ? [head[0]] : APP.slice(head.index).match(/^[\s\S]*?\n\}/));
  const line = APP.match(new RegExp(`^(?:const|let) ${name} = .*$`, 'm'));
  if (line && !/[[{(]\s*(\/\/.*)?$/.test(line[0])) return line[0];
  if (line) return APP.match(new RegExp(`^const ${name} = [\\s\\S]*?\\n[\\]}]\\)?;`, 'm'))[0];
  if (fn) return fn[0];
  throw new Error('not found in app.js: ' + name);
}

const ctx = { window: { addEventListener() {} }, console, document: { addEventListener() {} }, setInterval: () => 0 };   // life.js and plus.js listen and tick
vm.createContext(ctx);
for (const f of ['mealplan.js', 'recipes.js', 'care.js', 'prayer.js', 'life.js', 'data.js', 'dumbbells.js', 'moves.js', 'plus.js']) vm.runInContext(fs.readFileSync(path.join(root, f), 'utf8'), ctx, { filename: f });
const names = ['pad', 'DAY_MS', 'dayKey', 'fromKey', 'addDays', 'keyAdd', 'mondayIndex', 'WEEKDAY_LONG', 'hk', 'hget', 'hp', 'dislikes', 'HDEF', 'nf', 'fmtSleep',
  'planIdx', 'weekStart', 'qtyName', 'dishOf', 'r1', 'r2', 'NUT_KEYS', 'nutOf', 'mealInfo', 'SHIFTS', 'shiftWorkDays', 'shiftForWeek', 'shiftOn', 'autoStandIn', 'unticked', 'markedOut', 'untickedFor', 'subsFor',
  'blockedFor', 'swapBlocked', 'dinnerItems', 'dayInfo', 'ROUTINES', 'ROUTINE', 'focusOf', 'routine', 'isTrainingDay', 'sessionFor', 'routineShort', 'CARE_KIND',
  'rtMin', 'rtClock', 'rtPreview', 'rtShift', 'dayTimes', 'prayerCfg', 'prayerFor', 'dayTimeline', 'L1', 'waterGoal'];
const src = `const state = { hprofile: {}, hlog: {}, meals: [], grocery: {}, life: {}, routineId: 'dumbbell-full', trainingDays: [2, 4, 6] };
const todayKey = () => '2026-12-22';
const CAT = Object.fromEntries(window.PF_DATA.categories.map((c) => [c.id, c]));
const esc = (s) => s, icon = () => '';
const walkWeather = () => '', roomFresh = () => null;\n`
  + names.map(grab).join('\n') + `\nthis.web = { state, dayTimeline, dayTimes, shiftOn, preview: (v) => { rtPreview = v; }, ramadan: (k) => window.PF_PLUS.ramadan(k), hset: (d, k, v) => { state.hlog[hk(d, k)] = v; } };`;
vm.runInContext(src, ctx, { filename: 'app.js (extracted)' });
const W = ctx.web, M = ctx.window.PF_MEALS;
M.setDislikes(['cabbage', 'tea']); M.setBread('durum');

// The owner's seeded settings (app.js seedShift), plus a week off (7 Dec) to have days without a shift.
const BASE = { dislikes: 'cabbage,tea', bread: 'durum', 'shift|2026-11-23': 'evening', 'shift|2026-12-07': 'off', shiftDays: '1,2,3,4,5', stepGoal: 9000 };
const berlin = { on: true, lat: 52.52, lon: 13.405, place: 'Berlin', method: 'mwl', asr: 'hanafi' };

const pad2 = (n) => String(n).padStart(2, '0');
/** `n` days from `from`. */
const range = (from, n) => Array.from({ length: n }, (_, i) => { const [y, m, d] = from.split('-').map(Number), x = new Date(y, m - 1, d + i); return `${x.getFullYear()}-${pad2(x.getMonth() + 1)}-${pad2(x.getDate())}`; });

const cases = [];
function add(name, days, { hp = {}, life = {}, trainingDays = [2, 4, 6], preview = null, log = {} } = {}) {
  for (const day of days) {
    W.state.hprofile = { ...BASE, ...hp };
    W.state.life = life;
    W.state.hlog = { ...log };
    W.state.trainingDays = trainingDays;
    W.preview(preview);
    const items = W.dayTimeline(day).map((it) => ({ min: Math.round(it.min * 100) / 100, key: it.key, title: it.title, sub: it.sub, icon: it.icon,
      info: !!it.info, ...(it.care ? { care: it.care } : {}), ...(it.meal ? { meal: it.meal.label } : {}), ...(it.cookFor ? { cookFor: it.cookFor } : {}) }));
    cases.push({ name, day, preview, hp: W.state.hprofile, life, trainingDays, shift: W.shiftOn(day), times: W.dayTimes(day), items, ...(Object.keys(log).length ? { log } : {}) });
    W.preview(null);
  }
}
// Whole weeks: no shift (training Tue/Thu/Sat, rest the other days), evening shift, morning shift (weekends off).
add('no shift', range('2026-12-07', 7));
add('evening week', range('2026-12-21', 7));
add('morning week', range('2026-12-28', 7));
add('first Sunday of the month', ['2027-01-03']);
// Training every day and never, so both kinds of day occur under each shift.
add('every day a training day', ['2026-12-09', '2026-12-23', '2026-12-30', '2026-12-27'], { trainingDays: [0, 1, 2, 3, 4, 5, 6] });
add('no training days', ['2026-12-09', '2026-12-23'], { trainingDays: [] });
// Changed settings: wake and sleep on days off, step goal.
add('late riser', ['2026-12-08', '2026-12-09', '2026-12-26', '2026-12-27'], { hp: { wake: '09:30', sleepAt: '23:45', stepGoal: 12000 } });
add('early riser, bed after midnight', ['2026-12-08', '2026-12-13'], { hp: { wake: '05:00', sleepAt: '00:30' } });
add('wake and sleep are ignored on shift days', ['2026-12-22', '2026-12-29'], { hp: { wake: '10:00', sleepAt: '23:00' } });
// Other food: no bread choice and nothing disliked changes the dishes, so the cooking steps move.
add('three weeks of slow and quick dishes', [...range('2027-01-11', 7), ...range('2027-02-01', 7), ...range('2027-03-08', 7)]);
// Calendar events and own habits.
const life = { 'ev:e1': { title: 'Dentist', day: '2026-12-09', start: '07:00', end: '07:45' }, 'ev:e2': { title: 'Call home', day: '2026-12-22', start: '00:20', end: '00:40' },
  'hab:h1': { name: 'Read 20 pages' }, 'hab:h2': { name: 'Stretch', at: '07:20' }, 'hab:h3': { name: 'Water the plants' } };
add('events and habits', ['2026-12-09', '2026-12-22', '2026-12-29'], { life });
// Prayer times: every method, both Asr rules, winter and summer, a Friday.
add('prayers, days off', ['2026-12-08', '2026-12-11', '2026-12-12', '2026-12-13'], { hp: { prayer: berlin } });
add('prayers, evening shift', ['2026-12-22', '2026-12-25'], { hp: { prayer: berlin } });
add('prayers, morning shift', ['2026-12-29', '2027-01-01'], { hp: { prayer: berlin } });
add('prayers, summer', ['2027-06-18', '2027-06-19', '2027-06-25'], { hp: { prayer: berlin } });
add('prayers hidden', ['2026-12-11'], { hp: { prayer: { ...berlin, on: false } } });
add('prayers, Umm al-Qura, Munich', ['2027-03-26', '2027-06-22'], { hp: { prayer: { on: true, lat: 48.137, lon: 11.575, place: 'Munich', method: 'makkah', asr: 'standard' } } });
add('prayers, habits and a late bedtime', ['2027-06-19'], { life, hp: { sleepAt: '01:30', prayer: berlin } });
// The preview chips: how another kind of day would go.
for (const preview of ['off', 'morning', 'evening']) add(`preview ${preview}`, ['2026-12-09', '2026-12-22', '2026-12-29'], { preview });

// Fasting (plus.js). Ramadan 2027 is 29 days from 8 February: alternating early and late shifts with weekends off.
const fasting = (shift = 0, extra = {}) => ({ prayer: berlin, ramadan: { on: true, shift }, ...extra });
const everyDay = [0, 1, 2, 3, 4, 5, 6];
add('ramadan', range('2027-02-08', 29), { hp: fasting() });
add('ramadan, training every day', range('2027-02-08', 14), { hp: fasting(), trainingDays: everyDay });
add('ramadan, no shifts, late riser', range('2027-02-08', 7), { hp: fasting(0, { shiftDays: '', wake: '09:30', sleepAt: '23:45', stepGoal: 12000, waterGoal: 3000 }) });
add('ramadan, no shifts, early riser', range('2027-02-10', 4), { hp: fasting(0, { shiftDays: '', wake: '05:00', sleepAt: '00:30' }), trainingDays: everyDay });
add('ramadan, prayers hidden', range('2027-02-09', 8), { hp: fasting(0, { prayer: { ...berlin, on: false } }) });
add('ramadan, no city', ['2027-02-09'], { hp: { ramadan: { on: true, shift: 0 } } });
add('ramadan, a day earlier', ['2027-02-06', '2027-02-07', '2027-03-07', '2027-03-08'], { hp: fasting(-1) });
add('ramadan, a day later', ['2027-02-08', '2027-02-09', '2027-03-09', '2027-03-10'], { hp: fasting(1) });
add('ramadan, events and habits', ['2027-02-13', '2027-02-16', '2027-02-23'], { hp: fasting(), life: { ...life, 'ev:e3': { title: 'Doctor', day: '2027-02-16', start: '17:30', end: '18:00' } } });
add('ramadan, marked not fasting', ['2027-02-10', '2027-02-17'], { hp: fasting(), log: { '2027-02-10|fast': 2, '2027-02-17|fast': 2 } });
add('ramadan, previews', ['2027-02-13'], { hp: fasting(), preview: 'evening' });
add('ramadan, previews', ['2027-02-16'], { hp: fasting(), preview: 'off' });
add('make-up fasts outside Ramadan', ['2027-03-22', '2027-03-27', '2027-06-20', '2027-06-21', '2026-12-09'], { hp: { prayer: berlin }, log: { '2027-03-22|fast': 3, '2027-03-27|fast': 3, '2027-06-20|fast': 3, '2027-06-21|fast': 3, '2026-12-09|fast': 3 } });
add('fasted with the mode off', ['2027-04-05'], { hp: { prayer: berlin }, log: { '2027-04-05|fast': 1 } });

// The calendar: every Ramadan that ramadan() names for the days of 2024 to 2035, as [start, end, days].
W.state.hprofile = {};
const calendar = [];
for (const day of range('2024-01-01', 4383)) {
  const r = W.ramadan(day);
  if (!calendar.length || calendar[calendar.length - 1][0] !== r.start) calendar.push([r.start, r.end, r.days]);
}

// A fast through the whole year, every shift, with and without training (short winter days, late summer iftar).
{ const days = Array.from({ length: 41 }, (_, i) => new Date(Date.UTC(2027, 0, 1 + i * 9)).toISOString().slice(0, 10)), log = Object.fromEntries(days.map((d) => [`${d}|fast`, 3]));
  for (const training of [[0, 1, 2, 3, 4, 5, 6], []]) add(`a fast through the year, ${training.length ? 'training' : 'no training'}`, days, { hp: { prayer: berlin }, log, trainingDays: training }); }
// The prayer maths on its own: every method and Asr rule, through a year.
const prayer = [];
for (const method of Object.keys(ctx.window.PF_PRAYER.METHODS)) for (const asr of ['hanafi', 'standard']) for (const [lat, lon] of [[52.52, 13.405], [53.551, 9.994], [48.137, 11.575]]) {
  for (const day of ['2027-01-15', '2027-03-28', '2027-05-20', '2027-06-21', '2027-08-05', '2027-10-31']) {
    const [y, m, d] = day.split('-').map(Number);
    prayer.push({ day, cfg: { lat, lon, method, asr }, times: ctx.window.PF_PRAYER.times(new Date(y, m - 1, d), { lat, lon, method, asr }) });
  }
}

const out = path.join(root, 'native', 'app', 'src', 'test', 'resources', 'web-timeline.json');
fs.writeFileSync(out, JSON.stringify({ zone: 'Europe/Berlin', cases, prayer, calendar }));
console.log(`web-timeline.json: ${cases.length} days, ${prayer.length} prayer checks, ${calendar.length} Ramadans, ${(fs.statSync(out).size / 1024).toFixed(0)} KB`);
