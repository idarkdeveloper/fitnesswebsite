package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Dish

/**
 * One dish's recipe for [portions] servings: ingredients with amounts and how to cut them, the method and a tip.
 * [subs] are the stand-ins of the week on screen (what you bought instead).
 */
@Composable
internal fun RecipeView(content: Content, dish: Dish, portions: Double, subs: Map<String, String>? = null, back: () -> Unit) {
    val many = portions > 1
    val count = if (portions % 1.0 == 0.0) portions.toInt().toString() else portions.toString()
    val recipe = content.recipe(dish.id, portions, subs)
    val shown = recipe?.dish ?: content.dishWith(dish.id, subs) ?: dish
    ScreenHeader(shown.name, listOfNotNull(
        if (many) "$count servings, ${shown.serving} each" else shown.serving.takeIf { it.isNotEmpty() },
        "${thousands(shown.kcal * portions)} kcal", "${thousands(shown.protein * portions)} g protein", recipe?.time?.let { "about $it min" },
    ).joinToString(" · "), back)
    if (recipe == null) return
    if (recipe.swaps.isNotEmpty()) Text("Made with ${recipe.swaps.joinToString(", ")}, from what you bought.", color = Garden.Lilac, fontSize = 15.sp)
    Panel {
        Text("Ingredients${if (many) " for $count" else ""}", color = Garden.Lilac, fontWeight = FontWeight.Bold)
        recipe.lines.forEach { line ->
            Text(buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(line.amount) }
                append(" ${line.name}")
                if (line.cut.isNotEmpty()) withStyle(SpanStyle(color = Garden.Muted)) { append(", ${line.cut}") }
            }, color = Garden.Text, modifier = Modifier.padding(top = 6.dp))
        }
        if (recipe.spices.isNotEmpty()) Text(recipe.spices, color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
    }
    Panel {
        Text("Method", color = Garden.Lilac, fontWeight = FontWeight.Bold)
        recipe.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", color = Garden.Text, modifier = Modifier.padding(top = 8.dp)) }
    }
    if (recipe.tip.isNotEmpty()) Panel { Text(recipe.tip, color = Garden.Muted) }
}
