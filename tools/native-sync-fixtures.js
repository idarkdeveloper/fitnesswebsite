#!/usr/bin/env node
/* Writes what the web app's sync-core.js computes, for the native port to be compared against:
     node tools/native-sync-fixtures.js
   Cases: every merge() the scenarios of tools/test-merge.js make (the random ones sampled), plus
   hand-made and random documents. Output: native/app/src/test/resources/web-sync.json */
'use strict';
const fs = require('fs'), path = require('path');
const C = require('../sync-core.js');

const json = (v) => (v === undefined ? null : JSON.parse(JSON.stringify(v)));
const cases = [];
const add = (name, local, remote, now) => {
  const l = json(local), r = json(remote);
  const out = real(json(local), json(remote), now);
  cases.push({ name, local: l, remote: r, now, merged: json(out.doc), lostLocal: out.lostLocal });
};
const real = C.merge;

/* ---- 1. The scenarios of test-merge.js ---- */
const captured = [];
C.merge = (local, remote, now) => { captured.push([json(local), json(remote), now]); return real(local, remote, now); };
const log = console.log; console.log = () => {};
require('./test-merge.js');
console.log = log;
C.merge = real;
const step = Math.max(1, Math.floor(captured.length / 25));
captured.forEach(([l, r, now], i) => { if (i < 20 || i % step === 0 || i > captured.length - 4) add('test-merge ' + i, l, r, now); });

/* ---- 2. Hand-made cases ---- */
const NOW = '2026-12-22T10:00:00.000Z';
const at = (h) => `2026-12-2${h < 24 ? 1 : 2}T${String(h % 24).padStart(2, '0')}:00:00.000Z`;
const data = (more = {}) => ({
  profile: { name: 'Sam', theme: 'garden', pro: false }, routineId: 'foundation', trainingDays: [1, 3, 5], restSeconds: 90,
  reminders: { daily: { enabled: false, time: '18:00' }, plan: { enabled: true, day: 5, time: '18:00' }, water: { enabled: false, every: 2, from: '09:00', to: '21:00' } },
  warmup: true, current: {}, levels: {}, joined: {}, workouts: [], hprofile: {}, hlog: {}, foods: {}, grocery: {}, videos: {}, stock: {}, careshop: {}, life: {}, meals: [], ...more,
});
const doc = (d = {}, meta = {}) => ({ schema: 1, gen: 0, data: data(d), stamps: {}, deleted: {}, ...meta });
const w = (id, h) => ({ id, at: at(h), routineName: 'R', entries: [{ progId: 'wall-pushups', level: 1, values: [10, 12], passed: true }] });
const m = (id, h, kcal = 100) => ({ id, day: at(h).slice(0, 10), at: at(h), name: 'Crème brûlée ' + id, kcal, protein: 7.5 });
const rich = {
  hlog: { '2026-12-22|weight': 80.5, '2026-12-22|water': 2500, '2026-12-22|sleep': 437, '2026-12-22|bodyfat': 7.25 },
  hprofile: { age: 30, height: 178, activity: 1.375, goalWeight: 75, 'shift|2026-12-21': 'evening', dislikes: 'cabbage,tea', meter: null, prayer: { on: true, lat: 50.11, lon: 8.682 } },
  life: { 'j:2026-12-22': { mood: null, text: 'صباح الخير · 朝 · 🌱 "quotes" \\ / \n new line' }, areas: { Mind: 5 }, cfg: { budget: 300 }, 'v:abc': { text: 'x', img: 'data:image/jpeg;base64,AAAA/+==', at: 1766397600000 } },
  grocery: { '2026-12-21|eggs': 1, '2026-12-21|spinach': { b: 0.5, sub: 'kale', sb: 0.25 } },
  stock: { sun: { name: 'SPF', size: 50, unit: 'ml', perUse: 1.25, left: 33.75 } }, careshop: { sun: 1 },
  levels: { 'wall-pushups': 2 }, current: { pushups: 1 }, joined: { pushups: '2026-12-01' },
  somethingNew: { deep: [1, 2.5, { a: null }], flag: false }, futureThing: [],
  foods: { f1: { name: 'Oats', kcal: 380, protein: 13.2, fat: 7, salt: 0.01 } },
  workouts: [w('a', 1), w('b', 2)], meals: [m('m1', 3), m('m2', 4, 0)],
};
add('same rich document', doc(rich), doc(rich), NOW);
add('no remote yet', doc(rich), null, NOW);
add('no remote yet, future stamp', doc(rich, { stamps: { restSeconds: '2099-01-01T00:00:00Z', 'hlog.2026-12-22|water': at(5) } }), null, NOW);
add('no local', null, doc(rich), NOW);
add('remote is a newer generation', doc(rich), doc({}, { gen: 1 }), NOW);
add('local is a newer generation', doc({}, { gen: 2 }), doc(rich, { gen: 1 }), NOW);
add('remote is a newer generation, only a journal entry here', doc({ life: { 'j:2026-12-22': { text: 'x' } } }), doc({}, { gen: 1 }), NOW);
add('remote is a newer generation, only settings here', doc({ life: { cfg: { budget: 1 } }, foods: rich.foods }), doc({}, { gen: 1 }), NOW);
add('newer generation, empty local', doc(), doc(rich, { gen: 3 }), NOW);
for (const [label, ls, rs] of [['local newer', at(9), at(8)], ['remote newer', at(8), at(9)], ['equal', at(8), at(8)], ['only local', at(8), null], ['only remote', null, at(8)],
  ['neither', null, null], ['local far future', '2099-05-01T00:00:00.000Z', at(8)], ['both far future', '2099-05-01T00:00:00.000Z', '2098-01-01T00:00:00.000Z'],
  ['just inside skew', '2026-12-22T10:04:59.000Z', at(8)], ['unparsable', 'yesterday', at(8)], ['offset form', '2026-12-21T09:00:00+02:00', at(8)]]) {
  for (const path_ of ['restSeconds', 'profile.name', 'reminders', 'hlog.2026-12-22|weight', 'life.j:2026-12-22', 'current.pushups', 'foods.f1']) {
    const mine = json(data(rich));
    C_set(mine, path_, path_ === 'restSeconds' ? 120 : path_ === 'profile.name' ? 'Phone' : path_.startsWith('hlog') ? 79.25 : path_.startsWith('current') ? 3 : { x: 1.5 });
    add(`${label} ${path_}`, { schema: 1, gen: 0, data: mine, stamps: ls ? { [path_]: ls } : {}, deleted: {} }, doc(rich, { stamps: rs ? { [path_]: rs } : {} }), NOW);
  }
}
function C_set(d, p, v) { const i = p.indexOf('.'); if (i < 0) d[p] = v; else { const h = p.slice(0, i); (d[h] = d[h] || {})[p.slice(i + 1)] = v; } }
for (const side of ['local', 'remote']) {
  const gone = json(data(rich)); delete gone.hlog['2026-12-22|water']; delete gone.foods.f1; gone.restSeconds = null; delete gone.warmup;
  const g = { schema: 1, gen: 0, data: gone, stamps: { 'hlog.2026-12-22|water': at(9), 'foods.f1': at(9), restSeconds: at(9) }, deleted: {} };
  add(`values removed on ${side}`, side === 'local' ? g : doc(rich), side === 'local' ? doc(rich) : g, NOW);
  add(`values removed on ${side} without stamps`, side === 'local' ? { ...g, stamps: {} } : doc(rich), side === 'local' ? doc(rich) : { ...g, stamps: {} }, NOW);
  const t = doc(rich, { deleted: { a: at(5), m1: at(6), nothing: at(7) } });
  add(`tombstones on ${side}`, side === 'local' ? t : doc(rich), side === 'local' ? doc(rich) : t, NOW);
}
add('tombstones both sides', doc(rich, { deleted: { a: at(9), m2: at(2) } }), doc(rich, { deleted: { a: at(2), m2: at(9) } }), NOW);
add('same id both sides', doc({ workouts: [w('a', 9)], meals: [m('m1', 9, 999)] }), doc({ workouts: [w('a', 2)], meals: [m('m1', 2, 1)] }), NOW);
add('same time, ids decide the order', doc({ workouts: [w('z', 3), w('b', 3)] }), doc({ workouts: [w('a', 3), w('Z', 3)] }), NOW);
add('levels differ', doc({ levels: { a: 1, b: 3, c: 2 } }), doc({ levels: { a: 3, b: 1, d: 0 } }), NOW);
add('map keys on one side only', doc({ hlog: { 'd|weight': 80 }, life: { 'n:1': { title: 'a' } }, grocery: { x: 1 } }), doc({ hlog: { 'd|steps': 9000 }, life: { 'n:2': { title: 'b' } }, stock: { y: { left: 2 } } }), NOW);
add('unknown keys in data: remote wins', doc({ somethingNew: 1, onlyMine: true }), doc({ somethingNew: { z: [1.5] } }), NOW);
add('dots in map keys', doc({ foods: { 'a.b.c': { name: '1' } } }, { stamps: { 'foods.a.b.c': at(9) } }), doc({ foods: {} }, { stamps: { 'foods.a.b.c': at(2) } }), NOW);
add('old document without health fields', doc(rich), { schema: 1, gen: 0, data: { profile: { name: '', theme: 'light' }, current: {}, levels: {}, joined: {}, workouts: [w('old', 1)] }, stamps: {}, deleted: {} }, NOW);
add('stamps for paths that are not registers', doc(rich, { stamps: { levels: at(9), nonsense: at(9), 'x.y': at(9), 'profile.email': at(9) } }), doc(rich), NOW);
add('numbers', doc({ hlog: { a: 0, b: -3.5, c: 1e-7, d: 123456789012, e: 0.30000000000000004, f: 100 } }), doc({ hlog: { g: 80.5, h: 2500, i: 7.25 } }), NOW);

/* ---- 3. Random documents ---- */
let seed = 7; const rnd = (n) => { seed = (seed * 48271) % 2147483647; return seed % n; };
const pickOf = (a) => a[rnd(a.length)];
const stampPool = [at(1), at(5), at(5), at(9), at(30), '2030-01-01T00:00:00.000Z'];
const randomDoc = () => {
  const d = data({ restSeconds: pickOf([60, 90, 120]), warmup: rnd(2) === 0 });
  const stamps = {}, deleted = {};
  for (let i = 0; i < rnd(5); i++) d.workouts.push(w('w' + rnd(8), rnd(20)));
  for (let i = 0; i < rnd(5); i++) d.meals.push(m('m' + rnd(8), rnd(20), rnd(900)));
  for (let i = 0; i < rnd(6); i++) d.hlog[`2026-12-2${rnd(3)}|${pickOf(['weight', 'steps', 'water'])}`] = pickOf([80, 80.5, 7.25, 2500, rnd(10000)]);
  for (let i = 0; i < rnd(3); i++) d.levels[pickOf(['p', 'q', 'r'])] = rnd(4);
  for (let i = 0; i < rnd(3); i++) d.life[pickOf(['g:1', 'n:1', 'areas'])] = { v: rnd(5), t: pickOf(['é', '€', '✓']) };
  if (rnd(2)) d.profile.name = pickOf(['', 'A', 'Ünïcode']);
  if (rnd(3) === 0) delete d.restSeconds;
  if (rnd(4) === 0) d.hprofile.meter = pickOf([null, { addr: 'aa' }]);
  const paths = ['restSeconds', 'warmup', 'profile.name', 'hlog.2026-12-20|weight', 'hlog.2026-12-21|steps', 'life.g:1', 'life.n:1', 'hprofile.meter', 'trainingDays'];
  for (let i = 0; i < rnd(7); i++) stamps[pickOf(paths)] = pickOf(stampPool);
  for (let i = 0; i < rnd(3); i++) deleted[pickOf(['w1', 'w2', 'm1', 'm3'])] = pickOf(stampPool);
  return { schema: 1, gen: rnd(12) === 0 ? 1 : 0, data: d, stamps, deleted };
};
for (let i = 0; i < 50; i++) add('random ' + i, randomDoc(), rnd(10) === 0 ? null : randomDoc(), NOW);

/* ---- validateDoc ---- */
const validate = [];
const v = (name, d) => validate.push({ name, doc: json(d), result: C.validateDoc(json(d)) });
const good = doc(rich);
v('good', good); v('minimal', doc()); v('null', null); v('array', []); v('number', 5); v('string', 'x');
v('schema 99', { ...good, schema: 99 }); v('schema string', { ...good, schema: '1' }); v('schema missing', { gen: 0, data: good.data });
v('gen -1', { ...good, gen: -1 }); v('gen 1.5', { ...good, gen: 1.5 }); v('gen string', { ...good, gen: '0' }); v('gen 2', { ...good, gen: 2 });
v('no data', { ...good, data: null }); v('data array', { ...good, data: [] });
const bad = (name, patch) => v(name, { ...good, data: { ...good.data, ...patch } });
bad('workouts not array', { workouts: {} }); bad('workout id number', { workouts: [{ id: 1, at: 'x' }] }); bad('workout no at', { workouts: [{ id: 'a' }] }); bad('workout null', { workouts: [null] });
bad('level 9', { levels: { x: 9 } }); bad('level -1', { levels: { x: -1 } }); bad('level 1.5', { levels: { x: 1.5 } }); bad('level string', { levels: { x: '1' } }); bad('levels array', { levels: [] });
bad('current null', { current: null }); bad('joined array', { joined: [] }); bad('profile missing', { profile: undefined });
bad('meals object', { meals: {} }); bad('meal kcal string', { meals: [{ id: 'x', at: 'y', kcal: 'lots' }] }); bad('meal no kcal', { meals: [{ id: 'x', at: 'y' }] }); bad('meal no at', { meals: [{ id: 'x', kcal: 1 }] });
bad('hlog string', { hlog: { 'd|weight': '115' } }); bad('hlog null value', { hlog: { 'd|weight': null } }); bad('hlog array', { hlog: [] });
for (const k of ['hprofile', 'foods', 'grocery', 'videos', 'stock', 'careshop', 'life', 'reminders']) { bad(k + ' array', { [k]: [] }); bad(k + ' null', { [k]: null }); }
bad('no optional fields', { meals: undefined, hlog: undefined, hprofile: undefined, foods: undefined });
v('stamps missing', { ...good, stamps: undefined }); v('deleted array', { ...good, deleted: [] });

const out = path.join(__dirname, '..', 'native/app/src/test/resources/web-sync.json');
fs.mkdirSync(path.dirname(out), { recursive: true });
fs.writeFileSync(out, JSON.stringify({ cases, validate }) + '\n');
console.log(`${cases.length} merge cases, ${validate.length} validate cases, ${fs.statSync(out).size} bytes`);
