/* Writes the Android app's icons from the website's own (ICONS in app.js), so both show the same ones.
   Run: node tools/native-icons.js */
const fs = require('fs');
const path = require('path');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app.js'), 'utf8');
const NAMES = { Home: 'home', Run: 'run', Meal: 'meal', Care: 'care', Calendar: 'calendar', More: 'more', Check: 'check', Next: 'chevR', Back: 'chevL',
  Trash: 'trash', Minus: 'minus', Plus: 'plus', Play: 'play', Close: 'x', Trophy: 'trophy', Moon: 'moon', Timer: 'timer', Bell: 'bell', Prayer: 'prayer',
  Award: 'award', Lock: 'lock', User: 'user', Chart: 'chart', Sprout: 'sprout', Sliders: 'sliders', Note: 'note', Star: 'star', Refresh: 'refresh',
  Camera: 'camera', Dumbbell: 'dumbbell', Heart: 'heartPulse', Edit: 'edit', Download: 'download', Cloud: 'cloud', Wallet: 'wallet', Volume: 'volume', Mute: 'mute', Search: 'search', Flame: 'flame' };
const lines = Object.entries(NAMES).map(([kotlin, web]) => {
  const m = src.match(new RegExp(`^  ${web}: G\\('([^']+)'\\)`, 'm'));
  if (!m) throw new Error(`no symbol "${web}" in app.js`);
  return `    val ${kotlin} by symbol("${m[1]}")`;
});
fs.writeFileSync(path.join(root, 'native/app/src/main/java/io/github/idarkdeveloper/mizan/ui/Sym.kt'), `package io.github.idarkdeveloper.mizan.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** A Google symbol: one filled path on Google's 960 grid, whose y runs from -960 to 0. */
private fun symbol(path: String) = lazy {
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 960f, viewportHeight = 960f)
        .addGroup(translationY = 960f).addPath(addPathNodes(path), fill = SolidColor(Color.Black)).clearGroup().build()
}

/** The website's icons: Google Material Symbols (Rounded, Apache-2.0). Written by tools/native-icons.js from app.js; don't edit by hand. */
internal object Sym {
${lines.join('\n')}
}
`);
console.log(`${lines.length} icons`);
