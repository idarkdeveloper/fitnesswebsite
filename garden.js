/* The Today garden: one plant per daily item. A plant grows with progress and blooms only when its item is done.
   The sky follows the real time of day. The top of the sky stays dark enough for white text in every phase.
   PF_GARDEN.scene(items, { width, height, hour }) -> SVG markup; items = [{ label, p (0–1), tone }]. */
(function () {
  const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const TONES = ['#f5b88a', '#8ec5ee', '#c8a8f4', '#f29bb4', '#f3d98b', '#8fcf9c'];

  /** Sky colours: [top (text sits here), middle, horizon]. */
  function sky(hour) {
    if (hour < 5 || hour >= 20) return { name: 'night', c: ['#1d1a3d', '#3a2d63', '#5a4580'] };
    if (hour < 8) return { name: 'dawn', c: ['#3a3672', '#b0789f', '#f6c7a0'] };
    if (hour < 17) return { name: 'day', c: ['#27568f', '#6fa5d8', '#d6e9f2'] };
    return { name: 'dusk', c: ['#3b3072', '#b56c95', '#f5b88a'] };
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
    const W = Math.max(280, Math.round(opt.width || 360)), H = Math.min(300, opt.height || 300), y0 = 300 - H, rise = H < 300 ? 32 : 46, s = W / 800, hour = opt.hour ?? new Date().getHours();
    const { name, c } = sky(hour), night = name === 'night', low = name === 'dawn' || name === 'dusk';
    const n = items.length, xs = items.map((_, i) => (n === 1 ? W / 2 : 40 + i * ((W - 80) / (n - 1))));
    // Many plants on a narrow screen: names take turns on two lines, so none runs into the next.
    const gap = n > 1 ? (W - 80) / (n - 1) : W, two = gap < 46, size = gap < 30 ? 12 : 13;
    const done = items.filter((it) => it.p >= 1).length;
    const stars = night ? Array.from({ length: Math.round(34 * Math.max(0.5, s)) }, (_, i) => `<circle cx="${(i * 197) % W}" cy="${(i * 71) % 150}" r="${i % 3 ? 1 : 1.6}" fill="#fff" opacity="${0.35 + (i % 5) * 0.12}"/>`).join('') : '';
    const orb = night ? `<circle class="orb" cx="${W - 60}" cy="150" r="18" fill="#f4edf8"/><circle cx="${W - 66}" cy="145" r="3.5" fill="#d8cfe6"/>`
      : `<circle class="orb" cx="${name === 'dawn' ? 70 : W - 70}" cy="${low ? 182 : 150}" r="${low ? 34 : 22}" fill="${low ? '#ffd7a8' : '#fff3c4'}" opacity="0.95"/>`;
    const dark = 126 / H;   // the sky behind the greeting stays dark, whatever the height
    const label = `Your day as a garden: ${done} of ${n} in bloom. ${items.map((it) => `${it.label} ${it.p >= 1 ? 'done' : `${Math.round(it.p * 100)} percent`}`).join(', ')}.`;
    return `<svg class="garden-svg${opt.grow ? ' rise' : ''}" viewBox="0 ${y0} ${W} ${H}" preserveAspectRatio="xMidYMax meet" style="background:${c[0]}" role="img" aria-label="${esc(label)}">
      <defs><linearGradient id="gsky" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="${c[0]}"/><stop offset="${dark}" stop-color="${c[0]}"/><stop offset="${Math.max(0.7, dark + 0.2)}" stop-color="${c[1]}"/><stop offset="1" stop-color="${c[2]}"/></linearGradient></defs>
      <rect y="${y0}" width="${W}" height="${H}" fill="url(#gsky)"/>${stars}${orb}
      <path d="M0 200 Q${170 * s} 162 ${360 * s} 190 T${W} 176 V300 H0z" fill="${night ? '#3b3466' : '#7d6fa8'}" opacity="0.8"/>
      <g fill="${night ? '#2b2850' : '#4f4c80'}">${[40, 110, 600, 690, 748].map((x, i) => `<path d="M${Math.round(x * s)} ${200 - (i % 3) * 4} l9 -26 l9 26z"/>`).join('')}</g>
      <path d="M0 232 Q${200 * s} 208 ${420 * s} 226 T${W} 216 V300 H0z" fill="${night ? '#27324a' : '#3f6b5a'}"/>
      <path d="M0 252 Q${260 * s} 238 ${520 * s} 250 T${W} 246 V300 H0z" fill="${night ? '#1e2a3c' : '#2f5648'}"/>
      ${items.map((it, i) => plant(i, xs[i], Math.min(1, Math.max(0, it.p)), it.tone || TONES[i % TONES.length], `${opt.grow ? 'grow' : ''} ${(opt.bloomed || []).includes(it.label) ? 'bloom' : ''}`, rise)).join('')}
      ${items.map((it, i) => `<text x="${xs[i]}" y="${two ? (i % 2 ? 289 : 272) : 282}" text-anchor="middle" font-size="${size}" font-weight="600" fill="#ffffff">${esc(it.label)}</text>`).join('')}
    </svg>`;
  }

  window.PF_GARDEN = { scene, sky, TONES };
})();
