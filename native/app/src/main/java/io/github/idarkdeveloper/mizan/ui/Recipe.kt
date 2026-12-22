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

/** One dish's recipe for [portions] servings: ingredients with amounts and how to cut them, the method and a tip. */
@Composable
internal fun RecipeView(content: Content, dish: Dish, portions: Double, back: () -> Unit) {
    val many = portions > 1
    val count = if (portions % 1.0 == 0.0) portions.toInt().toString() else portions.toString()
    ScreenHeader(dish.name, listOfNotNull(
        if (many) "$count servings, ${dish.serving} each" else dish.serving.takeIf { it.isNotEmpty() },
        "${thousands(dish.kcal * portions)} kcal", "${thousands(dish.protein * portions)} g protein", dish.time?.let { "about $it min" },
    ).joinToString(" · "), back)
    if (dish.ing.isNotEmpty()) Panel {
        Text("Ingredients${if (many) " for $count" else ""}", color = Garden.Lilac, fontWeight = FontWeight.Bold)
        dish.ing.forEach { (id, amt) ->
            val cut = content.cut(dish, id)
            Text(buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(content.recipeAmount(id, amt * portions)) }
                append(" ${content.ingredients[id]?.name ?: id}")
                if (cut.isNotEmpty()) withStyle(SpanStyle(color = Garden.Muted)) { append(", $cut") }
            }, color = Garden.Text, modifier = Modifier.padding(top = 6.dp))
        }
        if (dish.spices.isNotEmpty()) Text(dish.spices, color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
    }
    if (dish.steps.isNotEmpty()) Panel {
        Text("Method", color = Garden.Lilac, fontWeight = FontWeight.Bold)
        dish.steps.forEachIndexed { i, s -> Text("${i + 1}. ${content.step(s)}", color = Garden.Text, modifier = Modifier.padding(top = 8.dp)) }
    }
    if (dish.tip.isNotEmpty()) Panel { Text(content.step(dish.tip), color = Garden.Muted) }
}
