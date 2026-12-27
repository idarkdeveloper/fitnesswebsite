/* When German shops are open: closed on Sundays, on the public holidays all states share, and on
   those of the state chosen under Profile (hprofile.land). Pure functions on "2026-12-25" day keys.
   Next week's plan is out the day before the week's last shopping day: usually Friday, earlier when Friday or Saturday is a holiday.
   native/…/data/Shops.kt is the same in Kotlin; tools/native-shops-fixtures.js compares them. */
window.PF_SHOPS = (function () {
  const NAMES = ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'];
  const utc = (k) => { const [y, m, d] = k.split('-').map(Number); return new Date(Date.UTC(y, m - 1, d)); };
  const add = (k, n) => { const d = utc(k); d.setUTCDate(d.getUTCDate() + n); return d.toISOString().slice(0, 10); };
  const idx = (k) => (utc(k).getUTCDay() + 6) % 7;          // Monday = 0
  const monday = (k) => add(k, -idx(k));
  /** Easter Sunday (Gregorian). */
  function easter(y) {
    const a = y % 19, b = Math.floor(y / 100), c = y % 100, d = Math.floor(b / 4), e = b % 4, f = Math.floor((b + 8) / 25), g = Math.floor((b - f + 1) / 3);
    const h = (19 * a + b - d - g + 15) % 30, i = Math.floor(c / 4), k = c % 4, l = (32 + 2 * e + 2 * i - h - k) % 7, m = Math.floor((a + 11 * h + 22 * l) / 451);
    const n = h + l - 7 * m + 114;
    return `${y}-${String(Math.floor(n / 31)).padStart(2, '0')}-${String((n % 31) + 1).padStart(2, '0')}`;
  }
  const FIXED = ['01-01', '05-01', '10-03', '12-25', '12-26'];
  const MOVING = [-2, 1, 39, 50];                            // Good Friday, Easter Monday, Ascension Day, Whit Monday
  /* Holidays only some states have, as the law stands in 2026. Those of single towns are not here (Augsburg on 8 August, Corpus Christi
     in parts of Saxony and Thuringia); 15 August is one in most Bavarian towns but not all, so Bavaria is listed twice. */
  const LANDS = { BW: 'Baden-Württemberg', BY: 'Bavaria', BYA: 'Bavaria, where 15 August is a holiday', BE: 'Berlin', BB: 'Brandenburg', HB: 'Bremen', HH: 'Hamburg', HE: 'Hesse', MV: 'Mecklenburg-Vorpommern', NI: 'Lower Saxony', NW: 'North Rhine-Westphalia', RP: 'Rhineland-Palatinate', SL: 'Saarland', SN: 'Saxony', ST: 'Saxony-Anhalt', SH: 'Schleswig-Holstein', TH: 'Thuringia' };
  const LOCAL = { '01-06': 'BW BY BYA ST', '03-08': 'BE MV', '08-15': 'BYA SL', '09-20': 'TH', '10-31': 'BB HB HH MV NI SN ST SH TH', '11-01': 'BW BY BYA NW RP SL' };
  const CORPUS_CHRISTI = 'BW BY BYA HE NW RP SL';            // 60 days after Easter Sunday
  let landOf = () => '';
  /** Where the chosen state is read from, each time it is needed. */
  const landFrom = (f) => { landOf = f; };
  const has = (list, land) => !!list && list.split(' ').includes(land);
  function local(k) {
    const land = landOf() || '';
    if (!LANDS[land]) return false;
    if (has(LOCAL[k.slice(5)], land) || (has(CORPUS_CHRISTI, land) && add(easter(Number(k.slice(0, 4))), 60) === k)) return true;
    return land === 'SN' && idx(k) === 2 && k.slice(5) >= '11-16' && k.slice(5) <= '11-22';      // Repentance Day: the Wednesday before 23 November
  }
  const holiday = (k) => FIXED.includes(k.slice(5)) || MOVING.some((n) => add(easter(Number(k.slice(0, 4))), n) === k) || local(k);
  const closed = (k) => idx(k) === 6 || holiday(k);
  /** The last shopping day of the week of `k`, Monday = 0: 5 (Saturday) unless that is a holiday. */
  function lastIdx(k) { const m = monday(k); let i = 5; while (i > 0 && closed(add(m, i))) i--; return i; }
  /** 1 once next week's plan is out (Friday to Sunday in most weeks), else 0. */
  const week = (k) => (idx(k) >= lastIdx(k) - 1 ? 1 : 0);
  /** The reminder's day (0 = Sunday) in the week of `k`, Monday = 0: Friday and Saturday move forward with the last shopping day. */
  function remindIdx(k, day) { const r = (day + 6) % 7; return r === 4 || r === 5 ? Math.max(0, r - (5 - lastIdx(k))) : r; }
  const nextOpen = (k) => { while (closed(k)) k = add(k, 1); return k; };
  /** Days Today keeps the reminder up: until the last shopping day, and after holidays until the shops have opened again. */
  function stays(k, day) {
    const i = idx(k), last = lastIdx(k), m = monday(k);
    if (i > remindIdx(k, day) && i <= (last < 5 ? 6 : 5)) return true;
    return lastIdx(add(m, -1)) < 5 && k <= nextOpen(m);
  }
  const early = (k) => (k.endsWith('12-24') || k.endsWith('12-31') ? ` Many close around 14:00 on ${Number(k.slice(8))} December.` : '');
  /** When to shop, seen from `k`; '' on an ordinary day. */
  function advice(k) {
    const name = (x) => NAMES[utc(x).getUTCDay()], t = add(k, 1), open = nextOpen(k);
    if (closed(k)) return open === t ? `Shops are closed today, so shop tomorrow.${early(t)}` : `Shops are closed until ${name(open)}, so shop then.${early(open)}`;
    const run = (x) => (closed(add(x, 1)) ? nextOpen(x) : null);      // first open day after a closure that starts at x
    if (closed(t)) return `${run(t) ? `Shops are closed from tomorrow until ${name(run(t))}` : 'Shops are closed tomorrow'}, so shop today.${early(k)}`;
    const u = add(t, 1);
    if (closed(u)) return `Shop tomorrow: shops are closed ${run(u) ? `after that until ${name(run(u))}` : `on ${name(u)}`}.${early(t)}`;
    return closed(add(k, -1)) && closed(add(k, -2)) ? `Shops are open again today.${early(k)}` : '';
  }
  return { LANDS, landFrom, holiday, closed, lastIdx, week, remindIdx, stays, advice };
})();
