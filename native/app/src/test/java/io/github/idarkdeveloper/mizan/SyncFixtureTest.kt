package io.github.idarkdeveloper.mizan

import io.github.idarkdeveloper.mizan.data.SyncCore
import io.github.idarkdeveloper.mizan.data.objects
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Kotlin port of sync-core.js against what the real JavaScript computed (tools/native-sync-fixtures.js). */
@RunWith(RobolectricTestRunner::class)      // for Android's org.json
@Config(sdk = [35])
class SyncFixtureTest {
    private val all = JSONObject(javaClass.classLoader!!.getResource("web-sync.json")!!.readText())

    @Test fun mergeMatchesTheWebApp() {
        val cases = all.getJSONArray("cases").objects()
        assertTrue(cases.size >= 60)
        val wrong = cases.mapNotNull { c ->
            val got = SyncCore.merge(c.optJSONObject("local"), c.optJSONObject("remote"), c.getString("now"))
            val want = SyncCore.stable(c.getJSONObject("merged"))
            val have = SyncCore.stable(got.doc)
            if (want == have && got.lostLocal == c.getBoolean("lostLocal")) null else "${c.getString("name")}\n  web:   $want\n  phone: $have"
        }
        assertEquals("${wrong.size} of ${cases.size} differ:\n" + wrong.take(3).joinToString("\n"), 0, wrong.size)
    }

    @Test fun mergeLeavesItsInputsAlone() {
        for (c in all.getJSONArray("cases").objects()) {
            val l = c.optJSONObject("local"); val r = c.optJSONObject("remote")
            val before = SyncCore.stable(l) + SyncCore.stable(r)
            SyncCore.merge(l, r, c.getString("now"))
            assertEquals(c.getString("name"), before, SyncCore.stable(l) + SyncCore.stable(r))
        }
    }

    @Test fun validateAgreesWithTheWebApp() {
        for (c in all.getJSONArray("validate").objects()) {
            val want = if (c.isNull("result")) null else c.getString("result")
            val doc = c.opt("doc").takeIf { it != JSONObject.NULL }
            assertEquals(c.getString("name"), want, SyncCore.validateDoc(doc))
        }
    }
}
