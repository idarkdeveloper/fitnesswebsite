package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Product
import io.github.idarkdeveloper.mizan.data.Store

/** The inner food screens. [route] is "add", "barcode", "nutrients", "list" or "targets". */
@Composable
internal fun FoodPages(store: Store, content: Content, day: String, route: String, onRoute: (String?) -> Unit) {
    var scanned by remember { mutableStateOf<Product?>(null) }
    val close = { scanned = null; onRoute(null) }
    BackHandler { close() }
    MealPage {
        when (route) {
            "add" -> AddFoodScreen(store, content, day, scanned, close) { onRoute("barcode") }
            "barcode" -> BarcodeScreen(content, close) { scanned = it; onRoute("add") }
            "nutrients" -> NutrientsView(store, day, close)
            "list" -> FoodList(store, content, day, close) { onRoute("add") }
            "targets" -> TargetsView(store, content, close)
            else -> close()
        }
    }
}
