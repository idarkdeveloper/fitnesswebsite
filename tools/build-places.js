#!/usr/bin/env node
/* Builds places.txt, the list behind "Postcode or city" in Prayer times (website and Android app, both offline).
   Data: GeoNames (https://www.geonames.org), CC BY 4.0. Download and unpack
     https://download.geonames.org/export/zip/DE.zip            -> DE.txt             every German postcode and place
     https://download.geonames.org/export/dump/cities15000.zip  -> cities15000.txt    for cities of 100,000+ elsewhere
     https://download.geonames.org/export/dump/countryInfo.txt
   Usage: node tools/build-places.js <folder with the three files>, then node tools/export-native.js

   First line: the regions (German states, then countries), split by tabs. Every other line is a place, bigger ones first:
     name, region number, latitude, longitude, postcodes ("50667,50668"), other spellings ("Cologne,Koeln")
   Two decimals (about a kilometre) are plenty: prayer times move by a minute every 17 km. */
const fs = require('fs'), path = require('path');
const dir = process.argv[2];
if (!dir) { console.error('usage: node tools/build-places.js <folder>'); process.exit(1); }
const rows = (f) => fs.readFileSync(path.join(dir, f), 'utf8').split('\n').filter((l) => l && l[0] !== '#').map((l) => l.replace(/\r$/, '').split('\t'));
const mid = (a) => a.slice().sort((x, y) => x - y)[a.length >> 1];
const r2 = (n) => String(Math.round(n * 100) / 100);
const ENGLISH = { 'Köln': 'Cologne', 'München': 'Munich', 'Nürnberg': 'Nuremberg', 'Hannover': 'Hanover', 'Braunschweig': 'Brunswick', 'Makkah': 'Mecca', 'Madinah': 'Medina' };

const regions = []; const region = (n) => { let i = regions.indexOf(n); if (i < 0) i = regions.push(n) - 1; return i; };

// Germany. Rows without an accuracy are mostly companies with a postcode of their own; the villages among them start with
// the name of their town ("Laichingen Suppingen"), which is listed under the same postcode.
const LAND = { BW: 'Baden-Württemberg', BY: 'Bavaria', BE: 'Berlin', BB: 'Brandenburg', HB: 'Bremen', HH: 'Hamburg', HE: 'Hesse', MV: 'Mecklenburg-Vorpommern', NI: 'Lower Saxony', NW: 'North Rhine-Westphalia', RP: 'Rhineland-Palatinate', SL: 'Saarland', SN: 'Saxony', ST: 'Saxony-Anhalt', SH: 'Schleswig-Holstein', TH: 'Thuringia' };
const de = rows('DE.txt').filter((r) => LAND[r[4]]), towns = new Map();
for (const r of de) if (r[11]) (towns.get(r[1]) || towns.set(r[1], []).get(r[1])).push(r[2]);
const real = de.filter((r) => r[11] || (towns.get(r[1]) || []).some((t) => r[2].startsWith(t + ' ')));

// One line per place. The same name in the same state is one place only when it is close by.
const places = [], byName = new Map();
for (const [, code, name, , land, , , , , lat, lon] of real) {
  const state = LAND[land], key = name + '|' + state, la = Number(lat), lo = Number(lon);
  const list = byName.get(key) || byName.set(key, []).get(key);
  let p = list.find((x) => Math.abs(x.la[0] - la) < 0.3 && Math.abs(x.lo[0] - lo) < 0.45);
  if (!p) { p = { name, state, la: [], lo: [], codes: new Set() }; list.push(p); places.push(p); }
  p.la.push(la); p.lo.push(lo); p.codes.add(code);
}
places.sort((a, b) => b.codes.size - a.codes.size || a.name.localeCompare(b.name, 'de') || [...a.codes][0].localeCompare([...b.codes][0]));
const line = (p) => [p.name, region(p.state), r2(mid(p.la)), r2(mid(p.lo)), [...p.codes].sort().join(','), ENGLISH[p.name] || ''];

// Everywhere else: cities of 100,000 and more, without districts of bigger cities.
const country = Object.fromEntries(rows('countryInfo.txt').map((r) => [r[0], r[4]]));
const world = rows('cities15000.txt').filter((r) => r[8] !== 'DE' && r[7] !== 'PPLX' && Number(r[14]) >= 100000).sort((a, b) => b[14] - a[14]);
const far = (r) => [r[1], region(country[r[8]] || r[8]), r2(Number(r[4])), r2(Number(r[5])), '', [...new Set([ENGLISH[r[1]], r[2] !== r[1] && r[2]].filter(Boolean))].join(',')];

// German towns (several postcodes), then the world's cities, then German villages
const big = places.filter((p) => p.codes.size > 2), small = places.filter((p) => p.codes.size <= 2);
const lines = [...big.map(line), ...world.map(far), ...small.map(line)];
const out = path.join(__dirname, '..', 'places.txt');
fs.writeFileSync(out, [regions.join('\t'), ...lines.map((l) => l.join('\t').replace(/\t+$/, ''))].join('\n') + '\n');
console.log(`${places.length} German places, ${world.length} cities elsewhere, ${Math.round(fs.statSync(out).size / 1024)} KB`);
