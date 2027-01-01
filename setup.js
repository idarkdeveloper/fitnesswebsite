/* Mizan first-time setup: seven short screens a new device sees once. Every screen after the first can be skipped, and
   everything asked here can be changed later (Profile, Routine, Meal).
   Classic script, loaded before app.js: it uses app.js's helpers (state, save, esc, icon, toast …) when it is called. */
window.PF_SETUP = (function () {
  'use strict';
  const MEAT = ['chicken', 'chickenthigh', 'turkey', 'lambfeet'], FISH = ['fish', 'salmon', 'tuna'];
  const DIETS = {
    all: ['Everything', 'Chicken, turkey, lamb and fish (halal), eggs, vegetables and lentils', []],
    fish: ['Fish, but no meat', 'With eggs, paneer and lentils', MEAT],
    egg: ['Vegetarian with eggs', 'No meat or fish', [...MEAT, ...FISH]],
    veg: ['Vegetarian without eggs', 'No meat, fish or eggs', [...MEAT, ...FISH, 'eggs']],
  };
  const AVOID = [['peanuts', 'Peanuts'], ['mushrooms', 'Mushrooms'], ['aubergine', 'Aubergine'], ['okra', 'Okra'], ['spinach', 'Spinach'], ['cabbage', 'White cabbage'], ['paneer', 'Paneer'], ['tea', 'Tea and chai']];
  const GOALS = [['lose', 'Lose weight', 'A calorie target and a safe weekly pace'], ['strong', 'Get stronger', 'Training days that build up level by level'], ['habits', 'Build daily habits', 'Steps, water, sleep and a daily routine'], ['track', 'Just keep track', 'Log what you like, when you like']];
  const LEVELS = [['new', 'New to training', ''], ['some', 'I train now and then', ''], ['fit', 'I train every week', '']];
  const GEAR = [['bw', 'No equipment', 'Bodyweight; some exercises use a pullup bar'], ['db', 'Dumbbells and a bench', '']];
  const STEPS = ['welcome', 'goal', 'about', 'training', 'food', 'day', 'plan'];
  let at = 0;
  const pick = { goals: [], level: 'new', gear: 'bw', diet: 'all', shift: 'none', pray: false };   // answers that are not kept as they are

  /** Only a device that has never been set up and is not signed in sees this. */
  const needed = () => !state.setupDone && !(window.PFSync && window.PFSync.signedIn());

  /** Which routine fits the answers (ids from ROUTINES in app.js). */
  function routineFor(gear, level, days) {
    if (gear === 'db') return level === 'new' ? 'dumbbell-gentle' : days >= 4 ? 'dumbbell-ul' : 'dumbbell-full';
    return level === 'fit' ? 'strength-pro' : level === 'some' ? 'push-pull-legs' : 'foundation';
  }
  /** The lightest goal weight that is still in the healthy range for this height (BMI 18.5). */
  const lightest = (cm) => Math.ceil(18.5 * (cm / 100) ** 2);

  /* ---------- the screens ---------- */
  const radios = (name, legend, list, cur) => choices('radio', name, legend, list, [cur]);
  const checks = (name, legend, list, on) => choices('checkbox', name, legend, list, on);
  const choices = (type, name, legend, list, on) => `<fieldset class="su-set"><legend>${legend}</legend><div class="opt-list">${list.map(([v, t, s]) => `
    <label class="opt su-opt"><input type="${type}" name="${name}" value="${v}" ${on.includes(v) ? 'checked' : ''} /><span><span class="t">${esc(t)}</span>${s ? `<span class="s d-block">${esc(s)}</span>` : ''}</span></label>`).join('')}</div></fieldset>`;
  const chips = (name, legend, list, on) => `<fieldset class="su-set"><legend>${legend}</legend><div class="su-chips">${list.map(([v, t]) => `
    <label class="chip su-chip"><input type="checkbox" name="${name}" value="${v}" ${on(v) ? 'checked' : ''} />${esc(t)}</label>`).join('')}</div></fieldset>`;
  const num = (id, label, v, min, max, step = 1) => `<div class="field"><label for="${id}">${label}</label><input class="input" id="${id}" type="number" inputmode="${step < 1 ? 'decimal' : 'numeric'}" min="${min}" max="${max}" step="${step}" value="${v ?? ''}" /></div>`;
  const select = (id, label, list, cur) => `<div class="field"><label for="${id}">${label}</label><select class="select input" id="${id}">${list.map(([v, t]) => `<option value="${v}" ${String(cur) === String(v) ? 'selected' : ''}>${esc(t)}</option>`).join('')}</select></div>`;

  const SCREENS = {
    welcome: () => `
      <img class="su-mark" src="icons/icon.svg" alt="" width="72" height="72" />
      <h1 class="h1" tabindex="-1">Welcome to Mizan</h1>
      <p class="muted">Training, food, prayer and your day, in one place. Setting it up takes about a minute.</p>
      <p class="muted">What you enter stays on this device unless you sign in.</p>
      <button class="btn block lg mt-6" data-action="setup-next">Start</button>
      <button class="btn ghost block mt-3" data-action="sync-signin">I already have an account</button>
      <button class="link-btn small mt-4" data-action="privacy">Privacy &amp; terms</button>`,
    goal: () => `<h1 class="h1" tabindex="-1">What brings you here?</h1>
      ${checks('suGoal', 'Pick all that fit', GOALS, pick.goals)}`,
    about: () => {
      const p = hp();
      return `<h1 class="h1" tabindex="-1">About you</h1>
      <p class="muted">Used only to work out your calorie and protein target.</p>
      <div class="field"><label for="suName">Name (optional)</label><input class="input" id="suName" autocomplete="given-name" maxlength="40" value="${esc(state.profile.name)}" /></div>
      <div class="grid2">
        ${select('suSex', 'Sex (for the formula)', [['', 'Choose'], ['male', 'Male'], ['female', 'Female']], p.sex || '')}
        ${num('suAge', 'Age', p.age, 14, 100)}
        ${num('suHeight', 'Height (cm)', p.height, 100, 250)}
        ${num('suWeight', 'Weight (kg)', latestOn('weight', todayKey())?.v, 30, 300, 0.1)}
      </div>
      ${pick.goals.includes('lose') ? num('suGoalKg', 'Goal weight (kg)', p.goalWeight, 30, 300, 0.1) : ''}
      ${select('suAct', 'Activity outside workouts', ACTIVITY, p.activity ?? 1.375)}`;
    },
    training: () => `<h1 class="h1" tabindex="-1">Training</h1>
      ${radios('suLevel', 'How much do you train now?', LEVELS, pick.level)}
      ${radios('suGear', 'What do you have at home?', GEAR, pick.gear)}
      ${chips('suDay', 'Which days suit you?', [1, 2, 3, 4, 5, 6, 0].map((d) => [String(d), WEEKDAY_SHORT[d]]), (v) => state.trainingDays.includes(Number(v)))}`,
    food: () => `<h1 class="h1" tabindex="-1">Food</h1>
      <p class="muted">The meal plan is home-cooked Indian and everyday European dishes, all halal.</p>
      ${radios('suDiet', 'What do you eat?', Object.entries(DIETS).map(([k, [t, s]]) => [k, t, s]), pick.diet)}
      ${radios('suBread', 'Bread with meals', [['roti', 'Home-made roti', ''], ['durum', 'Shop-bought dürüm', '']], hp().bread || 'roti')}
      ${chips('suAvoid', 'Leave out of the meal plan', AVOID, (v) => dislikes().includes(v))}
      <p class="muted small">You can leave out any other food or dish later, in Meal. If you have an allergy, always check the recipe and the label yourself.</p>`,
    day: () => {
      const p = hp();
      return `<h1 class="h1" tabindex="-1">Your day</h1>
      <p class="muted">Your routine is built around these times.</p>
      <div class="grid2"><div class="field"><label for="suWake">Wake up</label><input class="input" id="suWake" type="time" value="${esc(p.wake || '07:00')}" /></div>
        <div class="field"><label for="suSleep">Sleep</label><input class="input" id="suSleep" type="time" value="${esc(p.sleepAt || '22:00')}" /></div></div>
      ${radios('suShift', 'Do you work shifts?', [['none', 'No', ''], ['morning', 'Yes, early shift this week', `${SHIFTS.morning.hours}, the late shift next week`], ['evening', 'Yes, late shift this week', `${SHIFTS.evening.hours}, the early shift next week`]], pick.shift)}
      <label class="check-row mt-4"><input type="checkbox" id="suPray" ${pick.pray ? 'checked' : ''} /> <span><b>Show prayer times</b><span class="d-block small muted">You choose your city at the end.</span></span></label>`;
    },
    plan: () => {
      const T = targets(todayKey()), p = hp();
      const days = [1, 2, 3, 4, 5, 6, 0].filter((d) => state.trainingDays.includes(d)).map((d) => WEEKDAY_SHORT[d]).join(', ');
      return `<h1 class="h1" tabindex="-1">Your plan</h1>
      ${T ? `<div class="su-sum"><div><b>${nf(T.kcal)}</b><span>kcal a day</span></div><div><b>${T.protein} g</b><span>protein a day</span></div></div>
        <p class="muted small">${T.losing ? `Aims to lose about ${T.rate} kg a week.` : 'Enough to hold your weight.'} It follows your weight as you log it.</p>`
        : '<p class="muted">Without your age, height and weight there is no calorie target yet. You can add them later in Profile.</p>'}
      <p><b>Training:</b> ${esc(routine().name)} on ${days}.</p>
      ${T && T.losing ? select('suRate', 'How fast to lose', RATES, p.rate ?? 0.5) : ''}
      <div class="grid3">
        ${num('suSteps', 'Steps a day', p.stepGoal ?? HDEF.stepGoal, 1000, 50000, 500)}
        ${num('suSleepH', 'Sleep (h)', (p.sleepGoal ?? HDEF.sleepGoal) / 60, 4, 12, 0.5)}
        ${num('suWater', 'Water (L)', (p.waterGoal ?? HDEF.waterGoal) / 1000, 0.5, 6, 0.25)}
      </div>`;
    },
  };

  function view() {
    const id = STEPS[at];
    if (id === 'welcome') return `<div class="setup su-welcome">${SCREENS.welcome()}</div>`;
    const last = at === STEPS.length - 1;
    return `<div class="setup">
      <div class="su-top"><button class="icon-btn round bare" data-action="setup-back" aria-label="Back">${icon('chevL')}</button>
        <span class="small muted">Step ${at} of ${STEPS.length - 1}</span>
        ${last ? '<span class="su-gap"></span>' : '<button class="link-btn" data-action="setup-skip">Skip</button>'}</div>
      <div class="progress thin" aria-hidden="true"><span style="width:${(at / (STEPS.length - 1)) * 100}%"></span></div>
      ${SCREENS[id]()}
      <button class="btn block lg mt-6" data-action="${last ? 'setup-done' : 'setup-next'}">${last ? 'Open Today' : 'Next'}</button>
    </div>`;
  }

  /* ---------- keeping the answers ---------- */
  const val = (sel) => $(sel)?.value ?? '';
  const chosen = (name) => $(`input[name="${name}"]:checked`)?.value;
  const ticked = (name) => $$(`input[name="${name}"]:checked`).map((e) => e.value);

  /** Save one screen. Returns a message when something has to be corrected first. */
  const KEEP = {
    goal: () => { pick.goals = ticked('suGoal'); return pick.goals.length ? '' : 'Pick at least one, or skip this step'; },
    about: () => {
      const p = state.hprofile, sex = val('#suSex'), age = parseNum(val('#suAge')), h = parseNum(val('#suHeight')), w = parseNum(val('#suWeight')), goal = parseNum(val('#suGoalKg'));
      if (!sex || !age || !h || !w) return 'Fill in sex, age, height and weight, or skip this step';
      if (age < 14 || age > 100 || h < 100 || h > 250) return 'Check age (14–100) and height (100–250 cm)';
      if (w < 30 || w > 300) return 'Weight should be between 30 and 300 kg';
      if (goal != null && goal < lightest(h)) return `For your height, choose a goal of ${lightest(h)} kg or more`;
      if (goal != null && age < 18) return 'Under 18, plan weight loss with a doctor. Leave the goal weight empty';
      state.profile.name = val('#suName').trim();
      Object.assign(p, { sex, age: Math.round(age), height: Math.round(h), activity: Number(val('#suAct')) });
      if (goal != null) p.goalWeight = Math.round(goal * 10) / 10; else delete p.goalWeight;
      hset(todayKey(), 'weight', Math.round(w * 10) / 10);
      return '';
    },
    training: () => {
      const days = ticked('suDay').map(Number);
      if (!days.length) return 'Pick at least one day, or skip this step';
      pick.level = chosen('suLevel') || pick.level; pick.gear = chosen('suGear') || pick.gear;
      state.trainingDays = days; state.routineId = routineFor(pick.gear, pick.level, days.length);
      return '';
    },
    food: () => {
      const p = state.hprofile;
      pick.diet = chosen('suDiet') || pick.diet;
      const list = [...new Set([...DIETS[pick.diet][2], ...ticked('suAvoid')])];
      if (list.length) p.dislikes = list.join(','); else delete p.dislikes;
      p.bread = chosen('suBread') || 'roti';
      applyDislikes();
      return '';
    },
    day: () => {
      const p = state.hprofile, wake = val('#suWake'), sleep = val('#suSleep');
      if (!wake || !sleep) return 'Fill in both times, or skip this step';
      p.wake = wake; p.sleepAt = sleep;
      pick.shift = chosen('suShift') || 'none'; pick.pray = !!$('#suPray')?.checked;
      for (const k of Object.keys(p)) if (k.startsWith('shift|')) delete p[k];
      if (pick.shift !== 'none') p[`shift|${keyAdd(todayKey(), -mondayIndex(today()))}`] = pick.shift;
      return '';
    },
    plan: () => {
      const p = state.hprofile;
      if ($('#suRate')) p.rate = Number(val('#suRate'));
      p.stepGoal = clamp(Math.round(parseNum(val('#suSteps')) || HDEF.stepGoal), 1000, 50000);
      p.sleepGoal = clamp(Math.round((parseNum(val('#suSleepH')) || HDEF.sleepGoal / 60) * 60), 240, 720);
      p.waterGoal = clamp(Math.round((parseNum(val('#suWater')) || HDEF.waterGoal / 1000) * 1000), 500, 6000);
      return '';
    },
  };

  function go(n) {
    const t = $('#toast'); if (t) setToast(t, false);      // a message belongs to the screen it was about
    at = clamp(n, 0, STEPS.length - 1);
    render(); window.scrollTo(0, 0);
    $('.setup h1')?.focus({ preventScroll: true });
  }
  function next() {
    const keep = KEEP[STEPS[at]], wrong = keep ? keep() : '';
    if (wrong) { toast(wrong); return false; }
    save();
    return true;
  }
  /** The setup is over: the answers are this device's starting point, so signing in later never lets them replace an account's values. */
  function finish() {
    state.setupDone = true;
    if (window.PFSync && window.PFSync.startFrom) window.PFSync.startFrom(state);
    save(); at = 0;
    history.replaceState(null, '', '#/today');
    render(); window.scrollTo(0, 0);
    $('#main')?.focus({ preventScroll: true });
    if (pick.pray) { pick.pray = false; prayerSheet('Choose where you are.'); }
  }

  /** "Just keep track" stands alone: ticking it clears the others, and ticking another clears it. */
  document.addEventListener('change', (ev) => {
    const t = ev.target;
    if (t.name === 'suGoal' && t.checked) for (const o of $$('input[name="suGoal"]')) if (o !== t && (t.value === 'track' || o.value === 'track')) o.checked = false;
  });

  const actions = {
    'setup-next': () => { if (next()) go(at + 1); },
    'setup-skip': () => go(at + 1),
    'setup-back': () => go(at - 1),
    'setup-done': () => { if (next()) { state.offerAccount = true; finish(); } },
  };
  return { needed, view, actions, routineFor, lightest, DIETS };
})();
