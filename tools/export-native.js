#!/usr/bin/env node
/* Writes the content the native (Kotlin) app ships with, from the same data files the web app uses,
   so both apps show the same dishes and recipes and generate the same weekly plans. Run after changing mealplan.js or recipes.js:
     node tools/export-native.js
   Output: native/app/src/main/assets/content.json */
const fs = require('fs'), path = require('path');
global.window = {};
require('../mealplan.js'); require('../recipes.js');
require('../data.js'); for (const f of ['dumbbells.js', 'moves.js']) { try { require('../' + f); } catch { /* optional */ } }
const M = window.PF_MEALS, R = window.PF_RECIPES;
// Constants that live inside app.js are read out of it, so there is one source of truth.
const APP = fs.readFileSync(path.join(__dirname, '..', 'app.js'), 'utf8');
const fromApp = (re) => eval('(' + APP.match(re)[1] + ')');
// Week plans are not exported: MealPlan.kt generates them on the phone from your settings, with the same rules as
// weekPlan. What it needs is exported here; the constants mealplan.js keeps to itself are read out of its source.
const PLAN = fs.readFileSync(path.join(__dirname, '..', 'mealplan.js'), 'utf8');
const fromPlan = (name, re) => eval('(' + (PLAN.match(re || new RegExp(`const ${name} = ([\\[{][\\s\\S]*?\\n  [\\]}]);`)) || [])[1] + ')');
const planValue = (name) => fromPlan(name, new RegExp(`\\b${name} = ('[^']*'|\\{[^}]*\\}|\\[[^\\]]*\\]|\\d+)`));
const gen = {
  pools: Object.entries(M.POOLS), season: fromPlan('SEASON'), nutRows: Object.fromEntries(Object.keys(M.DISH).filter((id) => M.NUT[id]).map((id) => [id, M.NUT[id]])),
  from: ['V2_FROM', 'V3_FROM', 'V4_FROM', 'V5_FROM'].map(planValue), max: ['MAX_V1', 'MAX_V2', 'MAX_V3'].map(planValue),
  winter: planValue('WINTER'), sat: planValue('SAT'), nihari: fromPlan('NIHARI', /NIHARI = (\{.*\});/),
  groups: Object.entries(M.GROUPS), swap: M.SWAP, role: fromPlan('ROLE'), leaveOut: M.leaveOutList(),
};

const dishes = {};
for (const [id, [name, serving, kcal, protein, ing]] of Object.entries(M.DISH)) {
  const r = R[id];
  dishes[id] = { name, serving, kcal, protein, ing: ing || {}, ...(M.dishNut(id) ? { nut: M.dishNut(id) } : {}),
    ...(r ? { time: r.t, spices: r.sp || '', steps: r.steps || [], tip: r.tip || '', ...(r.cut ? { cut: r.cut } : {}) } : {}) };
}
const ing = {};
for (const [id, [name, section, unit, pack]] of Object.entries(M.ING)) ing[id] = { name, section, unit, ...(pack ? { pack } : {}) };

// Exercises: every ladder with its steps, and the routines (taken from app.js, where they are defined).
const pick = (o, keys) => Object.fromEntries(keys.filter((k) => o[k] != null).map((k) => [k, o[k]]));
const categories = window.PF_DATA.categories.map((c) => ({ ...pick(c, ['id', 'name', 'blurb']),
  progressions: c.progressions.map((p) => pick(p, ['id', 'name', 'type', 'perSide', 'weight', 'overview', 'primary', 'secondary', 'levels', 'steps', 'cues', 'harder', 'easier'])) }));
const routines = fromApp(/const ROUTINES = (\[[\s\S]*?\n\]);/)
  .map((r) => ({ ...r, sessions: r.sessions.map((s) => s.filter((id) => categories.some((c) => c.id === id))) }));

// Care routines (skin, teeth, hair, home), with the products each one uses.
require('../care.js'); require('../care-products.js');
const careKind = eval(APP.match(/const CARE_KIND = (.*);$/m)[1]);   // the kind the day timeline goes by
const care = {};
for (const [id, r] of Object.entries(window.PF_CARE.R)) {
  care[id] = { at: r.at, when: r.when || '', title: r.title, sub: r.sub || '', kind: window.PF_CARE.kindOf(id), timelineKind: careKind(id), steps: r.steps,
    note: r.note || '', uses: window.PF_PRODUCT_USES[id] || [] };
}

// Prayer times: the calculation methods, the cities for a quick pick and the names (the maths is ported to Prayer.kt).
require('../prayer.js');
const P = window.PF_PRAYER;
const prayer = { methods: Object.entries(P.METHODS).map(([id, m]) => ({ id, ...m })), cities: P.CITIES, names: Object.entries(P.NAMES) };

// Where the account lives (both values are public by design, see sync-config.js).
require('../sync-config.js');
const sync = { url: window.PF_SYNC_CONFIG.url, key: window.PF_SYNC_CONFIG.anonKey };

// The 14-week plan (weekly weight targets, phases with their step goals).
require('../goalplan.js');
const G = window.PF_GOALPLAN;
const goalPlan = { start: G.START, weeks: G.WEEKS, startKg: G.START_KG, goalKg: G.GOAL_KG, recovery: G.RECOVERY, phases: G.PHASES,
  targets: Array.from({ length: G.WEEKS }, (_, i) => G.targetKg(i + 1)), routineId: 'dumbbell-full', trainingDays: [2, 4, 6] };

const cook = window.PF_COOK || {};   // "until cooked through, 8-10 minutes" per ingredient, for {cook:x} in recipe steps

const shifts = fromApp(/const SHIFTS = (\{[\s\S]*?\n\});/);
// Recipe wording: how to cut each ingredient and the friendly names used inside the method.
const cut = window.PF_CUT || {}, recipeNames = fromApp(/const RECIPE_NAMES = (\{.*\});/);
// Dishes that cook the same way with a different protein, and which ingredients keep well enough to carry over.
const recipeStyles = fromApp(/const RECIPE_STYLES = (\[[\s\S]*?\n\]);/);
const keep = { sections: fromApp(/const KEEP_SECTIONS = (\[.*\]);/), items: fromApp(/const KEEP_ITEMS = (\[.*\]);/), weeks: fromApp(/const CARRY_WEEKS = (\d+);/) };
// Food log: the starter "My foods" (as seedQuickFoods saves them), the body profile choices and the halal word lists.
const quickFoods = [...M.QUICK, ...M.QUICK_DE, ...M.QUICK_DRINKS, ...M.QUICK_OUT]
  .map(([id, name, kcal, protein]) => [id, { name, kcal, ...(protein ? { protein } : {}), ...(M.nutFrom(kcal, protein, M.NUT[id]) || {}) }]);
const activity = fromApp(/const ACTIVITY = (\[[\s\S]*?\n\]);/), rates = fromApp(/const RATES = (\[.*\]);/);
const halal = { haram: fromApp(/const HARAM = (\[[\s\S]*?\n\]);/).map(([re, w]) => [re.source, w]),
  doubt: fromApp(/const HALAL_DOUBT = (\[[\s\S]*?\n\]);/).map(([re, w, veg]) => [re.source, w, veg]) };

// The workout: warm-up moves, the Progress challenges and streak badges (all defined in app.js), and the tutorial videos.
const appJs = fs.readFileSync(path.join(__dirname, '..', 'app.js'), 'utf8');
const literal = (name, close) => eval('(' + appJs.match(new RegExp(`const ${name} = ([\\[{][\\s\\S]*?\\n[\\]}]);`))[1] + ')');
const warmups = Object.fromEntries(Object.entries(literal('WARMUPS')).map(([id, [name, how, seconds, reps, perSide]]) => [id, { name, how, seconds, reps, perSide }]));
const warmupFor = literal('WARMUP_FOR'), challenges = literal('LADDERS'), streakBadges = literal('STREAK_BADGES');
// Daily log: body composition and tape fields (hlog names, units, limits) and the hints, as app.js defines them.
const objectOf = (name) => eval('(' + appJs.match(new RegExp(`const ${name} = (\\{[\\s\\S]*?\\});`))[1] + ')');
const body = { comp: literal('COMP'), compMore: literal('COMP_MORE'), measures: literal('MEASURES'),
  labels: objectOf('MB_LABEL'), left: fromApp(/const MB_LEFT = (\[.*\]);/), right: fromApp(/const MB_RIGHT = (\[.*\]);/), band: objectOf('MB_BAND'), figure: appJs.match(/const BODY_SVG = [\s\S]*?<path d="([^"]+)"/)[1], hints: objectOf('MB_HINT'), start: objectOf('MB_START'), short: objectOf('MEASURE_SHORT') };

// Help & FAQ and Privacy & terms, with the few sentences that are about the website reworded for the app (fails loudly if app.js changes them).
const reword = (text, from, to) => { if (!text.includes(from)) throw new Error(`export-native: help text changed, no longer has "${from}"`); return text.replace(from, to); };
const faq = literal('FAQ').map(([q, a]) => [q, q === 'Where is my data stored?' ? reword(a, 'Only in this browser (localStorage). Use Export Data', 'Only on this phone, unless you sign in and switch syncing on. Use Export data') : a]);
let privacy = [...appJs.match(/function privacySheet\(\) \{[\s\S]*?\n\}/)[0].matchAll(/<p><strong>(.*?)<\/strong> (.*?)<\/p>/g)].map((m) => [m[1].replace(/\.$/, ''), m[2]]);
const rules = { Privacy: [["in your browser's local storage", 'on this phone'], ['Clearing your browser data', "Clearing the app's storage"]],
  'Cloud sync (optional)': [['Your email field, reminders and anything else on this device are never uploaded.', 'This app uploads your changes only while syncing is switched on. The email field on your profile is never uploaded.'],
    ['Delete cloud data removes them all.', 'Delete cloud data, on the Mizan website, removes it.']] };
privacy = privacy.map(([t, a]) => [t, (rules[t] || []).reduce((x, [from, to]) => reword(x, from, to), a)]);
privacy.splice(2, 0, ['Health Connect', 'Only if you connect it, this app reads your steps, sleep and weight from Health Connect and puts them in your daily log. It never writes to Health Connect.']);
const help = { faq, privacy };

require('../videos.js');
const videos = window.PF_VIDEOS || {}, clips = window.PF_CLIPS || {};
// Focus routines: the body parts and the exercises each one draws from (the builder itself is ported to Training.kt).
const focusParts = literal('FOCUS_PARTS'), focusPool = literal('FOCUS_POOL');

// The stick figure and colour of each exercise (CAT_HUE, POSES in app.js): shown while its photo loads, and as its dot in Progress.
const artOf = new Function(`${[...appJs.matchAll(/^(?:const (?:CAT_HUE|POSES) = \{|Object\.assign\(POSES, \{)[\s\S]*?^\}\)?;/gm)].map((m) => m[0]).join('\n')}\nreturn (id) => ({ hue: CAT_HUE[id], ...POSES[id] });`)();
const art = Object.fromEntries(categories.map((c) => {
  const a = artOf(c.id);
  if (!Number.isFinite(a.hue) || !a.head || !a.lines) throw new Error(`export-native: no figure or colour for ${c.id}`);
  return [c.id, a];
}));

const out = { art, body, help, prayer, shifts, cut, recipeNames, recipeStyles, keep, gen, quickFoods, activity, rates, halal, warmups, warmupFor, challenges, streakBadges, videos, clips, focusParts, focusPool, sync, goalPlan, cook, care, products: window.PF_PRODUCTS, sections: M.SECTIONS, ing, dishes, pantryNote: M.PANTRY_NOTE, categories, routines };
const file = path.join(__dirname, '..', 'native', 'app', 'src', 'main', 'assets', 'content.json');
fs.mkdirSync(path.dirname(file), { recursive: true });
fs.writeFileSync(file, JSON.stringify(out));
console.log(`content.json: ${categories.length} exercise ladders, ${routines.length} routines, ${Object.keys(dishes).length} dishes, ${(fs.statSync(file).size / 1024).toFixed(0)} KB`);
