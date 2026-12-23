package io.github.idarkdeveloper.mizan.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Period
import java.time.ZoneId
import java.util.Locale

/** One sleep session: when it ended, how long it was, and the minutes of each stage with whether you were asleep in it. */
data class SleepSpan(val end: LocalDateTime, val minutes: Long, val stages: List<Pair<Long, Boolean>> = emptyList())

/** A weight or body fat reading. */
data class HealthReading(val at: LocalDateTime, val value: Double)

/** A watch workout: when it started and how long it lasted. */
data class WorkoutSpan(val start: LocalDateTime, val minutes: Long)

/** Minutes asleep per day you woke up, as the web app counts them: with stages the awake ones are left out; sessions add up. */
fun sleepByDay(spans: List<SleepSpan>): Map<LocalDate, Long> = spans.mapNotNull { s ->
    val minutes = asleep(s)
    if (minutes in 1 until 24 * 60) s.end.toLocalDate() to minutes else null
}.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }

private fun asleep(s: SleepSpan): Long = s.stages.filter { it.second }.sumOf { it.first }.takeIf { it > 0 } ?: s.minutes

/**
 * Daily totals from Health Connect's buckets (start of the bucket, amount): counted on the day the bucket starts,
 * today's unfinished bucket included. Empty days and days before [first] are left out.
 */
fun dailyTotals(buckets: List<Pair<LocalDateTime, Double>>, first: LocalDate): Map<LocalDate, Long> =
    buckets.groupBy({ it.first.toLocalDate() }, { it.second })
        .filterKeys { it >= first }.mapValues { Math.round(it.value.sum()) }.filterValues { it > 0 }

/** The latest reading of each day. */
fun latestPerDay(readings: List<HealthReading>): Map<LocalDate, Double> =
    readings.groupBy { it.at.toLocalDate() }.mapValues { (_, list) -> list.maxBy { it.at }.value }

/** The kinds of data read, under the web app's names (`HC_READ` and `bodyFat`). */
enum class HealthKind(val type: String, val label: String) {
    STEPS("steps", "Steps"), SLEEP("sleep", "Sleep"), WEIGHT("weight", "Weight"), BODY_FAT("bodyFat", "Body fat"),
    CALORIES("calories", "Active calories"), WORKOUTS("workouts", "Workouts");

    val permission: String
        get() = HealthPermission.getReadPermission(
            when (this) {
                STEPS -> StepsRecord::class
                SLEEP -> SleepSessionRecord::class
                WEIGHT -> WeightRecord::class
                BODY_FAT -> BodyFatRecord::class
                CALORIES -> ActiveCaloriesBurnedRecord::class
                WORKOUTS -> ExerciseSessionRecord::class
            },
        )
}

/** What Mizan needs from Health Connect. An interface so tests can stand in for the phone. */
interface HealthSource {
    suspend fun granted(): Set<String>
    /** Step totals per day: (start of the day's bucket, steps), from [first] up to [now]. */
    suspend fun steps(first: LocalDate, now: LocalDateTime): List<Pair<LocalDateTime, Double>>
    suspend fun sleep(first: LocalDate, now: LocalDateTime): List<SleepSpan>
    suspend fun weight(first: LocalDate, now: LocalDateTime): List<HealthReading>
    suspend fun bodyFat(first: LocalDate, now: LocalDateTime): List<HealthReading>
    /** Active kilocalories per day. */
    suspend fun calories(first: LocalDate, now: LocalDateTime): List<Pair<LocalDateTime, Double>>
    suspend fun workouts(first: LocalDate, now: LocalDateTime): List<WorkoutSpan>
}

/** The real thing. */
class ConnectSource(private val client: HealthConnectClient) : HealthSource {
    private val zone = ZoneId.systemDefault()
    private fun local(t: Instant) = LocalDateTime.ofInstant(t, zone)
    private fun span(first: LocalDate, now: LocalDateTime) = TimeRangeFilter.between(first.atStartOfDay(), now)

    private suspend inline fun <reified T : Record> all(range: TimeRangeFilter): List<T> {
        val out = mutableListOf<T>(); var page: String? = null
        do {
            val answer = client.readRecords(ReadRecordsRequest(T::class, range, pageSize = 500, pageToken = page))
            out += answer.records; page = answer.pageToken
        } while (!page.isNullOrEmpty() && out.size < 5000)
        return out
    }

    override suspend fun granted(): Set<String> = client.permissionController.getGrantedPermissions()

    override suspend fun steps(first: LocalDate, now: LocalDateTime) =
        client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(StepsRecord.COUNT_TOTAL), span(first, now), Period.ofDays(1)))
            .map { it.startTime to (it.result[StepsRecord.COUNT_TOTAL] ?: 0L).toDouble() }

    override suspend fun sleep(first: LocalDate, now: LocalDateTime) =
        all<SleepSessionRecord>(span(first.minusDays(1), now)).map { r ->
            SleepSpan(local(r.endTime), Duration.between(r.startTime, r.endTime).toMinutes(),
                r.stages.map { Duration.between(it.startTime, it.endTime).toMinutes() to (it.stage !in AWAKE) })
        }

    override suspend fun weight(first: LocalDate, now: LocalDateTime) =
        all<WeightRecord>(span(first, now)).map { HealthReading(local(it.time), it.weight.inKilograms) }

    override suspend fun bodyFat(first: LocalDate, now: LocalDateTime) =
        all<BodyFatRecord>(span(first, now)).map { HealthReading(local(it.time), it.percentage.value) }

    override suspend fun calories(first: LocalDate, now: LocalDateTime) =
        client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), span(first, now), Period.ofDays(1)))
            .map { it.startTime to (it.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0) }

    override suspend fun workouts(first: LocalDate, now: LocalDateTime) =
        all<ExerciseSessionRecord>(span(first, now)).map { WorkoutSpan(local(it.startTime), Math.round(Duration.between(it.startTime, it.endTime).seconds / 60.0)) }

    private companion object {
        val AWAKE = setOf(SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED)
    }
}

/**
 * Health Connect: reads the last 14 days of steps, sleep, weight, body fat, active calories and workouts (from Samsung
 * Health, a Galaxy Watch or any other app that writes there). Read only; nothing is written to Health Connect.
 *
 * What was last read is kept on this phone only ([Store.healthState], the web app's `state.health`, never synced):
 * `last`, `denied`, `sleepErr`, `sleepLast` {start, end, mins}, `fatLast`, `day` {date: {kcal, workouts, min}},
 * plus this app's `kinds` {type: {state, error, today}}, `error` and `changed` for the Health Connect screen.
 */
object Health {
    private const val DAYS = 14L
    /** The web app re-reads when you come back to it and the last read is older than this. */
    private const val STALE_MILLIS = 5 * 60_000L

    val permissions: Set<String> get() = HealthKind.entries.map { it.permission }.toSet()

    fun available(context: Context) = runCatching { HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE }.getOrDefault(false)

    /**
     * A number you typed on this phone is never replaced (mark 2). Empty fields and ones Health Connect filled earlier
     * (mark 1) are. A number that came from your account has no mark: it is usually an earlier reading from the other
     * app, so steps and sleep follow Health Connect when it has more; weight and body fat are left alone.
     * True when the number in the log changed.
     */
    fun put(store: Store, day: String, field: String, v: Float): Boolean {
        val now = store.get(day, field); val mark = store.get(day, "hc:$field")
        val mine = now == null || mark == 1f || (mark == null && (field == "steps" || field == "sleep") && v > now)
        if (!mine) return false
        if (now != v) store.set(day, field, v)
        if (mark != 1f) store.set(day, "hc:$field", 1f)
        return now != v
    }

    fun stale(store: Store, now: Instant = Instant.now()): Boolean {
        val kinds = store.healthState.optJSONObject("kinds")
        if (store.healthState.optString("error").isNotEmpty() || HealthKind.entries.any { kinds?.optJSONObject(it.type)?.optString("state") == "error" }) return true   // it failed: try again
        val last = store.healthState.optString("last").takeIf { it.isNotEmpty() }?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return true
        return Duration.between(last, now).toMillis().let { it > STALE_MILLIS || it < 0 }
    }

    private val lock = Mutex()

    /**
     * Read if you are connected: always with [force], otherwise only when the last read is over five minutes old (or
     * was yesterday). Returns what there is to say about it, or null when nothing was read.
     */
    suspend fun refresh(context: Context, store: Store, force: Boolean = false): String? {
        if (!store.healthConnected || !available(context)) return null
        return lock.withLock {
            if (!force && !stale(store)) return@withLock null
            val source = try { ConnectSource(HealthConnectClient.getOrCreate(context)) }
            catch (e: Exception) { keepError(store, message(e)); return@withLock "Health Connect: ${message(e)}" }
            sync(source, store)
        }
    }

    private fun message(e: Throwable): String = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName

    private fun keepError(store: Store, error: String) = store.changeHealthState(SyncCore.copyObj(store.healthState).put("error", error))

    private fun thousands(n: Long) = "%,d".format(Locale.UK, n)

    /**
     * Copy the last 14 days into the daily log, each kind on its own so one that fails or is not allowed does not lose
     * the others, and keep what happened for the screen. Returns the sentence the web app shows after "Sync now".
     */
    suspend fun sync(source: HealthSource, store: Store, now: LocalDateTime = LocalDateTime.now()): String {
        val today = now.toLocalDate(); val first = today.minusDays(DAYS - 1)
        val granted = try { source.granted() } catch (e: CancellationException) { throw e }
        catch (e: Exception) { keepError(store, message(e)); return "Health Connect: ${message(e)}" }

        val before = store.healthState
        val kinds = JSONObject(); val denied = JSONArray()
        var changed = 0
        val day = SyncCore.copyObj(before.optJSONObject("day"))
        fun dayPart(d: LocalDate) = day.optJSONObject(d.toString()) ?: JSONObject().also { day.put(d.toString(), it) }
        /** A fresh answer for some fields of the watch's days replaces what was there. */
        fun forget(vararg fields: String) { for (k in day.keys().asSequence().toList()) day.optJSONObject(k)?.let { o -> fields.forEach(o::remove) } }
        var sleepLast = before.optJSONObject("sleepLast"); var fatLast = before.optString("fatLast"); var sleepErr = ""

        /** A number for the log: kept, and if you typed your own for today, both are reported. */
        fun log(d: LocalDate, field: String, v: Float, answer: JSONObject, show: (Float) -> String) {
            if (put(store, d.toString(), field, v)) changed++
            if (d != today) return
            answer.put("today", show(v))
            store.get(d.toString(), field)?.takeIf { it != v }?.let { answer.put("kept", show(it)) }
        }

        for (kind in HealthKind.entries) {
            val answer = JSONObject(); kinds.put(kind.type, answer)
            if (kind.permission !in granted) {
                denied.put(kind.type); answer.put("state", "denied")
                if (kind == HealthKind.CALORIES) forget("kcal")
                if (kind == HealthKind.WORKOUTS) forget("workouts", "min")
                continue
            }
            try {
                when (kind) {
                    HealthKind.STEPS -> dailyTotals(source.steps(first, now), first).forEach { (d, n) ->
                        log(d, "steps", n.toFloat(), answer) { "${thousands(it.toLong())} steps" }
                    }
                    HealthKind.SLEEP -> {
                        val spans = source.sleep(first, now)
                        sleepLast = spans.filter { asleep(it) in 1 until 24 * 60 }.maxByOrNull { it.end }?.let {
                            JSONObject().put("start", instant(it.end.minusMinutes(it.minutes))).put("end", instant(it.end)).put("mins", asleep(it))
                        }
                        sleepByDay(spans).filterKeys { it >= first }.forEach { (d, minutes) ->
                            log(d, "sleep", minutes.toFloat(), answer) { "${it.toInt() / 60} h ${it.toInt() % 60} min" }
                        }
                    }
                    HealthKind.WEIGHT -> latestPerDay(source.weight(first, now)).forEach { (d, v) ->
                        val kg = Math.round(v * 10) / 10f
                        if (kg > 20 && kg < 400) log(d, "weight", kg, answer) { "$it kg" }
                    }
                    HealthKind.BODY_FAT -> latestPerDay(source.bodyFat(first, now)).entries.sortedBy { it.key }.forEach { (d, v) ->
                        fatLast = maxOf(fatLast, d.toString())
                        val percent = Math.round(v * 10) / 10f
                        if (percent in 3f..70f) log(d, "bodyfat", percent, answer) { "$it%" }
                    }
                    HealthKind.CALORIES -> {
                        val totals = dailyTotals(source.calories(first, now), first)
                        forget("kcal")
                        totals.forEach { (d, n) -> dayPart(d).put("kcal", n) }
                        totals[today]?.let { answer.put("today", "${thousands(it)} active kcal") }
                    }
                    HealthKind.WORKOUTS -> {
                        val list = source.workouts(first, now).filter { it.start.toLocalDate() >= first }.groupBy { it.start.toLocalDate() }
                        forget("workouts", "min")
                        list.forEach { (d, w) -> dayPart(d).put("workouts", w.size).put("min", w.sumOf { it.minutes }) }
                        list[today]?.let { w -> answer.put("today", "${w.size} ${if (w.size == 1) "workout" else "workouts"}, ${w.sumOf { it.minutes }} min") }
                    }
                }
                answer.put("state", "ok")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                answer.put("state", "error").put("error", message(e))
                if (kind == HealthKind.SLEEP) sleepErr = message(e)
            }
        }
        for (k in day.keys().asSequence().toList()) if (k < first.toString() || (day.optJSONObject(k)?.length() ?: 0) == 0) day.remove(k)

        val state = JSONObject().put("last", instant(now)).put("kinds", kinds).put("denied", denied).put("day", day)
            .put("sleepErr", sleepErr).put("changed", changed)
        sleepLast?.let { state.put("sleepLast", it) }
        if (fatLast.isNotEmpty()) state.put("fatLast", fatLast)
        store.changeHealthState(state)

        val answered = HealthKind.entries.count { kinds.getJSONObject(it.type).optString("state") == "ok" }
        return when {
            answered == 0 -> "Could not read Health Connect. Check its permissions."
            HealthKind.SLEEP.permission !in granted -> "Sleep is not allowed yet. Tap \"Allow sleep\"."
            changed > 0 -> "Updated $changed ${if (changed == 1) "entry" else "entries"} from Health Connect"
            else -> "Up to date with Health Connect"
        }
    }

    private fun instant(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toString()

    /** Stop using Health Connect: what was already in the log stays; the watch's workouts and calories go. */
    fun stop(store: Store) {
        store.changeHealth(false)
        store.changeHealthState(null)
    }
}

/** What the watch recorded on [day]: "1 workout, 42 min · 310 active kcal", or empty. */
fun Store.watchText(day: String): String {
    val x = healthState.optJSONObject("day")?.optJSONObject(day) ?: return ""
    val n = x.optInt("workouts"); val kcal = x.optInt("kcal")
    return listOfNotNull(
        if (n > 0) "$n ${if (n == 1) "workout" else "workouts"}, ${x.optInt("min")} min" else null,
        if (kcal > 0) "${"%,d".format(Locale.UK, kcal)} active kcal" else null,
    ).joinToString(" · ")
}

/** Kinds the last read was not allowed to see (web names). */
fun Store.healthDenied(): Set<String> = healthState.optJSONArray("denied")?.let { a -> (0 until a.length()).map { a.optString(it) }.toSet() }.orEmpty()
