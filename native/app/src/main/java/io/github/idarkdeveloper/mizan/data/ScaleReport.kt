package io.github.idarkdeveloper.mizan.data

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/*
 * Reading a smart scale's report card, the web app's app.js "Share to Mizan" section: the lines of text the phone
 * found in the image, with where they are, are paired label by number. Ported rule for rule; ShareTest checks it
 * against what the web app's own function answers (src/test/resources/web-scale.json).
 */

/** One line of recognised text and its box in the image (the web shell's { t, x, y, w, h }). */
data class ScaleLine(val t: String, val x: Int, val y: Int, val w: Int, val h: Int) {
    val cy get() = y + h / 2.0
    val right get() = x + w
}

/** The report's date and the numbers found, by hlog field, in the web app's order. */
data class ScaleRead(val day: String, val vals: Map<String, Double>) {
    /** Enough to open the editor: one of the four main numbers, or at least two others. */
    val usable get() = vals.isNotEmpty() && (listOf("weight", "bodyfat", "muscle", "visceral").any { it in vals } || vals.size >= 2)
}

private fun re(p: String) = Regex(p, RegexOption.IGNORE_CASE)

private class Label(val field: String, val label: Regex, val not: Regex? = null)

private val SCALE_LABELS = listOf(
    Label("weight", re("^weight\\b"), re("control|ideal|target|goal|free|standard")),
    Label("bodyfat", re("^body\\s*fat\\b"), re("mass|weight")),
    Label("muscle", re("^muscle\\s*mass\\b")),
    Label("visceral", re("^visceral\\s*fat\\b")),
    Label("bmi", re("^bmi\\b")),
    Label("ffm", re("^fat[-\\s]?free\\s*(body\\s*)?(weight|mass)\\b")),
    Label("subfat", re("^subcutaneous\\s*fat\\b")),
    Label("bodywater", re("^body\\s*water\\b")),
    Label("skeletal", re("^skeletal\\s*muscle\\b")),
    Label("bone", re("^bone\\s*mass\\b")),
    Label("protein", re("^protein\\b")),
    Label("bmr", re("^(bmr\\b|basal\\s*metabol\\w*)")),
    Label("metage", re("^(metabolic|body)\\s*age\\b")),
)

/** The web app's COMP_LIMITS: what a believable value is. */
private val SCALE_LIMITS: Map<String, Pair<Double, Double>> = mapOf(
    "weight" to (30.0 to 350.0), "bodyfat" to (3.0 to 70.0), "muscle" to (10.0 to 200.0), "visceral" to (1.0 to 60.0),
    "bmi" to (10.0 to 80.0), "ffm" to (20.0 to 250.0), "subfat" to (2.0 to 60.0), "bodywater" to (20.0 to 80.0), "skeletal" to (10.0 to 70.0),
    "bone" to (0.5 to 10.0), "protein" to (5.0 to 35.0), "bmr" to (500.0 to 5000.0), "metage" to (10.0 to 100.0),
)

private val WHOLE = setOf("visceral", "bmr", "metage")
private val THOUSANDS = Regex("(\\d)[.,](\\d{3})(?!\\d)")
private val NUMBER = Regex("(\\d{1,4})(?:[.,]\\s?(\\d{1,2}))?(?!\\d)")
private val POUNDS = re("\\d\\s*lbs?\\b")

/** First number in a piece of report text, in kg when the text gives pounds. */
private fun scaleNum(raw: String, f: String): Double? {
    val text = if (f == "bmr") THOUSANDS.replaceFirst(raw, "$1$2") else raw     // 1,957 kcal
    val m = NUMBER.find(text) ?: return null
    var v = (m.groupValues[1] + if (m.groupValues[2].isNotEmpty()) "." + m.groupValues[2] else "").toDouble()
    if (f in listOf("weight", "muscle", "ffm", "bone") && POUNDS.containsMatchIn(text)) v *= 0.45359237
    return v
}

/* A report can show the same thing twice, once in kg and once in % (Renpho: "Body Water 53.53 kg" at the top,
   "Body Water 47.5 %" in the list). Take only the number whose unit fits the field; no unit is fine. */
private val PERCENT_FIELDS = setOf("bodyfat", "subfat", "bodywater", "skeletal", "protein")
private val MASS_FIELDS = setOf("weight", "muscle", "ffm", "bone")
private val HAS_MASS = re("\\d\\s*(kg|lbs?)\\b")
private val HAS_PERCENT = Regex("\\d\\s*%")
private fun unitOk(f: String, text: String) = when (f) {
    in PERCENT_FIELDS -> !HAS_MASS.containsMatchIn(text)
    in MASS_FIELDS -> !HAS_PERCENT.containsMatchIn(text)
    else -> true
}

private const val MONTHS = "jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec"

/** The date printed on the report, as a day key; today when there is none or it lies in the future. */
fun scaleDay(text: String, today: LocalDate = LocalDate.now()): String {
    fun month(w: String) = MONTHS.split('|').indexOf(w.lowercase().take(3))
    // As JavaScript's new Date(y, m, d): a day or month past the end rolls over.
    fun date(y: String, m: Int, d: String) = LocalDate.of(y.toInt(), 1, 1).plusMonths(m.toLong()).plusDays(d.toLong() - 1)
    val found = re("\\b(\\d{1,2})\\s+($MONTHS)[a-z]*\\.?,?\\s+(20\\d{2})\\b").find(text)?.let { date(it.groupValues[3], month(it.groupValues[2]), it.groupValues[1]) }
        ?: re("\\b($MONTHS)[a-z]*\\.?\\s+(\\d{1,2}),?\\s+(20\\d{2})\\b").find(text)?.let { date(it.groupValues[3], month(it.groupValues[1]), it.groupValues[2]) }
        ?: Regex("\\b(20\\d{2})[-/.](\\d{1,2})[-/.](\\d{1,2})\\b").find(text)?.let { date(it.groupValues[1], it.groupValues[2].toInt() - 1, it.groupValues[3]) }
    return (if (found != null && !found.isAfter(today)) found else today).toString()
}

/** The web app's readScaleReport. */
fun readScaleReport(lines: List<ScaleLine>, today: LocalDate = LocalDate.now()): ScaleRead {
    val all = lines.map { it.copy(t = it.t.trim()) }
    val vals = LinkedHashMap<String, Double>()
    for (entry in SCALE_LABELS) {
        val f = entry.field
        val (low, high) = SCALE_LIMITS.getValue(f)
        fun ok(v: Double?) = v != null && v >= low && v <= high
        val hits = all.filter { entry.label.containsMatchIn(it.t) && entry.not?.containsMatchIn(it.t) != true }.sortedByDescending { it.y }   // lowest on the page first
        for (hit in hits) {
            fun pick(list: List<ScaleLine>): Double? = list.firstNotNullOfOrNull { l -> scaleNum(l.t, f)?.takeIf { ok(it) } }
            // 1. the number sits in the same line of text, after the label
            var v = if (unitOk(f, hit.t)) scaleNum(entry.label.replaceFirst(hit.t, ""), f) else null
            // 2. or in the text to the right at the same height; 3. or directly under the label;
            // 4. or to the right in a taller row (Renpho puts an "Over" chip under the label and centres the number
            //    on both): look a little above and well below, and take the number closest in height.
            val right = all.filter { l -> l !== hit && l.x >= hit.x + hit.w * 0.6 && l.t.any { it.isDigit() } && unitOk(f, l.t) }.sortedBy { abs(it.cy - hit.cy) }
            if (!ok(v)) v = pick(right.filter { abs(it.cy - hit.cy) < max(it.h, hit.h) * 0.8 })
            if (!ok(v)) v = pick(all.filter { l ->
                l !== hit && l.y > hit.cy && l.y < hit.y + hit.h * 2.6 && l.x < hit.right && l.right > hit.x && l.t.trimStart().firstOrNull()?.isDigit() == true && unitOk(f, l.t)
            }.sortedBy { it.y }.take(1))
            if (!ok(v)) v = pick(right.filter { it.cy > hit.y - hit.h * 0.6 && it.cy < hit.y + hit.h * 2.6 })
            if (ok(v)) {
                vals[f] = if (f in WHOLE) floor(v!! + 0.5) else floor(v!! * 10 + 0.5) / 10
                break
            }
        }
    }
    return ScaleRead(scaleDay(all.joinToString("\n") { it.t }, today), vals)
}
