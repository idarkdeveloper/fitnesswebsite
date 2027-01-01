/* The first-time setup and the neutral start, in a real browser. Needs the site served locally:
     python3 -m http.server 8765 &   then   node tools/test-setup.js [url] [folder for pictures]  */
const { chromium } = require('playwright');
const BASE = process.argv[2] || 'http://localhost:8765/', SHOTS = process.argv[3];
let bad = 0;
const ok = (name, got, want = true) => { const good = JSON.stringify(got) === JSON.stringify(want); if (!good) bad++; console.log(`${good ? 'ok  ' : 'FAIL'} ${name}${good ? '' : `: got ${JSON.stringify(got)}, want ${JSON.stringify(want)}`}`); };

(async () => {
  const b = await chromium.launch();
  const errors = [];
  const open = async (seed, adapter) => {
    const ctx = await b.newContext({ viewport: { width: 390, height: 844 }, serviceWorkers: 'block' });
    const p = await ctx.newPage();
    p.on('pageerror', (e) => errors.push(e.message));
    await p.route('**/*.supabase.co/**', (r) => r.abort());
    if (seed) await p.addInitScript((s) => { if (!localStorage.getItem('pf2_state')) localStorage.setItem('pf2_state', JSON.stringify(s)); }, seed);
    if (adapter) await p.addInitScript(adapter);
    await p.goto(BASE); await p.waitForSelector('#view h1');
    await p.waitForSelector('#boot', { state: 'detached' });
    return p;
  };
  let n = 0;
  const shot = async (p, name) => { if (SHOTS) { await p.screenshot({ path: `${SHOTS}/${String(++n).padStart(2, '0')}-${name}.png`, fullPage: true }); } };
  const h1 = (p) => p.textContent('#view h1');
  const act = (p, a) => p.click(`[data-action="${a}"]`);
  const small = (p) => p.evaluate(() => [...document.querySelectorAll('.setup :is(button, .opt, .su-chip, .input, .check-row)')].filter((e) => e.getBoundingClientRect().height < 24).map((e) => e.textContent.trim().slice(0, 30)));

  // A new visitor: setup first, nothing filled in for somebody else.
  let p = await open();
  ok('new visitor starts at the welcome screen', await h1(p), 'Welcome to Mizan');
  ok('no menu during setup', await p.isVisible('.tabbar'), false);
  ok('nobody else\'s settings', await p.evaluate(() => [Object.keys(state.hprofile), Object.keys(state.life), state.routineId]), [[], [], 'foundation']);
  await shot(p, 'welcome');
  await act(p, 'setup-next'); ok('goal', await h1(p), 'What brings you here?');
  await act(p, 'setup-next'); ok('goal needs an answer', await h1(p), 'What brings you here?');
  const goals = () => p.$$eval('input[name="suGoal"]:checked', (l) => l.map((e) => e.value));
  await p.check('input[value="lose"]'); await p.check('input[value="habits"]'); ok('several goals', await goals(), ['lose', 'habits']);
  await p.check('input[value="track"]'); ok('"just keep track" stands alone', await goals(), ['track']);
  await p.check('input[value="strong"]'); ok('and gives way to another', await goals(), ['strong']);
  await p.check('input[value="lose"]'); await shot(p, 'goal'); await act(p, 'setup-next');
  ok('about', await h1(p), 'About you');
  ok('the heading has the focus', await p.evaluate(() => document.activeElement.tagName), 'H1');
  await p.fill('#suName', 'Sam'); await p.selectOption('#suSex', 'male'); await p.fill('#suAge', '30'); await p.fill('#suHeight', '180'); await p.fill('#suWeight', '95');
  await p.fill('#suGoalKg', '50'); await act(p, 'setup-next');
  ok('an unhealthy goal is refused', [await h1(p), await p.textContent('#toast')].join(' | ').includes('choose a goal of 60 kg or more'));
  await p.fill('#suGoalKg', '80'); await shot(p, 'about'); await act(p, 'setup-next');
  ok('training', await h1(p), 'Training');
  await p.check('input[name="suLevel"][value="some"]'); await p.check('input[name="suGear"][value="db"]');
  for (const d of [2, 4]) await p.uncheck(`input[name="suDay"][value="${d}"]`); await p.check('input[name="suDay"][value="3"]');
  await shot(p, 'training'); await act(p, 'setup-next');
  ok('food', await h1(p), 'Food');
  await p.check('input[name="suDiet"][value="veg"]'); await p.check('input[name="suAvoid"][value="okra"]'); await shot(p, 'food'); await act(p, 'setup-next');
  ok('day', await h1(p), 'Your day');
  await p.fill('#suWake', '06:30'); await p.check('#suPray'); await shot(p, 'day'); await act(p, 'setup-next');
  ok('plan', await h1(p), 'Your plan');
  // 10·95 + 6.25·180 − 5·30 + 5 = 1930; ×1.375 = 2653.75; −0.5·7700/7 = 550 → 2100
  ok('targets are worked out', await p.$$eval('.su-sum b', (l) => l.map((e) => e.textContent)), ['2,100', '128 g']);
  ok('routine and days', await p.evaluate(() => document.querySelector('.setup').textContent.includes('Dumbbell Full Body on Mon, Wed, Fri')));
  ok('nothing too small to tap', await small(p), []);
  await p.fill('#suSteps', '7000'); await shot(p, 'plan');
  await act(p, 'setup-back'); ok('back keeps the answers', await p.inputValue('#suWake'), '06:30'); await act(p, 'setup-next'); await p.fill('#suSteps', '7000');
  await act(p, 'setup-done');
  await p.waitForSelector('dialog.sheet[open]');
  ok('prayer times ask for the city', await p.evaluate(() => document.querySelector('dialog.sheet').textContent.includes('Choose where you are.')));
  await p.evaluate(() => closeSheet()); await p.waitForTimeout(400);
  ok('Today opens', await p.evaluate(() => [parseRoute().name, location.hash]), ['today', '#/today']);
  await shot(p, 'today');
  ok('answers are saved', await p.evaluate(() => { const h = state.hprofile; return [state.profile.name, h.goalWeight, h.stepGoal, h.wake, h.bread, state.routineId, state.trainingDays, h.dislikes.split(',').includes('okra') && h.dislikes.split(',').includes('eggs')]; }), ['Sam', 80, 7000, '06:30', 'roti', 'dumbbell-full', [1, 5, 3].sort(), true]);
  ok('no meat, fish or eggs in two months of plans', await p.evaluate(() => {
    const M = window.PF_MEALS, no = new Set([...window.PF_SETUP.DIETS.veg[2], 'okra']), hits = new Set();
    for (let w = 0; w < 9; w++) for (const day of M.weekPlan(keyAdd('2027-01-04', w * 7))) for (const [, items] of day) for (const [id] of items) for (const i of Object.keys((M.DISH[id] || [])[4] || {})) if (no.has(i)) hits.add(`${id}:${i}`);
    return [...hits];
  }), []);
  ok('no plan card without a plan', await p.isVisible('.goal-sum'), false);
  ok('the answers are not changes that beat an account', await p.evaluate(() => Object.keys(JSON.parse(localStorage.pf2_sync).meta.stamps)), []);
  ok('no account offer yet', await p.isVisible('#offerH'), false);
  await p.evaluate(() => { state.meals.push({ id: 'm1', day: todayKey(), at: new Date().toISOString(), name: 'Lunch: rice', kcal: 400 }); save(); rerender(); });
  ok('after the first meal it offers an account', await p.isVisible('#offerH'));
  await shot(p, 'offer');
  await act(p, 'offer-no'); ok('"Not now" ends it', await p.isVisible('#offerH'), false);
  await p.reload(); await p.waitForSelector('#view h1');
  ok('the setup does not come back', await p.evaluate(() => parseRoute().name), 'today');
  await p.evaluate(() => { ACTIONS.reset(); }); await p.click('[data-action="confirm-ok"]'); await p.waitForTimeout(400);
  ok('after a reset it starts again', await h1(p), 'Welcome to Mizan');

  // Skipping everything gives a working app.
  p = await open();
  await act(p, 'setup-next'); for (let i = 0; i < 5; i++) await act(p, 'setup-skip');
  await act(p, 'setup-done'); ok('everything skipped: Today opens', await p.evaluate(() => [parseRoute().name, state.routineId, state.trainingDays, targets(todayKey())]), ['today', 'foundation', [1, 2, 4, 5], null]);

  // A device that was used before never sees it, and a plan in the account's data is shown.
  const old = { v: 1, progOrder: 2, gardenDefault: true, hprofile: { goalWeight: 80, stepGoal: 5000 }, life: { goalplan: {
    start: '2020-01-06', weeks: 1000, startKg: 90, goalKg: 80, recovery: 3, targets: Array.from({ length: 1000 }, (_, i) => 90 - i / 100), trainingDays: [2, 4, 6], by: 'by spring', later: 'later on', food: 'Eat well.',
    phases: [{ name: 'Base', from: 1, to: 1000, steps: 6500, strength: '3 sessions.', cardio: ['Sunday: walk, 45 min.'], focus: 'Walk <b>more</b>.' }] } } };
  p = await open(old);
  ok('an existing user goes straight to Today', await p.evaluate(() => [parseRoute().name, state.setupDone]), ['today', true]);
  ok('the plan card shows the private plan', await p.evaluate(() => /Week \d+ of 1000 · Base/.test(document.querySelector('.goal-sum').textContent) && document.querySelector('.goal-sum').textContent.includes('6,500 steps a day · strength Tue, Thu, Sat · Sun walk, 45 min')));
  ok('the phase sets the step goal', await p.evaluate(() => state.hprofile.stepGoal), 6500);
  await act(p, 'goal-plan'); ok('the plan sheet opens, texts are escaped', await p.evaluate(() => { const t = document.querySelector('dialog.sheet').textContent; return t.includes('by spring') && t.includes('Walk <b>more</b>.') && t.includes('Eat well.'); }));

  ok('no script errors', errors, []);
  await b.close();
  console.log(bad ? `${bad} failed` : 'All setup checks passed');
  process.exit(bad ? 1 : 0);
})().catch((e) => { console.error(e); process.exit(1); });
