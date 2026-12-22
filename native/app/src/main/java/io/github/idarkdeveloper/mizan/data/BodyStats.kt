package io.github.idarkdeveloper.mizan.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Every logged value of one field up to [to], by day (the web app's series()). */
fun Store.series(field: String, days: Int, to: LocalDate): List<Pair<LocalDate, Float>> =
    (days - 1 downTo 0).mapNotNull { i -> val d = to.minusDays(i.toLong()); get(d.toString(), field)?.let { d to it } }

/** Mean of the weigh-ins in the 7 days ending on [day] (smooths daily water swings). */
fun average7(weights: Map<LocalDate, Float>, day: LocalDate): Float? =
    (0L..6L).mapNotNull { weights[day.minusDays(it)] }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

/** Weekly change from a least-squares line over the last 4 weeks; needs 3+ weigh-ins over 7+ days. */
fun weeklyRate(weights: Map<LocalDate, Float>, day: LocalDate): Float? {
    val s = weights.filterKeys { !it.isAfter(day) && !it.isBefore(day.minusDays(27)) }.toSortedMap().toList()
    if (s.size < 3) return null
    val xs = s.map { ChronoUnit.DAYS.between(s[0].first, it.first).toDouble() }
    if (xs.last() < 7) return null
    val mx = xs.average(); val my = s.map { it.second.toDouble() }.average()
    var num = 0.0; var den = 0.0
    xs.forEachIndexed { i, x -> num += (x - mx) * (s[i].second - my); den += (x - mx) * (x - mx) }
    return if (den == 0.0) null else (num / den * 7).toFloat()
}
