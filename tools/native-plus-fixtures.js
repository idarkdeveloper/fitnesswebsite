#!/usr/bin/env node
/* Writes what the web app's plus.js itself works out for the weekly report and the strength records, for the native
   app's tests to compare against:
     node tools/native-plus-fixtures.js
   It runs the real plus.js (with helpers cut out of app.js, not copies) on made-up data, and reads the sentences
   back out of the pages it renders. Pinned to Europe/Berlin, because workouts are grouped by local day.
   Output: native/app/src/test/resources/web-plus.json */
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

const ctx = { window: { addEventListener() {} }, console, document: { addEventListener() {} }, setInterval() {} };
vm.createContext(ctx);
for (const f of ['data.js', 'dumbbells.js']) vm.runInContext(fs.readFileSync(path.join(root, f), 'utf8'), ctx, { filename: f });
const names = ['pad', 'DAY_MS', 'dayKey', 'fromKey', 'addDays', 'keyAdd', 'mondayIndex', 'WEEKDAY_LONG', 'MONTHS', 'fmtShort', 'hk', 'hget', 'hp', 'HDEF', 'nf', 'fmtSleep', 'L1', 'waterGoal',
  'planIdx', 'weekStart', 'ROUTINES', 'ROUTINE', 'focusOf', 'routine', 'isTrainingDay', 'sessionFor', 'workoutsOn'];
const src = `const state = { hprofile: {}, hlog: {}, meals: [], life: {}, workouts: [], routineId: 'dumbbell-full', trainingDays: [2, 4, 6] };
let TODAY = '2027-02-10', selectedDay = null;
const todayKey = () => TODAY;
const CATS = window.PF_DATA.categories;
const CAT = Object.fromEntries(CATS.map((c) => [c.id, c]));
const PROG = {};
CATS.forEach((c) => c.progressions.forEach((p, i) => { PROG[p.id] = { p, cat: c, idx: i }; }));
const esc = (s) => s, icon = () => '', rerender = () => {};\n`
  + names.map(grab).join('\n') + `\n${fs.readFileSync(path.join(root, 'plus.js'), 'utf8')}
this.web = { state, PLUS: window.PF_PLUS, PROG, setToday: (d) => { TODAY = d; } };`;
vm.runInContext(src, ctx, { filename: 'app.js + plus.js (extracted)' });
const { state, PLUS, PROG, setToday } = ctx.web;

const day = (from, n) => { const d = new Date(`${from}T12:00:00Z`); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10); };
/** A moment given in local (Berlin) time, stored as the app stores it. */
const at = (d, time = '18:00') => new Date(`${d}T${time}:00`).toISOString();
let wid = 0;
const workout = (d, entries, time) => ({ id: `w${String(++wid).padStart(3, '0')}`, at: at(d, time), routineName: 'x', entries: entries.map(([progId, values]) => ({ progId, level: 1, values, passed: false })) });

/* ---------- Weekly report ---------- */
/** Values for seven days from `from`; null leaves a day empty. */
const week = (log, from, field, values) => values.forEach((v, i) => { if (v != null) log[`${day(from, i)}|${field}`] = v; });
const meals = (from, list) => list.map(([i, kcal, protein], n) => ({ id: `m${n}`, day: day(from, i), name: 'Food', kcal, ...(protein == null ? {} : { protein }) }));
const GOALS = { stepGoal: 9000, sleepGoal: 450, waterGoal: 2500 };
const reports = [];
function report(name, today, off, { log = {}, life = {}, food = [], workouts = [], goals = GOALS, trainingDays = [2, 4, 6] } = {}) {
  setToday(today);
  Object.assign(state, { hprofile: goals, hlog: log, life, meals: food, workouts, trainingDays });
  const mon = day(today, -((new Date(`${today}T12:00:00Z`).getUTCDay() + 6) % 7) + off * 7);
  const w = PLUS.week(mon);
  // the page keeps its own "weeks back": go to this week, then `off` back
  PLUS.actions['report-week']({ dataset: { n: 100 } });
  if (off) PLUS.actions['report-week']({ dataset: { n: off } });
  const html = PLUS.views.report();
  const one = (re) => (html.match(re) || [])[1] ?? '';
  const cards = [...html.matchAll(/<section class="card mt-4 rep"><div class="row-between"><h2 class="h3 m-0">(.*?)<\/h2><b class="num-lg">(.*?)<\/b><\/div><p class="small muted m-0 mt-1">(.*?)<\/p>(.*?)<\/section>/g)]
    .map((m) => ({ title: m[1], big: m[2], sub: m[3], spoken: (m[4].match(/aria-label="(.*?)"/) || [])[1] ?? '' }));
  const focus = html.match(/rep-focus"><h2 class="h3 m-0">(.*?)<\/h2><p class="m-0 mt-1">(.*?)<\/p>/);
  reports.push({ name, today, off, goals, trainingDays, log, life, food, workouts, banner: PLUS.reportBanner(today) !== '',
    week: { ...w, focus: PLUS.focus(w) },
    page: { heading: one(/<h1 class="h1 m-0">(.*?)<\/h1>/), range: one(/<div class="fw-bold">(.*?)<\/div>/), rangeNote: one(/<div class="muted small">(.*?)<\/div><\/div>/),
      focusTitle: focus ? focus[1] : '', focusText: focus ? focus[2] : '', cards } });
}

{ // 1: a full week against the one before, with everything in it
  const log = {};
  week(log, '2027-02-01', 'steps', [4000, 4100, 4200, 4300, 4400, 4500, 4600]); week(log, '2027-01-25', 'steps', [6000, 6000, null, 6100, 6000, null, 6000]);
  week(log, '2027-02-01', 'sleep', [450, 465, 470, 440, 455, 480, 500]); week(log, '2027-01-25', 'sleep', [420, 430, 410, 400, null, null, 450]);
  week(log, '2027-02-01', 'water', [2500, 2750, 2250, 2000, 3000, 2500, 2500]); week(log, '2027-01-25', 'water', [2000, 2000, 2000, 2000, 2000, 2000, 2050]);
  week(log, '2027-02-01', 'weight', [100.3, null, 100.1, null, 99.8, null, 99.9]); week(log, '2027-01-25', 'weight', [101.2, null, 101, null, 101.1, null, 100.9]);
  week(log, '2027-02-01', 'rt:hab:a', [1, 1, 1, 1, 1, null, null]); week(log, '2027-02-01', 'rt:hab:b', [null, 1, null, null, null, null, 1]); week(log, '2027-02-01', 'rt:hab:c', [1, 1, 1, null, null, null, null]);
  week(log, '2027-02-01', 'fast', [1, 2, 3, null, 1, null, null]);
  week(log, '2027-02-01', 'rt:pray:fajr', [1, 2, 3, null, 1, 1, null]); week(log, '2027-02-01', 'rt:pray:isha', [1, 1, null, 2, 3, null, 1]);
  const life = { 'hab:a': { name: 'Read' }, 'hab:b': { name: 'Call home' }, 'hab:c': { name: 'Stretch' } };
  [4, 3, 2, 3, null, 4, 1].forEach((m, i) => { if (m != null) life[`j:${day('2027-02-01', i)}`] = { mood: m }; });
  report('full week', '2027-02-10', -1, { log, life, food: meals('2027-02-01', [[0, 600, 30], [0, 900, 55], [1, 2100, 120], [3, 1850], [6, 2000, 141]]),
    workouts: [workout('2027-02-02', [['db-bench-5', [8, 8]]]), workout('2027-02-04', [['db-bench-5', [9, 9]]], '23:40'), workout('2027-02-06', [['db-bench-7-5', [8]]], '00:20')] });
}
report('empty week', '2027-02-10', -1);
{ // 3: the week in progress (today is a Wednesday); days to come are not counted
  const log = {};
  week(log, '2027-02-08', 'steps', [3000, 3500, 2000, 9999, null, null, null]); week(log, '2027-02-08', 'sleep', [300, 360, 330]); week(log, '2027-02-08', 'water', [500, 750, 0]);
  week(log, '2027-02-01', 'steps', [3000, 3000, 3000]); week(log, '2027-02-01', 'sleep', [340, 350, 330]); week(log, '2027-02-08', 'weight', [99.5, 99.45]); week(log, '2027-02-01', 'weight', [99.5]);
  report('in progress', '2027-02-10', 0, { log, workouts: [workout('2027-02-09', [['db-bench-5', [8]]])] });
}
{ // 4: partly logged, two days only, no week before; one habit
  const log = {};
  week(log, '2027-01-04', 'steps', [null, 12000, null, null, 11000]); week(log, '2027-01-04', 'water', [null, null, 3000]); week(log, '2027-01-04', 'rt:hab:a', [1, null, null, 1]);
  report('partly logged', '2027-02-10', -5, { log, life: { 'hab:a': { name: 'Read' } }, trainingDays: [] });
}
{ // 5: everything at its goal but a session was missed; habits all the same
  const log = {};
  week(log, '2027-02-15', 'steps', [9500, 9200, 8800, 9100, 9000, 9400, 9700]); week(log, '2027-02-15', 'sleep', [450, 460, 430, 450, 450, 470, 440]); week(log, '2027-02-15', 'water', [2500, 2500, 2400, 2600, 2500, 2500, 2500]);
  week(log, '2027-02-08', 'steps', [9242, 9243, 9242]); week(log, '2027-02-15', 'rt:hab:a', [1, 1]); week(log, '2027-02-15', 'rt:hab:b', [1, 1]);
  report('missed sessions', '2027-02-23', -1, { log, life: { 'hab:a': { name: 'Read' }, 'hab:b': { name: 'Walk' } }, workouts: [workout('2027-02-16', [['plank', [30]]])] });
}
{ // 6: every session done, more trained than planned, only food and mood besides
  report('all sessions', '2027-03-09', -1, { food: meals('2027-03-01', [[2, 1999.5, 99.5]]), life: { 'j:2027-03-02': { mood: 0 }, 'j:2027-03-03': { mood: 1 }, 'j:2027-03-04': {} },
    workouts: ['2027-03-02', '2027-03-04', '2027-03-06', '2027-03-07'].map((d) => workout(d, [['db-bench-5', [8]]])) });
}
{ // 7: on a Sunday the report opens on this week, with sessions not done yet or done
  const log = {};
  week(log, '2027-03-08', 'sleep', [400, 401, 402, 403, 404, 405, 406]); week(log, '2027-03-08', 'water', [2375, 2375, 2375]);
  report('sunday', '2027-03-14', 0, { log, workouts: [workout('2027-03-09', [['db-bench-5', [8]]])] });
  report('sunday, today still open', '2027-03-14', 0, { log, trainingDays: [2, 0], workouts: [] });
  report('sunday, only today left', '2027-03-14', 0, { log, trainingDays: [2, 0], workouts: [workout('2027-03-09', [['db-bench-5', [8]]])] });
  report('monday, week before', '2027-03-15', -1, { log });
}
report('saturday, still to go', '2027-03-12', 0, { log: { '2027-03-10|sleep': 500, '2027-03-11|sleep': 505 } });

/* ---------- Strength records ---------- */
const records = [];
function record(name, today, workouts) {
  setToday(today);
  Object.assign(state, { workouts, hprofile: {}, hlog: {} });
  const r = PLUS.records();
  const html = PLUS.views.records();
  const lines = (label) => {
    const group = html.split(`<h2 class="group-label">${label}</h2><div class="list-group">`)[1];
    if (!group) return [];
    return [...group.split('<h2 class="group-label">')[0].matchAll(/href="#\/exercise\/(.*?)"><span class="grow">(.*?)<span class="li-sub">(.*?)<\/span><\/span><span class="text-right"><b>(.*?)<\/b>(?:<span class="li-sub">(.*?)<\/span>)?/g)]
      .map((m) => ({ progId: m[1], name: m[2], sub: m[3], big: m[4], max: m[5] ?? '' }));
  };
  const news = [...html.matchAll(/<div class="list-item static gap-3"><span class="grow">(.*?)<span class="li-sub">(.*?)<\/span><\/span><b>(.*?)<\/b>/g)].map((m) => ({ name: m[1], sub: m[2], big: m[3] }));
  const moved = html.match(/(Weight moved this week.*?)<\/h2><b class="num-lg">(.*?)<\/b><\/div><p class="small muted m-0 mt-1">(.*?)<\/p>\s*<div class="wk-bars" role="img" aria-label="(.*?)"/);
  const ids = [...new Set(workouts.flatMap((w) => w.entries.map((e) => e.progId))), 'db-row-5'];
  records.push({ name, today, workouts,
    news: r.news.map((x) => ({ progId: x.p.id, v: x.v, was: x.was, at: x.at })),
    best: r.best.map((b) => ({ cat: b.cat.id, top: b.top.id, by: Object.fromEntries(Object.entries(b.by).map(([k, s]) => [k, s.v])), est: b.est ? b.est.v : null })),
    volume: PLUS.volume(8).map((v) => ({ mon: v.mon, kg: v.kg })),
    sets: ids.map((id) => ({ id, best: PLUS.bestSet(id), beats: [1, 8, 11, 13, 31, 100].map((v) => [v, PLUS.beats(id, v)]) })),
    page: { empty: !r.best.length, news, moved: moved ? { title: moved[1], big: moved[2], sub: moved[3], spoken: moved[4] } : null, dumbbells: lines('Dumbbells'), bodyweight: lines('Bodyweight') } });
}
const pick = (f) => Object.values(PROG).find(({ p, cat }) => f(p, cat)).p.id;
const oneSided = pick((p) => p.weight > 0 && p.perSide), hold = pick((p) => p.type === 'hold' && p.weight == null), zero = pick((p) => p.weight === 0), body = pick((p, c) => !c.id.startsWith('db-') && p.type !== 'hold');
record('nothing yet', '2027-02-10', []);
record('first time only', '2027-02-10', [workout('2027-02-09', [[body, [12, 10]]])]);
record('sunday, a whole week', '2027-02-14', [workout('2027-02-03', [['db-bench-5', [10]]]), workout('2027-02-12', [['db-bench-5', [8]]])]);
record('monday morning', '2027-02-15', [workout('2027-02-12', [['db-bench-5', [8]]])]);
record('a long history', '2027-02-10', [
  workout('2026-12-01', [['db-bench-5', [8, 8, 8]], [body, [5, 6]]]),
  workout('2026-12-20', [['db-bench-5', [12, 12, 12]], [hold, [20, 25]], [oneSided, [8, 8]]]),
  workout('2027-01-03', [['db-bench-7-5', [8, 9]], [zero, [10]]], '23:30'),
  workout('2027-01-04', [['db-bench-7-5', [13, 14]], [body, [9]]], '00:30'),        // Monday by local time, Sunday in UTC
  workout('2027-01-18', [['db-bench-5', [15]], [oneSided, [10, 11]], [hold, [45]]]),
  workout('2027-02-01', [['db-bench-10', [8, 8]], [body, [9, 9]], [zero, [12]], ['unknown-exercise', [99]]]),
  workout('2027-02-08', [['db-bench-10', [10, 0]], [body, [16]], [hold, [44]], [oneSided, [12, 12, 12]]]),
  workout('2027-02-09', [['db-bench-12-5', [1]], [body, [0, 0]]]),
]);
record('sets over twelve only', '2027-02-10', [workout('2027-02-09', [['db-bench-5', [15, 20]]]), workout('2027-02-10', [['db-bench-5', [21]], [body, [1]]], '07:00')]);

const est = [];
for (const kg of [0, 5, 7.5, 20]) for (const reps of [0, 1, 2, 8, 12, 13]) est.push({ kg, reps, v: PLUS.est1(kg, reps) });

const out = path.join(root, 'native', 'app', 'src', 'test', 'resources', 'web-plus.json');
fs.writeFileSync(out, JSON.stringify({ zone: 'Europe/Berlin', reports, records, est1: est }));
console.log(`web-plus.json: ${reports.length} weeks, ${records.length} histories, ${(fs.statSync(out).size / 1024).toFixed(0)} KB`);
