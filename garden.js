/* The Today garden: one plant per daily item. A plant grows with progress and blooms only when its item is done.
   The sky follows the real sunrise and sunset: the sun rises on the left, stands highest at midday and sets on the right;
   the moon takes the same way at night, in its real phase. The top of the sky stays dark enough for white text.
   PF_GARDEN.scene(items, { width, height, sky }) -> SVG markup; items = [{ label, p (0–1), tone }]; sky = skyAt(...).
   The sky and the moon are ported to data/Sky.kt; keep the two the same. */
(function () {
  const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const TONES = ['#f5b88a', '#8ec5ee', '#c8a8f4', '#f29bb4', '#f3d98b', '#8fcf9c'];

  /** Sky colours: [top (text sits here), middle, horizon]. */
  const SKY = { night: ['#1d1a3d', '#3a2d63', '#5a4580'], dawn: ['#3a3672', '#b0789f', '#f6c7a0'], day: ['#27568f', '#6fa5d8', '#d6e9f2'], dusk: ['#3b3072', '#b56c95', '#f5b88a'] };
  const rgb = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
  const mix = (a, b, t) => { const x = rgb(a), y = rgb(b); return '#' + x.map((v, i) => Math.round(v + (y[i] - v) * t).toString(16).padStart(2, '0')).join(''); };
  const mixSky = (a, b, t) => SKY[a].map((c, i) => mix(c, SKY[b][i], t));

  /** The sky at [now] (minutes after midnight) when the sun rises at [rise] and sets at [set]:
      c: its colours; dark: 0 by day, 1 at night; sun and moon: how far along their way they are (0 rising, 0.5 highest,
      1 setting), or null; the sun is a little before 0 and after 1 while it is just under the horizon. */
  function skyAt(now, rise, set) {
    const day = (set - rise + 1440) % 1440, night = 1440 - day, t = (now - rise + 1440) % 1440, fade = Math.min(70, day / 3), dim = Math.min(60, night / 3);
    if (t <= day) return { c: t < fade ? mixSky('dawn', 'day', t / fade) : t > day - fade ? mixSky('day', 'dusk', (t - day + fade) / fade) : SKY.day, dark: 0, sun: t / day, moon: null };
    const gone = t - day, left = 1440 - t;
    const c = gone < dim ? mixSky('dusk', 'night', gone / dim) : left < dim ? mixSky('dawn', 'night', left / dim) : SKY.night;
    return { c, dark: Math.min(1, gone / dim, left / dim), sun: gone < dim ? 1 + gone / dim : left < dim ? -left / dim : null, moon: gone / night };
  }

  /** The moon at a moment: angle 0 new, 90 first quarter, 180 full, 270 last quarter; lit: the lit part of the disc (0–1).
      Meeus, Astronomical Algorithms, 48.4: right to well under a degree. */
  const PHASES = ['New moon', 'Waxing crescent', 'First quarter', 'Waxing gibbous', 'Full moon', 'Waning gibbous', 'Last quarter', 'Waning crescent'];
  function moonAt(ms) {
    const T = (ms / 864e5 + 2440587.5 - 2451545) / 36525, sin = (d) => Math.sin((d * Math.PI) / 180);
    const D = 297.8501921 + 445267.1114034 * T, M = 357.5291092 + 35999.0502909 * T, N = 134.9633964 + 477198.8675055 * T;
    const a = D + 6.289 * sin(N) - 2.1 * sin(M) + 1.274 * sin(2 * D - N) + 0.658 * sin(2 * D) + 0.214 * sin(2 * N) + 0.11 * sin(D);
    const angle = ((a % 360) + 360) % 360, near = Math.round(angle / 90) * 90;
    // new, full and the quarters are named within about half a day of the moment, like in a calendar
    return { angle, lit: (1 - Math.cos((angle * Math.PI) / 180)) / 2, name: PHASES[Math.abs(angle - near) <= 7 ? (near / 45) % 8 : 2 * Math.floor(angle / 90) + 1] };
  }
  /** The lit part of a moon of radius r around 0,0: the edge on one side, the shadow line (half an ellipse) on the other. */
  function litPath(angle, r) {
    const grows = angle < 180, k = Math.cos((angle * Math.PI) / 180), full = k < 0;
    const edge = grows ? 1 : 0;
    return `M0 ${-r}A${r} ${r} 0 0 ${edge} 0 ${r}A${(Math.abs(k) * r).toFixed(2)} ${r} 0 0 ${full ? edge : 1 - edge} 0 ${-r}z`;
  }

  /** Where the sun or moon stands at [f] of its way; before 0 and after 1 it is sinking behind the hills. */
  function place(f, W) {
    const g = Math.min(1, Math.max(0, f)), low = 200 - 14 * g;
    return [W * (0.12 + 0.76 * g), low - Math.sin(Math.PI * g) * (low - 161) + (f < 0 ? -f : f > 1 ? f - 1 : 0) * 50];
  }
  /** On arrival it travels from where it rose to where it is now: steps for a keyframe animation. */
  function travel(name, f, W) {
    const end = place(f, W), from = Math.max(0, f - 0.6) - (f < 0.6 ? 0.5 : 0), steps = Array.from({ length: 13 }, (_, i) => {
      const t = i / 12, e = 1 - (1 - t) ** 3, [x, y] = place(from + (f - from) * e, W);
      return `${(t * 100).toFixed(1)}%{transform:translate(${(x - end[0]).toFixed(1)}px,${(y - end[1]).toFixed(1)}px)}`;
    });
    return `@keyframes ${name}{${steps.join('')}}`;
  }

  function plant(i, x, p, tone, cls, rise) {
    const g = 250, h = 28 + rise * p, top = g - h, sway = (i % 2 ? 1 : -1) * 6;
    const stem = `<path d="M${x} ${g} Q${x + sway} ${g - h / 2} ${x} ${top}" stroke="#5fae78" stroke-width="3.5" fill="none" stroke-linecap="round"/>
      <path d="M${x} ${g - h * 0.35} q-13 -3 -16 -14 q13 1 16 14zM${x} ${g - h * 0.55} q12 -4 14 -14 q-12 2 -14 14z" fill="#6fbf86"/>`;
    let head;
    if (p < 1) head = `<ellipse cx="${x}" cy="${top - 5}" rx="${5 + 3 * p}" ry="${8 + 3 * p}" fill="${p > 0 ? tone : '#7fbf8f'}" opacity="${0.55 + 0.45 * p}"/>`;
    else if (i % 4 === 0) head = Array.from({ length: 9 }, (_, k) => `<ellipse cx="${x}" cy="${top - 13}" rx="5" ry="12" fill="${tone}" transform="rotate(${k * 40} ${x} ${top})"/>`).join('') + `<circle cx="${x}" cy="${top}" r="6.5" fill="#f3d98b"/>`;
    else if (i % 4 === 1) head = `<path d="M${x - 13} ${top - 20} q4 6 8.5 1 q4.5 -9 4.5 -9 q0 0 4.5 9 q4.5 5 8.5 -1 q3 26 -13 28 q-16 -2 -13 -28z" fill="${tone}"/>`;
    else if (i % 4 === 2) head = [0, 1, 2, 3].map((k) => `<ellipse cx="${x + (k % 2 ? 6 : -6)}" cy="${top - 2 - k * 9}" rx="7" ry="6" fill="${tone}"/>`).join('') + `<ellipse cx="${x}" cy="${top - 38}" rx="5" ry="7" fill="${tone}"/>`;
    else head = [0, 72, 144, 216, 288].map((a) => `<circle cx="${x}" cy="${top - 10}" r="8.5" fill="${tone}" transform="rotate(${a} ${x} ${top})"/>`).join('') + `<circle cx="${x}" cy="${top}" r="5" fill="#2a1f37"/>`;
    return `<g class="plant ${cls || ''}" style="--i:${i};transform-origin:${x}px 250px">${stem}${head}</g>`;
  }

  function scene(items, opt = {}) {
    // The ground never moves: a shorter garden (phones) loses empty sky and grows slightly lower plants.
    const W = Math.max(280, Math.round(opt.width || 360)), H = Math.min(300, opt.height || 300), y0 = 300 - H, rise = H < 300 ? 32 : 46, s = W / 800;
    const sky = opt.sky || skyAt(720, 360, 1080), { c, dark: d } = sky, tint = (day, night) => mix(day, night, d);
    const n = items.length, xs = items.map((_, i) => (n === 1 ? W / 2 : 40 + i * ((W - 80) / (n - 1))));
    // Many plants on a narrow screen: names take turns on two lines, so none runs into the next.
    const gap = n > 1 ? (W - 80) / (n - 1) : W, two = gap < 46, size = gap < 30 ? 12 : 13;
    const done = items.filter((it) => it.p >= 1).length;
    const stars = d ? `<g opacity="${d.toFixed(2)}">${Array.from({ length: Math.round(34 * Math.max(0.5, s)) }, (_, i) => `<circle class="${i % 4 ? '' : 'star'}" style="--i:${i}" cx="${Math.round(((i * 0.7549) % 1) * W)}" cy="${Math.round(y0 + ((i * 0.5698) % 1) * (170 - y0))}" r="${i % 3 ? 1 : 1.6}" fill="#fff" opacity="${0.35 + (i % 5) * 0.12}"/>`).join('')}</g>` : '';
    const orb = (kind, f, inner) => { const [x, y] = place(f, W); return `<g transform="translate(${x.toFixed(1)} ${y.toFixed(1)})"><g class="orb ${kind}">${inner}</g></g>`; };
    const moon = opt.moon || moonAt(Date.now()), high = Math.sin(Math.PI * Math.min(1, Math.max(0, sky.sun ?? 0))), r = 24 - 7 * high;
    const sunG = sky.sun == null ? '' : orb('sun', sky.sun, `<circle r="${(r * 1.9).toFixed(1)}" fill="url(#gsun)"/><circle r="${r.toFixed(1)}" fill="${mix('#ffcf9a', '#fff3c4', Math.min(1, high * 1.6))}"/>`);
    const moonG = sky.moon == null ? '' : orb('moon', sky.moon, `<circle r="32" fill="url(#gmoon)" opacity="${moon.lit.toFixed(2)}"/><circle r="17" fill="#4b4374"/>
      <clipPath id="glit"><path d="${litPath(moon.angle, 17)}"/></clipPath><g clip-path="url(#glit)"><circle r="17" fill="#f4edf8"/><g fill="#d8cfe6"><circle cx="-6" cy="-5" r="3.6"/><circle cx="5" cy="3" r="4.4"/><circle cx="-4" cy="8" r="2.6"/><circle cx="7" cy="-8" r="2.2"/></g></g>`);
    // its name stands beside it, on the side with more room, once it is dark
    const [mx, my] = place(sky.moon || 0, W), side = sky.moon < 0.5 ? 1 : -1;
    const moonT = sky.moon == null || d < 0.5 ? '' : `<text class="moon-name" x="${(mx + side * 26).toFixed(1)}" y="${(Math.min(my, 178) + 4).toFixed(1)}" text-anchor="${side > 0 ? 'start' : 'end'}" font-size="12" fill="#ffffff">${moon.name}</text>`;
    const moves = opt.grow ? `<style>${[sky.sun != null && travel('sunWay', sky.sun, W), sky.moon != null && travel('moonWay', sky.moon, W)].filter(Boolean).join('')}</style>` : '';
    const hill = `M0 200 Q${170 * s} 162 ${360 * s} 190 T${W} 176 V300 H0z`;
    const dark = 126 / H;   // the sky behind the greeting stays dark, whatever the height
    const label = `Your day as a garden: ${done} of ${n} in bloom. ${d >= 0.5 ? `In the sky: ${moon.name.toLowerCase()}. ` : ''}${items.map((it) => `${it.label} ${it.p >= 1 ? 'done' : `${Math.round(it.p * 100)} percent`}`).join(', ')}.`;
    return `<svg class="garden-svg${opt.grow ? ' rise' : ''}" viewBox="0 ${y0} ${W} ${H}" preserveAspectRatio="xMidYMax meet" style="background:${c[0]}" role="img" aria-label="${esc(label)}">
      <defs><linearGradient id="gsky" gradientUnits="userSpaceOnUse" x1="0" y1="${y0}" x2="0" y2="300"><stop offset="0" stop-color="${c[0]}"/><stop offset="${dark}" stop-color="${c[0]}"/><stop offset="${Math.max(0.7, dark + 0.2)}" stop-color="${c[1]}"/><stop offset="1" stop-color="${c[2]}"/></linearGradient>
        <radialGradient id="gsun"><stop offset="0.45" stop-color="#ffe2ae" stop-opacity="0.5"/><stop offset="1" stop-color="#ffe2ae" stop-opacity="0"/></radialGradient>
        <radialGradient id="gmoon"><stop offset="0.45" stop-color="#e9def5" stop-opacity="0.4"/><stop offset="1" stop-color="#e9def5" stop-opacity="0"/></radialGradient></defs>${moves}
      <rect y="${y0}" width="${W}" height="${H}" fill="url(#gsky)"/>${stars}${moonG}${sunG}
      <path d="${hill}" fill="url(#gsky)"/><path d="${hill}" fill="${tint('#7d6fa8', '#3b3466')}" opacity="0.8"/>
      <g fill="${tint('#4f4c80', '#2b2850')}">${[40, 110, 600, 690, 748].map((x, i) => `<path d="M${Math.round(x * s)} ${200 - (i % 3) * 4} l9 -26 l9 26z"/>`).join('')}</g>${moonT}
      <path d="M0 232 Q${200 * s} 208 ${420 * s} 226 T${W} 216 V300 H0z" fill="${tint('#3f6b5a', '#27324a')}"/>
      <path d="M0 252 Q${260 * s} 238 ${520 * s} 250 T${W} 246 V300 H0z" fill="${tint('#2f5648', '#1e2a3c')}"/>
      ${items.map((it, i) => plant(i, xs[i], Math.min(1, Math.max(0, it.p)), it.tone || TONES[i % TONES.length], `${opt.grow ? 'grow' : ''} ${(opt.bloomed || []).includes(it.label) ? 'bloom' : ''}`, rise)).join('')}
      ${items.map((it, i) => `<text x="${xs[i]}" y="${two ? (i % 2 ? 289 : 272) : 282}" text-anchor="middle" font-size="${size}" font-weight="600" fill="#ffffff">${esc(it.label)}</text>`).join('')}
    </svg>`;
  }

  window.PF_GARDEN = { scene, skyAt, moonAt, TONES };
})();
