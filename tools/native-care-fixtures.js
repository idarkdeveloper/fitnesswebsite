#!/usr/bin/env node
/* Writes what the web app itself does with care products (stock, dm list) and with the weather, for the native
   app's tests to compare against:
     node tools/native-care-fixtures.js
   It runs care.js, care-products.js and the real functions and actions cut out of app.js, not copies. The weather
   is read from the saved sample weather-sample.json: nothing goes to the network.
   Output: native/app/src/test/resources/web-care.json */
const fs = require('fs'), path = require('path'), vm = require('vm');
const root = path.join(__dirname, '..'), res = path.join(root, 'native/app/src/test/resources');
const APP = fs.readFileSync(path.join(root, 'app.js'), 'utf8');

/** The source of one top-level declaration of app.js. */
function grab(name) {
  const head = APP.match(new RegExp(`^(async )?function ${name}\\(.*$`, 'm'));
  const fn = head && (/\{.*\}\s*(\/\/.*)?$/.test(head[0]) ? [head[0]] : APP.slice(head.index).match(/^[\s\S]*?\n\}/));
  const line = APP.match(new RegExp(`^(?:const|let) ${name} = .*$`, 'm'));
  if (line && /;\s*(\/\/.*)?$/.test(line[0])) return line[0];
  if (line && /,\s*$/.test(line[0])) return APP.slice(line.index).match(/^[\s\S]*?\];/)[0];
  if (line) return APP.slice(line.index).match(/^[\s\S]*?\n[\]}]\)?;/)[0];
  if (fn) return fn[0];
  throw new Error('not found in app.js: ' + name);
}
/** One entry of app.js's ACTIONS table. */
function action(name) {
  const one = APP.match(new RegExp(`^  '${name}': .*\\},$`, 'm'));
  return one ? one[0] : APP.match(new RegExp(`^  '${name}': [\\s\\S]*?\\n  \\},$`, 'm'))[0];
}

const ctx = { window: {}, console, setTimeout: (f) => f(), Date };
vm.createContext(ctx);
for (const f of ['care.js', 'care-products.js']) vm.runInContext(fs.readFileSync(path.join(root, f), 'utf8'), ctx, { filename: f });
const names = ['pad', 'DAY_MS', 'dayKey', 'fromKey', 'addDays', 'keyAdd', 'nf', 'hk', 'hget', 'rtClock', 'careDone', 'careFull', 'careMask', 'careSet',
  'PRODUCTS', 'stockQty', 'usesLeft', 'isLow', 'useProducts', 'addProduct', 'dmList', 'WMO', 'wmoText', 'weather', 'weatherLoad', 'weatherAt', 'weatherNow', 'walkWeather'];
const actions = ['stock-adj', 'stock-refill', 'stock-empty', 'stock-remove', 'dm-toggle', 'dm-bought', 'dm-copy'];
const src = `const state = { hlog: {}, hprofile: {}, stock: {}, careshop: {} };
let toasts = [], copied = '';
const save = () => {}, rerender = () => {}, closeSheet = () => {}, stockSheet = () => {}, toast = (t) => toasts.push(t);
const careIds = () => ['off-am', 'teeth-am', 'off-hair', 'off-pm', 'teeth-night'];
const hset = (d, k, v) => { if (v == null) delete state.hlog[hk(d, k)]; else state.hlog[hk(d, k)] = v; };
const navigator = { clipboard: { writeText: async (t) => { copied = t; } } };
const localStorage = { getItem: () => null, setItem() {} };
const parseRoute = () => ({ name: '' }), sheetOpen = () => true, document = {};
let answer = null;
const fetch = async () => ({ ok: true, json: async () => answer });
const prayerCfg = () => state.hprofile.prayer;
`
  + names.map(grab).join('\n') + `\nconst ACTIONS = {\n${actions.map(action).join('\n')}\n};
this.web = { state, careSet, addProduct, dmList, stockQty, usesLeft, isLow, ACTIONS, weatherLoad, weatherNow, walkWeather, wmoText, rtClock,
  products: () => window.PF_PRODUCTS, toasts: () => toasts, clear: () => { toasts = []; }, copied: () => copied, answer: (a) => { answer = a; weather = null; } };`;
vm.runInContext(src, ctx, { filename: 'app.js (extracted)' });
const W = ctx.web;
const copy = (o) => JSON.parse(JSON.stringify(o));
const DAY = '2026-12-22';
const full = (id) => 2 ** ctx.window.PF_CARE.R[id].steps.length - 1;

async function main() {
  // ---- stock: one long run of the things you can do, with the state after each step ----
  const steps = [];
  const el = (k, d) => ({ dataset: { k, d } });
  async function step(op, ...args) {
    W.clear();
    if (op === 'add') W.addProduct(args[0]);
    else if (op === 'addAll') Object.keys(W.products()).forEach(W.addProduct);
    else if (op === 'tick') W.careSet(DAY, args[0], args[1] === 'full' ? full(args[0]) : args[1]);
    else if (op === 'custom') W.state.stock[args[0]] = copy(args[1]);
    else W.ACTIONS[op](el(args[0], args[1]));
    await W.ACTIONS['dm-copy']();
    const toasts = W.toasts().filter((t) => t.startsWith('Running low') || t.endsWith('full pack'));
    steps.push({ op, args, stock: copy(W.state.stock), careshop: copy(W.state.careshop), dm: W.dmList().map(({ k, low, manual }) => ({ k, low, manual })), copied: W.copied(), toasts });
  }
  await step('add', 'perl-strips');
  await step('add', 'niacinamide');
  await step('add', 'cotton-pads');
  await step('add', 'balea-men-wash');
  await step('tick', 'whiten', 'full');                       // 4 strips: 3 left
  await step('tick', 'whiten', 'full');                       // ticking a done routine again takes nothing
  await step('tick', 'whiten', 1);                            // one step unticked: the strip comes back
  for (let i = 0; i < 2; i++) { await step('tick', 'whiten', 'full'); await step('tick', 'whiten', 0); }
  await step('tick', 'off-am', 1);                            // a single step takes nothing
  await step('tick', 'off-am', 'full');
  await step('stock-adj', 'perl-strips', '-1');
  await step('stock-adj', 'perl-strips', '-1');
  await step('tick', 'whiten', 'full');                       // runs low: says so
  await step('tick', 'whiten', 0);
  await step('stock-adj', 'niacinamide', '-2');
  await step('stock-adj', 'niacinamide', '200');              // never more than three packs
  await step('stock-adj', 'niacinamide', '-200');             // never below nothing
  await step('tick', 'off-pm', 'full');
  await step('tick', 'off-pm', 0);
  await step('dm-toggle', 'cotton-pads');
  await step('dm-toggle', 'balea-men-wash');
  await step('dm-toggle', 'balea-men-wash');
  await step('stock-empty', 'balea-men-wash');
  await step('dm-bought', 'balea-men-wash');
  await step('dm-bought', 'cotton-pads');
  await step('stock-refill', 'perl-strips');
  await step('dm-toggle', 'mouthwash');                       // on the list, but not yours yet
  await step('dm-bought', 'mouthwash');
  await step('custom', 'c-x1', { pid: 'c-x1', name: 'Nivea Men Shaving Gel', brand: '', size: 200, unit: 'ml', perUse: 0, kind: 'skin', left: 20 });
  await step('stock-remove', 'cotton-pads');
  await step('addAll');
  for (const id of Object.keys(ctx.window.PF_CARE.R)) await step('tick', id, 'full');

  const qty = [0, 0.04, 0.05, 0.2, 0.25, 1, 1.5, 2.25, 9, 9.95, 9.99, 10, 10.5, 11.49, 74, 999.5, 1000, 2500.4].map((v) => [v, W.stockQty(v, 'ml')]);
  const low = [];
  for (const size of [1, 2, 4, 20, 75]) for (const perUse of [0, 0.1, 0.5, 1, 3]) for (const f of [0, 0.1, 0.149, 0.15, 0.5, 0.75, 1]) {
    const it = { size, perUse, left: Math.round(size * f * 100) / 100 };
    low.push({ ...it, uses: W.usesLeft(it), low: W.isLow(it) });
  }

  // ---- weather ----
  const sample = JSON.parse(fs.readFileSync(path.join(res, 'weather-sample.json'), 'utf8'));
  W.state.hprofile.prayer = { lat: 52.52, lon: 13.405 };
  W.answer(sample);
  await W.weatherLoad();
  const walks = [];
  for (const [i, t] of sample.hourly.time.entries()) {
    const [date, clock] = t.split('T'), min = Number(clock.slice(0, 2)) * 60 + 15;
    walks.push({ day: date, min, text: W.walkWeather(date, min) });
    if (i >= 24 && min < 240) walks.push({ day: DAY, min: min + 1440, text: W.walkWeather(DAY, min + 1440) });
  }
  walks.push({ day: '2026-12-30', min: 600, text: W.walkWeather('2026-12-30', 600) });
  const codes = Array.from({ length: 101 }, (_, i) => W.wmoText(i));
  fs.writeFileSync(path.join(res, 'web-care.json'), JSON.stringify({ day: DAY, steps, qty, low, now: W.weatherNow(), walks, codes }) + '\n');
  console.log(`web-care.json: ${steps.length} stock steps, ${walks.length} walk sentences`);
}
main();
