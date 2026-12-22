#!/usr/bin/env node
/* Writes the content the native (Kotlin) app ships with, from the same data files the web app uses,
   so both apps show the same dishes, recipes and weekly plans. Run after changing mealplan.js or recipes.js:
     node tools/export-native.js
   Output: native/app/src/main/assets/content.json */
const fs = require('fs'), path = require('path');
global.window = {};
require('../mealplan.js'); require('../recipes.js');
require('../data.js'); for (const f of ['dumbbells.js', 'moves.js']) { try { require('../' + f); } catch { /* optional */ } }
const M = window.PF_MEALS, R = window.PF_RECIPES;

const pad = (n) => String(n).padStart(2, '0');
const key = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
// Week plans for every Monday from 8 weeks ago to two years ahead (the generator is seeded by the Monday).
const monday = new Date(); monday.setHours(12, 0, 0, 0); monday.setDate(monday.getDate() - ((monday.getDay() + 6) % 7) - 56);
const plans = {};
for (let i = 0; i < 114; i++) { const k = key(monday); plans[k] = M.weekPlan(k); monday.setDate(monday.getDate() + 7); }

const dishes = {};
for (const [id, [name, serving, kcal, protein, ing]] of Object.entries(M.DISH)) {
  const r = R[id];
  dishes[id] = { name, serving, kcal, protein, ing: ing || {}, ...(r ? { time: r.t, spices: r.sp || '', steps: r.steps || [], tip: r.tip || '' } : {}) };
}
const ing = {};
for (const [id, [name, section, unit]] of Object.entries(M.ING)) ing[id] = { name, section, unit };

// Exercises: every ladder with its steps, and the routines (taken from app.js, where they are defined).
const pick = (o, keys) => Object.fromEntries(keys.filter((k) => o[k] != null).map((k) => [k, o[k]]));
const categories = window.PF_DATA.categories.map((c) => ({ ...pick(c, ['id', 'name', 'blurb']),
  progressions: c.progressions.map((p) => pick(p, ['id', 'name', 'type', 'perSide', 'weight', 'overview', 'primary', 'secondary', 'levels', 'steps', 'cues', 'harder', 'easier'])) }));
const routines = eval(fs.readFileSync(path.join(__dirname, '..', 'app.js'), 'utf8').match(/const ROUTINES = (\[[\s\S]*?\n\]);/)[1])
  .map((r) => ({ ...r, sessions: r.sessions.map((s) => s.filter((id) => categories.some((c) => c.id === id))) }));

// Care routines (skin, teeth, hair, home), with the products each one uses.
require('../care.js'); require('../care-products.js');
const care = {};
for (const [id, r] of Object.entries(window.PF_CARE.R)) {
  care[id] = { at: r.at, title: r.title, sub: r.sub || '', kind: window.PF_CARE.kindOf(id), steps: r.steps,
    products: (window.PF_PRODUCT_USES[id] || []).map((k) => (window.PF_PRODUCTS[k] || {}).name).filter(Boolean) };
}

// Where the account lives (both values are public by design, see sync-config.js).
require('../sync-config.js');
const sync = { url: window.PF_SYNC_CONFIG.url, key: window.PF_SYNC_CONFIG.anonKey };

// The 14-week plan (weekly weight targets, phases with their step goals).
require('../goalplan.js');
const G = window.PF_GOALPLAN;
const goalPlan = { start: G.START, weeks: G.WEEKS, startKg: G.START_KG, goalKg: G.GOAL_KG, recovery: G.RECOVERY, phases: G.PHASES,
  targets: Array.from({ length: G.WEEKS }, (_, i) => G.targetKg(i + 1)), routineId: 'dumbbell-full', trainingDays: [2, 4, 6] };

const cook = window.PF_COOK || {};   // "until cooked through, 8-10 minutes" per ingredient, for {cook:x} in recipe steps

// The workout: warm-up moves, the Progress challenges and streak badges (all defined in app.js), and the tutorial videos.
const appJs = fs.readFileSync(path.join(__dirname, '..', 'app.js'), 'utf8');
const literal = (name, close) => eval('(' + appJs.match(new RegExp(`const ${name} = ([\\[{][\\s\\S]*?\\n[\\]}]);`))[1] + ')');
const warmups = Object.fromEntries(Object.entries(literal('WARMUPS')).map(([id, [name, how, seconds, reps, perSide]]) => [id, { name, how, seconds, reps, perSide }]));
const warmupFor = literal('WARMUP_FOR'), challenges = literal('LADDERS'), streakBadges = literal('STREAK_BADGES');
require('../videos.js');
const videos = window.PF_VIDEOS || {};

const out = { warmups, warmupFor, challenges, streakBadges, videos, sync, goalPlan, cook, care, sections: M.SECTIONS, ing, dishes, plans, pantryNote: M.PANTRY_NOTE, categories, routines };
const file = path.join(__dirname, '..', 'native', 'app', 'src', 'main', 'assets', 'content.json');
fs.mkdirSync(path.dirname(file), { recursive: true });
fs.writeFileSync(file, JSON.stringify(out));
console.log(`content.json: ${categories.length} exercise ladders, ${routines.length} routines, ${Object.keys(dishes).length} dishes, ${Object.keys(plans).length} weeks, ${(fs.statSync(file).size / 1024).toFixed(0)} KB`);
