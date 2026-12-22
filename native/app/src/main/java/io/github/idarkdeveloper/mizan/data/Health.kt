package io.github.idarkdeveloper.mizan.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.Period
import java.time.ZoneId
import java.time.LocalDate
import java.time.LocalDateTime

/** One sleep session: when it ended, how long it was, and the minutes of each stage with whether you were asleep in it. */
data class SleepSpan(val end: LocalDateTime, val minutes: Long, val stages: List<Pair<Long, Boolean>> = emptyList())

/** Minutes asleep per day you woke up, as the web app counts them: with stages the awake ones are left out; sessions add up. */
fun sleepByDay(spans: List<SleepSpan>): Map<LocalDate, Long> = spans.mapNotNull { s ->
    val staged = s.stages.filter { it.second }.sumOf { it.first }
    val minutes = if (staged > 0) staged else s.minutes
    if (minutes in 1 until 24 * 60) s.end.toLocalDate() to minutes else null
}.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }

/**
 * Health Connect: reads the last 14 days of steps, sleep, weight and body fat (from Samsung Health, a Galaxy Watch or
 * any other app that writes there). Read only; nothing is written to Health Connect.
 */
object Health {
    private const val DAYS = 14L
    val permissions = setOf(
        HealthPermission.getReadPermission(StepsRecord::class), HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class), HealthPermission.getReadPermission(BodyFatRecord::class))

    private val AWAKE = setOf(SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED)

    fun available(context: Context) = runCatching { HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE }.getOrDefault(false)

    /**
     * A number you typed on this phone is never replaced (mark 2). Empty fields and ones Health Connect filled earlier
     * (mark 1) are. A number that came from your account has no mark: it is usually an earlier reading from the other
     * app, so steps and sleep follow Health Connect when it has more; weight and body fat are left alone.
     */
    fun put(store: Store, day: String, field: String, v: Float) {
        val now = store.get(day, field); val mark = store.get(day, "hc:$field")
        val mine = now == null || mark == 1f || (mark == null && (field == "steps" || field == "sleep") && v > now)
        if (!mine) return
        if (now != v) store.set(day, field, v)
        if (mark != 1f) store.set(day, "hc:$field", 1f)
    }

    /** Copy the numbers into the daily log. Returns what was found for today, e.g. "6,240 steps, 7 h 10 min sleep", or null. */
    suspend fun read(context: Context, store: Store): String? = runCatching {
        if (!available(context)) return null
        val client = HealthConnectClient.getOrCreate(context)
        val granted = client.permissionController.getGrantedPermissions()
        val today = LocalDate.now(); val first = today.minusDays(DAYS - 1); val zone = ZoneId.systemDefault()
        val found = mutableListOf<String>()
        fun day(t: Instant) = t.atZone(zone).toLocalDate()
        val span = TimeRangeFilter.between(first.atStartOfDay(), LocalDateTime.now())
        // each kind on its own, so one that fails does not lose the others
        if (HealthPermission.getReadPermission(StepsRecord::class) in granted) runCatching {
            client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(StepsRecord.COUNT_TOTAL), span, Period.ofDays(1))).forEach { b ->
                val steps = b.result[StepsRecord.COUNT_TOTAL] ?: 0L
                if (steps > 0) {
                    put(store, b.startTime.toLocalDate().toString(), "steps", steps.toFloat())
                    if (b.startTime.toLocalDate() == today) found += "%,d steps".format(java.util.Locale.UK, steps)
                }
            }
        }
        if (HealthPermission.getReadPermission(SleepSessionRecord::class) in granted) runCatching {
            val night = TimeRangeFilter.between(first.minusDays(1).atStartOfDay(), LocalDateTime.now())
            val sessions = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, night, pageSize = 500)).records.map { r ->
                SleepSpan(r.endTime.atZone(zone).toLocalDateTime(), Duration.between(r.startTime, r.endTime).toMinutes(),
                    r.stages.map { Duration.between(it.startTime, it.endTime).toMinutes() to (it.stage !in AWAKE) })
            }
            sleepByDay(sessions).filterKeys { it >= first }.forEach { (d, minutes) ->
                put(store, d.toString(), "sleep", minutes.toFloat())
                if (d == today) found += "${minutes / 60} h ${minutes % 60} min sleep"
            }
        }
        if (HealthPermission.getReadPermission(WeightRecord::class) in granted) runCatching {
            client.readRecords(ReadRecordsRequest(WeightRecord::class, span, pageSize = 500)).records.groupBy { day(it.time) }.forEach { (d, list) ->
                val kg = Math.round(list.maxBy { it.time }.weight.inKilograms * 10) / 10f
                if (kg > 20 && kg < 400) { put(store, d.toString(), "weight", kg); if (d == today) found += "$kg kg" }
            }
        }
        if (HealthPermission.getReadPermission(BodyFatRecord::class) in granted) runCatching {
            client.readRecords(ReadRecordsRequest(BodyFatRecord::class, span, pageSize = 500)).records.groupBy { day(it.time) }.forEach { (d, list) ->
                val percent = Math.round(list.maxBy { it.time }.percentage.value * 10) / 10f
                if (percent in 3f..70f) put(store, d.toString(), "bodyfat", percent)
            }
        }
        found.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }.getOrNull()
}
