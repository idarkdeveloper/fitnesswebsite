#!/usr/bin/env node
/* Writes what the web app itself computes, for the native app's tests to compare against:
     node tools/native-fixtures.js
   It loads mealplan.js and runs the real functions cut out of app.js (dayInfo, shiftOn, targets ...), not copies.
   Output: native/app/src/test/resources/web-meals.json */
const fs = require('fs'), path = require('path'), vm = require('vm');
const root = path.join(__dirname, '..');
const APP = fs.readFileSync(path.join(root, 'app.js'), 'utf8');

/** The source of one top-level declaration of app.js. */
function grab(name) {
  const head = APP.match(new RegExp(`^function ${name}\\(.*$`, 'm'));
  const fn = head && (/\{.*\}\s*(\/\/.*)?$/.test(head[0]) ? [head[0]] : APP.slice(head.index).match(/^[\s\S]*?\n\}/));
  const line = APP.match(new RegExp(`^const ${name} = .*$`, 'm'));
  if (line && !/[[{(]\s*(\/\/.*)?$/.test(line[0])) return line[0];
  if (line) return APP.match(new RegExp(`^const ${name} = [\\s\\S]*?\\n[\\]}];`, 'm'))[0];
  if (fn) return fn[0];
  throw new Error('not found in app.js: ' + name);
}

const ctx = { window: {}, console };
vm.createContext(ctx);
for (const f of ['mealplan.js']) vm.runInContext(fs.readFileSync(path.join(root, f), 'utf8'), ctx, { filename: f });
const names = ['clamp', 'pad', 'DAY_MS', 'dayKey', 'fromKey', 'addDays', 'keyAdd', 'hp', 'dislikes', 'series', 'latestOn', 'avg7', 'KCAL_PER_KG', 'adaptiveTdee', 'targets',
  'planIdx', 'weekStart', 'qtyName', 'dishOf', 'r1', 'r2', 'NUT_KEYS', 'nutOf', 'mealInfo', 'SHIFTS', 'shiftWorkDays', 'shiftForWeek', 'shiftOn', 'autoStandIn', 'unticked', 'markedOut', 'untickedFor', 'subsFor',
  'blockedFor', 'swapBlocked', 'dinnerItems', 'dayInfo', 'topUps', 'weekNeeds', 'nutReference', 'dayNutrients', 'HARAM', 'HALAL_DOUBT', 'halalCheck'];
const src = `const state = { hprofile: {}, hlog: {}, meals: [], grocery: {} };\nconst todayKey = () => '2026-12-22';\nconst hk = (d, f) => d + '|' + f;\n`
  + names.map(grab).join('\n') + `\nthis.web = { state, dayInfo, shiftOn, shiftForWeek, targets, dayNutrients, nutReference, topUps, weekNeeds, mealInfo, keyAdd, halalCheck };`;
vm.runInContext(src, ctx, { filename: 'app.js (extracted)' });
const W = ctx.web, M = ctx.window.PF_MEALS;

// The owner's seeded settings (app.js seedShift).
Object.assign(W.state.hprofile, { dislikes: 'cabbage,tea', bread: 'durum', 'shift|2026-11-23': 'evening', shiftDays: '1,2,3,4,5' });
M.setDislikes(['cabbage', 'tea']); M.setBread('durum');

const info = (week, i) => {
  const d = W.dayInfo(i, week);
  return { day: W.keyAdd(week, i), shift: d.shift, kcal: Math.round(d.kcal), protein: Math.round(d.protein),
    meals: d.meals.map((m) => ({ slot: m.label, items: m.items, text: m.text, kcal: Math.round(m.kcal), protein: Math.round(m.protein), at: m.at || null, pack: !!m.pack, note: m.note || '', nut: m.nut })) };
};
// Before the first set week, evening weeks, morning weeks (all seven days, so weekends are in).
const weeks = ['2026-11-16', '2026-11-23', '2026-11-30', '2026-12-21', '2026-12-28', '2027-03-08'];
const days = weeks.flatMap((w) => [0, 1, 2, 3, 4, 5, 6].map((i) => info(w, i)));

// A week with a changed rotation and Saturday work, for the shift rules.
const shiftCase = { set: { 'shift|2026-12-07': 'off', 'shift|2027-01-04': 'morning', shiftDays: '1,3,6' } };
Object.assign(W.state.hprofile, shiftCase.set);
shiftCase.weeks = Object.fromEntries(Array.from({ length: 12 }, (_, i) => W.keyAdd('2026-11-16', 7 * i)).map((w) => [w, W.shiftForWeek(w)]));
shiftCase.days = Object.fromEntries(Array.from({ length: 70 }, (_, i) => W.keyAdd('2026-11-30', i)).map((d) => [d, W.shiftOn(d)]));
for (const k of Object.keys(shiftCase.set)) delete W.state.hprofile[k];
W.state.hprofile.shiftDays = '1,2,3,4,5';

// Calorie and protein targets, for several bodies and logs.
function targetsFor(c) {
  W.state.hprofile = { dislikes: 'cabbage,tea', bread: 'durum', 'shift|2026-11-23': 'evening', ...c.hp };
  W.state.hlog = c.hlog || {}; W.state.meals = c.meals || [];
  const T = W.targets('2026-12-22');
  return { ...c, out: T && { kcal: T.kcal, protein: T.protein, tdee: Math.round(T.tdee), formula: Math.round(T.formula), adaptive: !!T.adaptive },
    ref: W.nutReference(T), top: (() => { const d = W.dayInfo(1, '2026-12-21'); return W.topUps(d, T); })() };
}
const me = { sex: 'male', age: 40, height: 180, goalWeight: 80, rate: 1 };
const logged = (n, kcal) => Array.from({ length: n }, (_, i) => ({ id: 'm' + i, day: W.keyAdd('2026-12-22', -(i + 1)), at: '', name: 'x', kcal }));
const weighed = Object.fromEntries(Array.from({ length: 11 }, (_, i) => [`${W.keyAdd('2026-12-22', -(2 * i + 1))}|weight`, 112 + 0.2 * i]));
const targets = [
  { hp: {}, hlog: { '2026-12-20|weight': 92.7 } },
  { hp: me, hlog: {} },
  { hp: me, hlog: { '2026-12-20|weight': 92.7 } },
  { hp: me, hlog: { '2026-12-20|weight': 92.7, '2026-12-18|weight': 93.4, '2026-12-01|weight': 96 } },
  { hp: { ...me, activity: 1.55, rate: 0.5 }, hlog: { '2026-10-02|weight': 98.4 } },
  { hp: { sex: 'female', age: 61, height: 152, goalWeight: 45, rate: 1, activity: 1.2 }, hlog: { '2026-12-21|weight': 52 } },
  { hp: { sex: 'female', age: 28, height: 168 }, hlog: { '2026-12-21|weight': 64.3 } },
  { hp: me, hlog: weighed, meals: logged(16, 2100) },
  { hp: me, hlog: weighed, meals: logged(11, 1700) },
  { hp: { ...me, adaptive: false }, hlog: weighed, meals: logged(16, 2100) },
].map(targetsFor);

// The halal check on scanned products.
const halal = [
  { labels_tags: ['en:halal'], ingredients_text: 'Chicken, salt' },
  {},
  { ingredients_text_de: 'Zucker, Glukosesirup, Gelatine, Aroma' },
  { ingredients_text: 'water, pork, salt' },
  { ingredients_text: 'sugar, flour', additives_tags: ['en:e120'] },
  { ingredients_text_de: 'Kuhmilch, Lab, Salz' },
  { ingredients_text_de: 'Kuhmilch, mikrobielles Lab, Salz', labels_tags: ['en:vegetarian'] },
  { ingredients_text_de: 'Hähnchenbrustfilet, Salz, Aroma' },
  { ingredients_text_en: 'wheat flour, water, salt', ingredients_analysis_tags: ['en:vegan'] },
  { ingredients_text_de: 'Weizenmehl, Wasser, Salz' },
  { ingredients_text: 'sugar, emulsifier (E471), cocoa', additives_tags: ['en:e471'] },
  { ingredients_text_de: 'Essig, Weinessig, Senfsaat' },
].map((product) => ({ product, out: W.halalCheck(product) }));

const out = path.join(root, 'native', 'app', 'src', 'test', 'resources', 'web-meals.json');
fs.writeFileSync(out, JSON.stringify({ days, shiftCase, targets, halal }));
console.log(`web-meals.json: ${days.length} days, ${targets.length} target cases, ${(fs.statSync(out).size / 1024).toFixed(0)} KB`);
