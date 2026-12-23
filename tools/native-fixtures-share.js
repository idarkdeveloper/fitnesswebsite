#!/usr/bin/env node
/* What the web app itself answers for the scale report reader and the room thermometer, for the native app's tests:
     node tools/native-fixtures-share.js
   It runs the real functions cut out of app.js (readScaleReport, meterParse, roomAdvice), not copies.
   Output: native/app/src/test/resources/web-share.json */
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
const ctx = { console };
vm.createContext(ctx);
// "Now" is fixed, so a date printed on a sample report is judged the same way on every run.
vm.runInContext(`const Real = Date; Date = class extends Real { constructor(...a) { if (a.length) super(...a); else super(2026, 11, 22, 12); } };`, ctx);
const names = ['pad', 'dayKey', 'COMP', 'COMP_MORE', 'COMP_INT', 'COMP_LIMITS', 'SCALE_LABELS', 'SCALE_LIMITS', 'scaleNum', 'scaleDay', 'SCALE_PCT', 'SCALE_MASS', 'unitOk',
  'readScaleReport', 'METER_MODELS', 'hexBytes', 'meterParse', 'roomAdvice'];
vm.runInContext(`const todayKey = () => '${TODAY}';\n` + names.map(grab).join('\n') + '\nthis.web = { readScaleReport, meterParse, roomAdvice };', ctx, { filename: 'app.js (extracted)' });
const W = ctx.web;

/* ---- Scale reports: lines of text with their boxes [t, x, y, w, h], as the phone reads them ---- */
const L = (rows) => rows.map(([t, x, y, w = 200, h = 30]) => ({ t, x, y, w, h }));
const REPORTS = {
  // Two columns, an "Over" chip under a label with the number centred on both, and the same field in kg and in %.
  renpho: L([['RENPHO Health', 40, 20], ['12 Dec 2026 07:14', 40, 60, 320], ['Body Water 53.53 kg', 40, 120, 300],
    ['Weight', 40, 200, 120], ['81.45 kg', 600, 202, 140], ['BMI', 40, 270, 80], ['Over', 45, 305, 70, 24], ['27.9', 610, 288, 80],
    ['Body Fat', 40, 350, 140], ['26.4 %', 600, 352, 110], ['Muscle Mass', 40, 420, 200], ['56.91 kg', 600, 421, 140],
    ['Visceral Fat', 40, 490, 190], ['11', 620, 491, 40], ['Body Water', 40, 560, 180], ['50.4 %', 600, 561, 110],
    ['Fat-free Body Weight', 40, 630, 320], ['59.95 kg', 600, 631, 140], ['Subcutaneous Fat', 40, 700, 280], ['22.1 %', 600, 701, 110],
    ['Skeletal Muscle', 40, 770, 240], ['45.2 %', 600, 771, 110], ['Bone Mass', 40, 840, 170], ['3.02 kg', 600, 841, 120],
    ['Protein', 40, 910, 120], ['16.1 %', 600, 911, 110], ['BMR', 40, 980, 90], ['1,664 kcal', 600, 981, 180], ['Metabolic Age', 40, 1050, 230], ['47', 620, 1051, 40]]),
  // German decimal commas and units, label and number in one line of text.
  commas: L([['Report vom 2026-11-05', 20, 10, 320], ['Weight 72,4 kg', 20, 60], ['Body Fat 18,5 %', 20, 100], ['Muscle Mass 55,0 kg', 20, 140],
    ['Visceral Fat 7', 20, 180], ['BMI 23,1', 20, 220], ['BMR 1.957 kcal', 20, 260], ['Body Water 57, 3 %', 20, 300]]),
  pounds: L([['Dec 3, 2026', 20, 10], ['Weight', 20, 60, 120], ['165.3 lbs', 400, 62, 160], ['Muscle Mass', 20, 120], ['121 lb', 400, 121, 100],
    ['Bone Mass 7.1 lbs', 20, 180, 280], ['Fat-Free Weight 140.2lbs', 20, 240, 320], ['Body Fat 15.2%', 20, 300]]),
  // The number sits under its label, in a grid of tiles.
  tiles: L([['Weight', 40, 100, 160], ['68.2kg', 40, 142, 160, 44], ['Body Fat', 400, 100, 160], ['21.0%', 400, 142, 160, 44],
    ['Muscle Mass', 40, 260, 200], ['48.9kg', 40, 302, 160, 44], ['Visceral Fat', 400, 260, 200], ['6', 400, 302, 40, 44], ['Metabolic age', 40, 420, 220], ['34', 40, 462, 60, 44]]),
  // Lines that must not be taken: targets, "control", "Body Fat Mass", values out of range, a date in the future.
  traps: L([['15 Jan 2027', 20, 5], ['Weight Control -4.0 kg', 20, 40, 320], ['Target Weight 70 kg', 20, 80, 300], ['Body Fat Mass 19.8 kg', 20, 120, 320],
    ['Weight 4 kg', 20, 160], ['Weight 79.6 kg', 20, 200], ['Body Fat 90 %', 20, 240], ['Body Age 40', 20, 280], ['Basal Metabolism 1650', 20, 320, 300], ['Protein 17.66', 20, 360]]),
  // A report with German words: the web app reads English labels only, so this finds nothing.
  german: L([['05.11.2026', 20, 10], ['Gewicht 72,4 kg', 20, 60], ['Körperfett 18,5 %', 20, 100], ['Muskelmasse 55,0 kg', 20, 140], ['Viszeralfett 7', 20, 180]]),
  one: L([['Protein 16 %', 20, 60]]),
  two: L([['BMI 24.0', 20, 60], ['Protein 16 %', 20, 100]]),
  empty: [],
};
const scale = Object.entries(REPORTS).map(([name, lines]) => ({ name, lines, result: W.readScaleReport(lines) }));

/* ---- Meter broadcasts, built in SwitchBot's published format ---- */
const ADVERTS = {
  meterService: { svc: '540064059733' },                 // Meter: 'T', battery 100, 23.5°, 51 %
  meterPlusBelowZero: { svc: '69005a080328' },           // Meter Plus: minus 3.8°, 40 %
  meterPro: { svc: '34004f', mfr: 'aabbccddeeff0102039548' },   // Meter Pro: the reading is in the manufacturer data
  outdoor: { svc: '770000', mfr: 'aabbccddeeff0000059130' },
  co2: { svc: '350051', mfr: 'aabbccddeeff000009994c0000' },
  hub2: { svc: '760030', mfr: 'aabbccddeeff000000963c' },
  highBit: { svc: 'd400e4009537' },                       // the model byte's top bit set
  manufacturerOnly: { mfr: 'aabbccddeeff0000079a41' },
  wholeDegrees: { svc: '540030009432' },
  notAMeter: { svc: '630064059733' },                     // a curtain: unknown model
  tooShort: { svc: '540064' },
  noHumidity: { svc: '540064059700' },
  tooHot: { svc: '54006405c733' },
  nothing: {},
};
const meter = Object.entries(ADVERTS).map(([name, a]) => ({ name, ...a, result: W.meterParse({ addr: 'AA:BB', rssi: -60, ...a }) }));

const advice = [];
for (const t of [10, 16.9, 17, 21.5, 26, 26.1, 31]) for (const h of [20, 34, 35, 50, 65, 66, 90]) advice.push({ t, h, lines: W.roomAdvice({ t, h }) });

const out = path.join(root, 'native/app/src/test/resources/web-share.json');
fs.writeFileSync(out, JSON.stringify({ today: TODAY, scale, meter, advice }, null, 1) + '\n');
console.log('wrote', out);
