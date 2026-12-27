package io.github.idarkdeveloper.mizan.data

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * When German shops are open: closed on Sundays, on the public holidays all states share, and on those of the
 * state [land] (hprofile.land, chosen under Profile; "" for none). The same rules as the web
 * app's shops.js (ShopsTest compares them). Next week's plan is out the day before the week's last shopping day:
 * usually Friday, earlier when Friday or Saturday is a holiday. Days of the week count from Monday = 0.
 */
class Shops(private val land: String = "") {
    private val LocalDate.idx get() = dayOfWeek.value - 1
    private val LocalDate.monday get() = minusDays(idx.toLong())
    private val LocalDate.weekday get() = dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)

    /** Easter Sunday (Gregorian). */
    private fun easter(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100; val d = b / 4; val e = b % 4; val f = (b + 8) / 25; val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30; val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        val n = h + l - 7 * m + 114
        return LocalDate.of(y, n / 31, n % 31 + 1)
    }

    private fun holiday(d: LocalDate) = d.monthValue to d.dayOfMonth in FIXED || easter(d.year).let { e -> MOVING.any { e.plusDays(it) == d } } || local(d)
    private fun local(d: LocalDate): Boolean = land in LANDS && (
        land in LOCAL[d.monthValue to d.dayOfMonth].orEmpty() || (land in CORPUS_CHRISTI && easter(d.year).plusDays(60) == d) ||
            (land == "SN" && d.idx == 2 && d.monthValue == 11 && d.dayOfMonth in 16..22))      // Repentance Day: the Wednesday before 23 November
    fun closed(d: LocalDate): Boolean = d.idx == 6 || holiday(d)

    /** The last shopping day of the week of [d]: 5 (Saturday) unless that is a holiday. */
    fun lastIdx(d: LocalDate): Int { var i = 5; while (i > 0 && closed(d.monday.plusDays(i.toLong()))) i--; return i }

    /** 1 once next week's plan is out (Friday to Sunday in most weeks), else 0. */
    fun week(d: LocalDate): Int = if (d.idx >= lastIdx(d) - 1) 1 else 0

    /** The reminder's day ([day]: 0 = Sunday) in the week of [d]: Friday and Saturday move forward with the last shopping day. */
    fun remindIdx(d: LocalDate, day: Int): Int { val r = (day + 6) % 7; return if (r == 4 || r == 5) maxOf(0, r - (5 - lastIdx(d))) else r }

    private fun nextOpen(from: LocalDate): LocalDate { var d = from; while (closed(d)) d = d.plusDays(1); return d }

    /** Days Today keeps the reminder up: until the last shopping day, and after holidays until the shops have opened again. */
    fun stays(d: LocalDate, day: Int): Boolean {
        val last = lastIdx(d)
        if (d.idx > remindIdx(d, day) && d.idx <= (if (last < 5) 6 else 5)) return true
        return lastIdx(d.monday.minusDays(1)) < 5 && !d.isAfter(nextOpen(d.monday))
    }

    private fun early(d: LocalDate) = if (d.monthValue == 12 && (d.dayOfMonth == 24 || d.dayOfMonth == 31)) " Many close around 14:00 on ${d.dayOfMonth} December." else ""

    /** When to shop, seen from [d]; "" on an ordinary day. */
    fun advice(d: LocalDate): String {
        val t = d.plusDays(1); val open = nextOpen(d)
        if (closed(d)) return if (open == t) "Shops are closed today, so shop tomorrow.${early(t)}" else "Shops are closed until ${open.weekday}, so shop then.${early(open)}"
        fun run(x: LocalDate) = if (closed(x.plusDays(1))) nextOpen(x) else null        // first open day after a closure that starts at x
        if (closed(t)) return "${run(t)?.let { "Shops are closed from tomorrow until ${it.weekday}" } ?: "Shops are closed tomorrow"}, so shop today.${early(d)}"
        val u = t.plusDays(1)
        if (closed(u)) return "Shop tomorrow: shops are closed ${run(u)?.let { "after that until ${it.weekday}" } ?: "on ${u.weekday}"}.${early(t)}"
        return if (closed(d.minusDays(1)) && closed(d.minusDays(2))) "Shops are open again today.${early(d)}" else ""
    }

    companion object {
        private val FIXED = setOf(1 to 1, 5 to 1, 10 to 3, 12 to 25, 12 to 26)
        private val MOVING = longArrayOf(-2, 1, 39, 50)             // Good Friday, Easter Monday, Ascension Day, Whit Monday

        /* Holidays only some states have, as the law stands in 2026. Those of single towns are not here (Augsburg on 8 August, Corpus
           Christi in parts of Saxony and Thuringia); 15 August is one in most Bavarian towns but not all, so Bavaria is listed twice. */
        val LANDS = linkedMapOf(
            "BW" to "Baden-Württemberg",
            "BY" to "Bavaria",
            "BYA" to "Bavaria, where 15 August is a holiday",
            "BE" to "Berlin",
            "BB" to "Brandenburg",
            "HB" to "Bremen",
            "HH" to "Hamburg",
            "HE" to "Hesse",
            "MV" to "Mecklenburg-Vorpommern",
            "NI" to "Lower Saxony",
            "NW" to "North Rhine-Westphalia",
            "RP" to "Rhineland-Palatinate",
            "SL" to "Saarland",
            "SN" to "Saxony",
            "ST" to "Saxony-Anhalt",
            "SH" to "Schleswig-Holstein",
            "TH" to "Thuringia",
        )
        private val LOCAL = mapOf(
            (1 to 6) to setOf("BW", "BY", "BYA", "ST"), (3 to 8) to setOf("BE", "MV"), (8 to 15) to setOf("BYA", "SL"), (9 to 20) to setOf("TH"),
            (10 to 31) to setOf("BB", "HB", "HH", "MV", "NI", "SN", "ST", "SH", "TH"), (11 to 1) to setOf("BW", "BY", "BYA", "NW", "RP", "SL"),
        )
        private val CORPUS_CHRISTI = setOf("BW", "BY", "BYA", "HE", "NW", "RP", "SL")
    }
}

/** The shops where you live: with the holidays of the state chosen under Profile. */
val Store.shops: Shops get() = Shops(hp().str("land"))
