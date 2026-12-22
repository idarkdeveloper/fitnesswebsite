package io.github.idarkdeveloper.mizan.data

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Health Connect: reads today's steps, last night's sleep and your latest weight (from Samsung Health,
 * a Galaxy Watch or any other app that writes there). Read only; nothing is written to Health Connect.
 */
object Health {
    val permissions = setOf(
        HealthPermission.getReadPermission(StepsRecord::class), HealthPermission.getReadPermission(SleepSessionRecord::class), HealthPermission.getReadPermission(WeightRecord::class))

    fun available(context: Context) = runCatching { HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE }.getOrDefault(false)

    /** Copy today's numbers into the daily log. Returns what was found, e.g. "6,240 steps, 7 h 10 min sleep", or null if nothing or no permission. */
    suspend fun read(context: Context, store: Store): String? = runCatching {
        if (!available(context)) return null
        val client = HealthConnectClient.getOrCreate(context)
        val granted = client.permissionController.getGrantedPermissions()
        val today = LocalDate.now(); val day = today.toString(); val found = mutableListOf<String>()
        // A number you typed yourself is never replaced: only empty fields, or ones Health Connect filled earlier (marked "hc:<field>").
        fun put(field: String, v: Float) { if (store.get(day, field) == null || store.get(day, "hc:$field") == 1f) { store.set(day, field, v); store.set(day, "hc:$field", 1f) } }
        if (HealthPermission.getReadPermission(StepsRecord::class) in granted) {
            val steps = client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(today.atStartOfDay(), LocalDateTime.now())))[StepsRecord.COUNT_TOTAL]
            if (steps != null && steps > 0) { put("steps", steps.toFloat()); found += "%,d steps".format(java.util.Locale.UK, steps) }
        }
        if (HealthPermission.getReadPermission(SleepSessionRecord::class) in granted) {
            val night = TimeRangeFilter.between(today.minusDays(1).atTime(LocalTime.of(18, 0)), today.atTime(LocalTime.of(14, 0)))
            val sleep: Duration? = client.aggregate(AggregateRequest(setOf(SleepSessionRecord.SLEEP_DURATION_TOTAL), night))[SleepSessionRecord.SLEEP_DURATION_TOTAL]
            if (sleep != null && sleep.toMinutes() > 0) { put("sleep", sleep.toMinutes().toFloat()); found += "${sleep.toHours()} h ${sleep.toMinutes() % 60} min sleep" }
        }
        if (HealthPermission.getReadPermission(WeightRecord::class) in granted) {
            val last = client.readRecords(ReadRecordsRequest(WeightRecord::class, TimeRangeFilter.between(today.minusDays(30).atStartOfDay(), LocalDateTime.now()))).records.maxByOrNull { it.time }
            if (last != null && last.time.atZone(java.time.ZoneId.systemDefault()).toLocalDate() == today) {
                val kg = Math.round(last.weight.inKilograms * 10) / 10f; put("weight", kg); found += "$kg kg"
            }
        }
        found.takeIf { it.isNotEmpty() }?.joinToString(", ")
    }.getOrNull()
}
