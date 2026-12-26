#!/usr/bin/env node
/* What the web app plans, lists and shows for the Meal tab, for MealParityTest to compare the native app against:
     node tools/native-meal-fixtures.js
   It runs mealplan.js, recipes.js and the functions cut out of app.js, not copies of them.
   Output: native/app/src/test/resources/web-meal-parity.json */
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

const TODAY = '2026-12-22';
const ctx = { window: {}, console };
vm.createContext(ctx);
for (const f of ['mealplan.js', 'recipes.js']) vm.runInContext(fs.readFileSync(path.join(root, f), 'utf8'), ctx, { filename: f });
const names = ['clamp', 'pad', 'DAY_MS', 'dayKey', 'fromKey', 'addDays', 'keyAdd', 'hp', 'dislikes', 'series', 'latestOn', 'avg7', 'KCAL_PER_KG', 'adaptiveTdee', 'targets',
  'planIdx', 'weekStart', 'qtyName', 'dishOf', 'r1', 'r2', 'NUT_KEYS', 'nutOf', 'mealInfo', 'SHIFTS', 'shiftWorkDays', 'shiftForWeek', 'shiftOn', 'autoStandIn', 'unticked', 'markedOut', 'untickedFor', 'subsFor',
  'blockedFor', 'swapBlocked', 'dinnerItems', 'dayInfo', 'topUps', 'stillNeeds', 'weekNeeds', 'KEEP_SECTIONS', 'KEEP_ITEMS', 'keeps', 'CARRY_WEEKS', 'leftoverAfter', 'groceryList', 'roundQty',
  'fmtAmt', 'fmtQty', 'ingShort', 'groceryStatus', 'swapPreview', 'RECIPE_STYLES', 'RECIPE_NAMES', 'recipeName', 'FRACTIONS', 'recipeAmt', 'recipeSheet'];
const src = `const state = { hprofile: {}, hlog: {}, meals: [], grocery: {} };\nconst todayKey = () => '${TODAY}';\nconst hk = (d, f) => d + '|' + f;\n`
  + `let sheet = null; const openSheet = (title, body) => { sheet = { title, body }; }; const esc = (s) => String(s); const nf = (n) => Math.round(n).toLocaleString('en-US');\n`
  + names.map(grab).join('\n') + `\nthis.web = { state, dayInfo, groceryList, groceryStatus, stillNeeds, subsFor, blockedFor, swapPreview, keyAdd, recipe: (id, n, wk) => { sheet = null; recipeSheet(id, n, wk); return sheet; } };`;
vm.runInContext(src, ctx, { filename: 'app.js (extracted)' });
const W = ctx.web, M = ctx.window.PF_MEALS;

/* 1. The generator: settings combinations over weeks that cross every plan version. */
const settings = [
  { dislikes: '', bread: 'roti' },
  { dislikes: '', bread: 'durum' },
  { dislikes: 'cabbage,tea', bread: 'durum' },
  { dislikes: 'cabbage', bread: 'roti' },
  { dislikes: 'eggs', bread: 'durum' },
  { dislikes: 'chicken,fish,turkey', bread: 'roti' },
  { dislikes: 'paneer,spinach,okra,mushrooms,aubergine', bread: 'durum' },
  { dislikes: 'cauliflower,broccoli,cabbage,pumpkin,zucchini,aubergine,beans,okra,mushrooms,carrot,peas,capsicum,mixedveg,tea', bread: 'roti' },
  { dislikes: 'lambfeet,tuna,salmon', bread: 'roti' },
  { dislikes: 'chicken,turkey,eggs,paneer,fish,tuna,salmon', bread: 'durum' },
  { dislikes: 'cabbage,tea,dish:lemonrice', bread: 'durum' },
  { dislikes: 'dish:lemonrice,dish:nihari,dish:biryani,dish:gobi,dish:sabzi,dish:tikka,dish:oatsquark,dish:quarkfruit', bread: 'roti' },
  { dislikes: 'tea,' + M.dishGroups().flatMap(([, ids]) => ids.slice(1)).map((id) => 'dish:' + id).join(','), bread: 'roti' },
];
const weeks = ['2026-11-09', '2026-11-16', '2026-11-23', '2026-11-30', '2026-12-21', '2026-12-28', '2027-03-08', '2027-07-05', '2027-10-25'];
const plans = settings.map((s) => {
  M.setDislikes(s.dislikes.split(',')); M.setBread(s.bread);
  return { ...s, weeks: Object.fromEntries(weeks.map((w) => [w, M.weekPlan(w)])) };
});

/* 2. Four weeks of grocery lists with nothing noted, then with ticks, amounts, stand-ins and "not bought". */
const owner = { dislikes: 'cabbage,tea', bread: 'durum', 'shift|2026-11-23': 'evening', shiftDays: '1,2,3,4,5' };
M.setDislikes(['cabbage', 'tea']); M.setBread('durum');
const me = { sex: 'male', age: 40, height: 180, goalWeight: 80, rate: 1 };
const groWeeks = ['2026-12-07', '2026-12-14', '2026-12-21', '2026-12-28'];
const first = (items, ids) => ids.find((i) => items.some((x) => x.id === i));
/** The records plus a tick for everything else on these weeks' lists (unticked would count as not bought). */
function ticked(hprofile, hlog, records, weeks) {
  Object.assign(W.state, { hprofile: { ...hprofile }, hlog: { ...hlog }, meals: [], grocery: { ...records } });
  M.setDislikes((hprofile.dislikes || '').split(',')); M.setBread(hprofile.bread);
  const out = { ...records };
  for (const wk of weeks) for (const s of W.groceryList(wk).sections) for (const it of s.items) out[`${wk}|${it.id}`] ??= 1;
  return out;
}
function snapshot(label, hprofile, hlog, records) {
  Object.assign(W.state, { hprofile: { ...hprofile }, hlog: { ...hlog }, meals: [], grocery: JSON.parse(JSON.stringify(records)) });
  M.setDislikes((hprofile.dislikes || '').split(',')); M.setBread(hprofile.bread);              // app.js applyDislikes
  return { label, hp: hprofile, hlog, records, weeks: groWeeks.map((wk) => {
    const g = W.groceryList(wk);
    const rows = g.sections.map((s) => ({ name: s.name, items: s.items.map((it) => ({ id: it.id, name: it.name, qty: it.qty, packs: it.packs, need: it.need, have: Math.round(it.have * 1000) / 1000, covered: it.covered, status: W.groceryStatus(it.id, W.state.grocery[`${wk}|${it.id}`], wk) })) }));
    const days = [0, 1, 2, 3, 4, 5, 6].map((i) => W.dayInfo(i, wk).meals.map((m) => ({ slot: m.label, text: m.text, kcal: Math.round(m.kcal), protein: Math.round(m.protein), nut: m.nut })));
    return { week: wk, withTopUps: g.withTopUps, sections: rows, subs: W.subsFor(wk), blocked: W.blockedFor(wk), needs: [0, 1, 2, 3, 4, 5, 6].map((i) => W.stillNeeds(W.dayInfo(i, wk))), days };
  }) };
}
const records = {
  // Bought more than needed (carries over), ticked, "Have it" candidates.
  '2026-12-07|rice': { b: 2000 }, '2026-12-07|eggs': 1, '2026-12-07|potato': { b: 3000 }, '2026-12-07|chicken': { b: 3000 }, '2026-12-07|dal': { b: 1000 },
  '2026-12-14|atta': 1, '2026-12-14|peas': { b: 900 }, '2026-12-14|oil': { b: 1000 },
  // This week: stand-ins of every kind.
  '2026-12-21|spinach': { b: 0, sub: 'kale', sb: 400 }, '2026-12-21|chicken': { b: 200, sub: 'turkey', sb: 800 },
  '2026-12-21|paneer': { b: 0, sub: 'tofu' }, '2026-12-21|cauliflower': { b: 0 }, '2026-12-21|oats': { b: 0 }, '2026-12-21|tuna': { b: 0 },
  '2026-12-21|rice': { b: 500 }, '2026-12-21|tinnedtom': { b: 1200 },
  '2026-12-21|carrot': { b: 0, sub: 'other', cn: 'Methi leaves from the Turkish shop', ck: 49, cp: 4.4, sb: 300 },
  '2026-12-28|eggs': { b: 0, sub: 'paneer', sb: 400 }, '2026-12-28|fish': { b: 0, sub: 'other', cn: 'lamb chops', sb: 500 },
  '2026-12-28|atta': { b: 0, sub: 'other', cn: 'Spelt flour' }, '2026-12-28|sooji': { b: 0 }, '2026-12-28|fruit': { b: 6 },
};
const grocery = [
  snapshot('no targets', owner, {}, {}),
  snapshot('with top-ups', { ...owner, ...me }, { '2026-12-20|weight': 92.7 }, {}),
  snapshot('noted', { ...owner, ...me }, { '2026-12-20|weight': 92.7 }, records),
  snapshot('noted, no shift, roti', { dislikes: '', bread: 'roti' }, {}, records),
  snapshot('noted, the rest ticked', { ...owner, ...me }, { '2026-12-20|weight': 92.7 }, ticked({ ...owner, ...me }, { '2026-12-20|weight': 92.7 }, records, groWeeks)),
  snapshot('one tick', owner, {}, { '2026-12-21|chicken': 1 }),
  snapshot('some ticked', { ...owner, ...me }, { '2026-12-20|weight': 92.7 }, Object.fromEntries(['rice', 'atta', 'oil', 'onion', 'dal', 'eggs', 'tomato', 'mixedveg', 'curd', 'chicken', 'wraps'].map((x) => [`2026-12-21|${x}`, 1]))),
];

/* 3. Recipes: every dish plain, and every dish with stand-ins for its ingredients. */
function recipes(label, noted) {
  const records = Object.keys(noted).length ? ticked(owner, {}, noted, ['2026-12-21']) : noted;
  Object.assign(W.state, { hprofile: { ...owner }, hlog: {}, meals: [], grocery: records });
  M.setDislikes(['cabbage', 'tea']); M.setBread('durum');
  const out = [];
  for (const id of Object.keys(M.DISH)) for (const n of [1, 3]) {
    const s = W.recipe(id, n, '2026-12-21'); if (!s) continue;
    const list = (cls) => [...((s.body.match(new RegExp(`<ul class="${cls}">([\\s\\S]*?)</ul>`)) || s.body.match(new RegExp(`<ol class="${cls}">([\\s\\S]*?)</ol>`)) || [])[1] || '').matchAll(/<li( class="muted")?>([\s\S]*?)<\/li>/g)].filter((m) => !m[1]).map((m) => m[2].replace(/<[^>]+>/g, ''));
    const meta = s.body.match(/sheet-meta">([^<]*)</)[1];
    const swapped = s.body.match(/accent-text">Made with ([\s\S]*?), from what you bought\./);
    out.push({ id, n, name: s.title, meta, swaps: swapped ? swapped[1] : '', lines: list('recipe-ings'), steps: list('recipe-steps'), tip: (s.body.match(/note-box mt-3">([^<]*)</) || [])[1] || '' });
  }
  return { label, records, recipes: out };
}
const sub = (ing, to, extra) => [`2026-12-21|${ing}`, { b: 0, sub: to, ...extra }];
const recipeCases = [
  recipes('plain', {}),
  recipes('turkey for chicken', Object.fromEntries([sub('chicken', 'turkey'), sub('spinach', 'chard'), sub('paneer', 'tofu')])),
  recipes('eggs for chicken', Object.fromEntries([sub('chicken', 'eggs'), sub('turkey', 'tuna'), sub('fish', 'prawns'), sub('paneer', 'chicken'), sub('cauliflower', 'broccoli')])),
  recipes('fish for chicken', Object.fromEntries([sub('chicken', 'fish'), sub('eggs', 'paneer'), sub('dal', 'moong'), sub('chana', 'rajma'), sub('mixedveg', 'other', { cn: 'Frozen stir fry mix' })])),
];

const out = path.join(root, 'native', 'app', 'src', 'test', 'resources', 'web-meal-parity.json');
fs.writeFileSync(out, JSON.stringify({ today: TODAY, dishGroups: M.dishGroups(), finds: ['lemon', 'rice', 'Lemon  RICE', 'olives', 'yogurt', 'onion', 'Weißkohl', 'egg', 'dürüm', 'kohl', 'x', ''].map((q) => [q, M.findLeaveOut(q).map((x) => x[0])]),
  stuck: [[], ['onion'], ['curd', 'fruit', 'quark', 'eggs', 'tea', 'chana', 'roastchana'], ['oil', 'onion']].map((d) => { M.setBread('roti'); M.setDislikes(d); return [d, M.nothingLeft()]; }), plans, grocery, recipeCases }));
console.log(`web-meal-parity.json: ${plans.length} settings x ${weeks.length} weeks, ${grocery.length} x ${groWeeks.length} grocery weeks, ${recipeCases.map((r) => r.recipes.length).join('+')} recipes, ${(fs.statSync(out).size / 1024).toFixed(0)} KB`);
