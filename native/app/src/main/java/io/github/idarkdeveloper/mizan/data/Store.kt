package io.github.idarkdeveloper.mizan.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.time.LocalDate

/** Today's date as "YYYY-MM-DD", the same day key the web app uses. */
fun todayKey(): String = LocalDate.now().toString()

/**
 * Everything the app remembers, kept on the phone.
 * The daily log uses the web app's shape ("YYYY-MM-DD|field" -> number) so that sync can be added later
 * without converting anything: weight (kg), steps, sleep (minutes), water (ml), mood (0 rough .. 4 great).
 */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("mizan", Context.MODE_PRIVATE)
    private val log = mutableStateMapOf<String, Float>()

    var name by mutableStateOf(prefs.getString("name", "") ?: "")
        private set

    val waterGoal = 2500f      // ml
    val stepGoal = 9000f
    val sleepGoal = 450f       // minutes (7 h 30 min)
    var goalWeight by mutableStateOf(prefs.getFloat("goalWeight", 0f).takeIf { it > 0f })
        private set

    init {
        runCatching {
            val o = JSONObject(prefs.getString("log", "{}") ?: "{}")
            for (k in o.keys()) log[k] = o.getDouble(k).toFloat()
        }
    }

    fun get(day: String, field: String): Float? = log["$day|$field"]

    fun set(day: String, field: String, value: Float?) {
        if (value == null) log.remove("$day|$field") else log["$day|$field"] = value
        val o = JSONObject()
        for ((k, v) in log) o.put(k, v.toDouble())
        prefs.edit().putString("log", o.toString()).apply()
    }

    fun rename(value: String) {
        name = value.trim().take(24)
        prefs.edit().putString("name", name).apply()
    }

    fun changeGoalWeight(value: Float?) {
        goalWeight = value
        prefs.edit().putFloat("goalWeight", value ?: 0f).apply()
    }

    /** The most recent weight on or before [day], if any. */
    fun lastWeight(day: String): Float? =
        log.filterKeys { it.endsWith("|weight") && it.substringBefore('|') <= day }.maxByOrNull { it.key }?.value
}
