/* When German shops are open, as the web app's shops.js sees every day of 2024 to 2032, for ShopsTest.kt. Run after changing shops.js:
     node tools/native-shops-fixtures.js */
const fs = require('fs'), path = require('path');
global.window = {}; require('../shops.js');
const S = window.PF_SHOPS;
function year9() {
const days = [];
for (let d = new Date('2024-01-01T00:00:00Z'); d.getUTCFullYear() < 2033; d.setUTCDate(d.getUTCDate() + 1)) {
  const k = d.toISOString().slice(0, 10);
  days.push([k, S.closed(k) ? 1 : 0, S.week(k), [0, 1, 2, 3, 4, 5, 6].map((r) => S.remindIdx(k, r)).join(''), [0, 1, 2, 3, 4, 5, 6].map((r) => (S.stays(k, r) ? 1 : 0)).join(''), S.advice(k)]);
}
return days;
}
let land = ''; S.landFrom(() => land);
const days = year9(), lands = {};
// For each state only the days that are different from the shared ones
for (land of Object.keys(S.LANDS)) lands[land] = year9().filter((d, i) => JSON.stringify(d) !== JSON.stringify(days[i]));
fs.writeFileSync(path.join(__dirname, '../native/app/src/test/resources/web-shops.json'), JSON.stringify({ days, names: S.LANDS, lands }) + '\n');
console.log(`${days.length} days`);
