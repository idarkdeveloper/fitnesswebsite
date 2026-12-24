package io.github.idarkdeveloper.mizan.data

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/*
 * The daily prayer tracker: the rules of the web app's plus.js ("Daily prayers"), ported one for one.
 *
 * The log field "<day>|rt:pray:<prayer>" = 1 prayed, 2 missed, 3 made up later. 1 is the tick the prayer has in
 * Routine, so the two always agree, and it syncs and is backed up like every other tick.
 */

val PRAYERS = listOf("fajr", "dhuhr", "asr", "maghrib", "isha")
const val PRAYED = 1
const val MISSED = 2
const val MADE_UP = 3

private fun field(prayer: String) = "rt:pray:$prayer"

fun Store.prayerMark(day: String, prayer: String): Int? = get(day, field(prayer))?.toInt()
fun Store.setPrayerMark(day: String, prayer: String, mark: Int?) = set(day, field(prayer), mark?.toFloat())
/** Prayed at its time or made up later. */
fun prayerKept(mark: Int?): Boolean = mark == PRAYED || mark == MADE_UP

/** Choose [mark]; choosing what is already chosen clears it ("Made up" sits in Prayed's place). */
fun Store.tapPrayer(day: String, prayer: String, mark: Int) {
    val was = prayerMark(day, prayer)
    setPrayerMark(day, prayer, if (was == mark || (mark == PRAYED && was == MADE_UP)) null else mark)
}

/** Mark the prayers of [day] that have no mark yet as prayed. */
fun Store.prayedTheRest(day: String) = PRAYERS.forEach { if (prayerMark(day, it) == null) setPrayerMark(day, it, PRAYED) }

/** How many of the day's five prayers are prayed or made up. */
fun Store.prayerCount(day: String): Int = PRAYERS.count { prayerKept(prayerMark(day, it)) }

/** Days in a row with all five, up to [today]; today only counts once it is complete. */
fun Store.prayerStreak(today: String = todayKey()): Int {
    var n = 0
    var d = if (prayerCount(today) == 5) today else addDays(today, -1)
    while (prayerCount(d) == 5) { n++; d = addDays(d, -1) }
    return n
}

/** The missed days of each prayer that are still to make up, oldest first. */
fun Store.prayersOwed(): Map<String, List<String>> = logEntries().let { log ->
    PRAYERS.associateWith { p -> log.filter { (k, v) -> v == 2f && k.endsWith("|${field(p)}") }.map { (k, _) -> k.take(10) }.sorted() }
}

/** Is the card on Today: prayer times are set up, or a prayer was marked this week. */
fun Store.tracksPrayers(day: String): Boolean = prayerCfg()?.optBoolean("on") == true ||
    (0L..6L).any { back -> PRAYERS.any { prayerMark(addDays(day, -back), it) != null } }

/** The five times of a day in order (Isha can fall after midnight in summer); null without a place. */
fun Store.prayerTimes(content: Content, day: String, zone: ZoneId = ZoneId.systemDefault()): Map<String, Int>? =
    prayerCfg()?.takeIf { it.has("lat") }?.let { content.prayer.times(LocalDate.parse(day), it, zone) }?.let { t ->
        val maghrib = t.getValue("maghrib"); val isha = t.getValue("isha")
        t + ("isha" to if (isha < maghrib) isha + 1440 else isha)
    }

fun prayerName(content: Content, day: String, prayer: String): String =
    if (prayer == "dhuhr" && LocalDate.parse(day).dayOfWeek == DayOfWeek.FRIDAY) "Jumu'ah" else content.prayer.names.first { it.first == prayer }.second

/** "Asr in 1 h 20 min" at [now] (minutes after midnight); after the last one, how many are done. */
fun Store.nextPrayer(content: Content, day: String, now: Int, zone: ZoneId = ZoneId.systemDefault()): String {
    val t = prayerTimes(content, day, zone)
    val next = t?.let { PRAYERS.firstOrNull { p -> t.getValue(p) > now } } ?: return "${prayerCount(day)} of 5 prayed"
    return "${prayerName(content, day, next)} in ${fastSpan(t.getValue(next) - now)}"
}
