#!/usr/bin/env node
/* Writes the content the native (Kotlin) app ships with, from the same data files the web app uses,
   so both apps show the same dishes, recipes and weekly plans. Run after changing mealplan.js or recipes.js:
     node tools/export-native.js
   Output: native/app/src/main/assets/content.json */
const fs = require('fs'), path = require('path');
global.window = {};
require('../mealplan.js'); require('../recipes.js');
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

const out = { sections: M.SECTIONS, ing, dishes, plans, pantryNote: M.PANTRY_NOTE };
const file = path.join(__dirname, '..', 'native', 'app', 'src', 'main', 'assets', 'content.json');
fs.mkdirSync(path.dirname(file), { recursive: true });
fs.writeFileSync(file, JSON.stringify(out));
console.log(`content.json: ${Object.keys(dishes).length} dishes, ${Object.keys(plans).length} weeks, ${(fs.statSync(file).size / 1024).toFixed(0)} KB`);
