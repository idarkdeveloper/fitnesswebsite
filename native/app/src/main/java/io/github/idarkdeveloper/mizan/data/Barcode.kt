package io.github.idarkdeveloper.mizan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/*
 * Looking up a barcode in Open Food Facts, the free and open food database, with the web app's field mapping and
 * halal check. Only the barcode number leaves the phone.
 */

/** "halal" (label on the pack), "ok" (nothing found), "check" (the label can't settle it) or "not". */
data class Halal(val level: String, val text: String) {
    val title get() = when (level) { "halal" -> "Halal"; "ok" -> "Halal: looks fine"; "not" -> "Not halal"; else -> "Halal: check" }
}

/** The word lists of the halal check, exported from the web app. */
class HalalRules(json: JSONObject) {
    val haram = json.getJSONArray("haram").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { r -> Regex(r.getString(0), RegexOption.IGNORE_CASE) to r.getString(1) } } }
    val doubt = json.getJSONArray("doubt").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { r -> Triple(Regex(r.getString(0), RegexOption.IGNORE_CASE), r.getString(1), r.getBoolean(2)) } } }
}

private fun JSONObject.texts(key: String): List<String> = optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()

/** A halal label wins; otherwise look for pork, gelatine, alcohol and other doubtful things in the ingredient list. */
fun halalCheck(product: JSONObject, rules: HalalRules): Halal {
    val labels = product.texts("labels_tags").joinToString(" ")
    if (Regex("halal", RegexOption.IGNORE_CASE).containsMatchIn(labels)) return Halal("halal", "Halal certified (label on the pack).")
    val adds = product.texts("additives_tags").joinToString(" ") { it.replace(Regex("^\\w+:"), "").uppercase() }
    val text = listOf("ingredients_text_de", "ingredients_text", "ingredients_text_en").map { if (product.isNull(it)) "" else product.optString(it) }.filter { it.isNotEmpty() }.joinToString(" ")
    if (text.isEmpty()) return Halal("check", "No ingredient list in the database: read the pack and look for a halal logo.")
    val ing = "$text $adds"
    val found = rules.haram.filter { it.first.containsMatchIn(ing) }.map { it.second }
    if (found.isNotEmpty()) return Halal("not", "Not halal: contains ${found.joinToString(", ")}.")
    val analysis = product.texts("ingredients_analysis_tags").joinToString(" ")
    val vegLabel = Regex("\\b(en:)?(vegan|vegetarian|european-vegetarian-union[\\w-]*)\\b", RegexOption.IGNORE_CASE).containsMatchIn(labels)
    val veg = vegLabel || Regex("\\ben:(vegan|vegetarian)\\b").containsMatchIn(analysis)
    val doubts = rules.doubt.filter { (re, _, settled) -> re.containsMatchIn(ing) && !(veg && settled) }.map { it.second }
    val base = "No pork, gelatine, alcohol, carmine or blood in the ingredient list."
    val labelled = if (vegLabel) "Labelled vegetarian or vegan" else "All ingredients are vegetarian"
    if (doubts.isEmpty()) return Halal("ok", if (veg) "$base $labelled, so nothing here comes from an animal. Not certified." else "$base Nothing doubtful found either. Not certified.")
    return Halal("check", "$base${if (veg) " $labelled, so no animal fat or rennet." else ""} Can't tell from the label: ${doubts.joinToString("; ")}. " +
        if (veg || doubts.any { it.startsWith("meat") }) "Only a halal logo on the pack settles it." else "A halal or vegetarian logo on the pack settles it.")
}

/** A found product: values per 100 g, and the serving size in grams. */
data class Product(val name: String, val kcal: Double, val protein: Double?, val nut: JSONObject, val grams: Double, val halal: Halal)

sealed class Lookup {
    data class Found(val product: Product) : Lookup()
    data class Problem(val message: String) : Lookup()
}

private val NUT_FIELDS = mapOf("fat" to "fat_100g", "sat" to "saturated-fat_100g", "carbs" to "carbohydrates_100g", "sugar" to "sugars_100g", "salt" to "salt_100g")

/** Read the answer of Open Food Facts for barcode [code]. */
fun readProduct(answer: JSONObject, code: String, rules: HalalRules): Lookup {
    val pr = if (answer.optInt("status") == 1) answer.optJSONObject("product") else null
    pr ?: return Lookup.Problem("Not in Open Food Facts yet. Add it under \"Other food\" with the values from the label.")
    val n = pr.optJSONObject("nutriments") ?: JSONObject()
    fun num(o: JSONObject, k: String) = o.optDouble(k).takeIf { !it.isNaN() }
    val kcal = num(n, "energy-kcal_100g") ?: num(n, "energy_100g")?.let { it / 4.184 }
    val title = listOf("product_name_de", "product_name", "product_name_en").map { pr.str(it) }.firstOrNull { it.isNotEmpty() } ?: "Product $code"
    val name = listOf(pr.str("brands").substringBefore(',').trim(), title).filter { it.isNotEmpty() }.joinToString(" ").take(60)
    kcal ?: return Lookup.Problem("Found $name, but it has no calories listed. Add it under \"Other food\" from the label.")
    val nut = JSONObject()
    for ((k, field) in NUT_FIELDS) num(n, field)?.let { nut.put(k, it) }
    return Lookup.Found(Product(name, kcal, num(n, "proteins_100g"), nut, num(pr, "serving_quantity")?.takeIf { it > 0 } ?: 100.0, halalCheck(pr, rules)))
}

private const val FIELDS = "product_name,product_name_de,product_name_en,brands,nutriments,serving_quantity,labels_tags,additives_tags,ingredients_analysis_tags,ingredients_text,ingredients_text_de,ingredients_text_en"

suspend fun lookupBarcode(raw: String, rules: HalalRules): Lookup {
    val code = raw.filter { it.isDigit() }
    if (code.length < 8) return Lookup.Problem("Enter the 8 or 13 digits under the barcode.")
    return withContext(Dispatchers.IO) {
        runCatching {
            val c = URL("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=$FIELDS").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 15000; c.readTimeout = 20000
                c.setRequestProperty("User-Agent", "Mizan/0.1 (Android)")
                val text = (if (c.responseCode in 200..299) c.inputStream else c.errorStream)!!.bufferedReader().use { it.readText() }
                readProduct(JSONObject(text), code, rules)
            } finally { c.disconnect() }
        }.getOrElse { Lookup.Problem("No connection to Open Food Facts. Try again, or add it under \"Other food\".") }
    }
}
