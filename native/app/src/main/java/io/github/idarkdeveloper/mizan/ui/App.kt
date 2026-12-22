package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DirectionsRun
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import io.github.idarkdeveloper.mizan.data.seedFoods
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store

private data class Tab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Today", Icons.Outlined.Home),
    Tab("Exercise", Icons.Outlined.DirectionsRun),
    Tab("Meal", Icons.Outlined.Restaurant),
    Tab("Care", Icons.Outlined.WaterDrop),
    Tab("Routine", Icons.Outlined.CalendarMonth),
    Tab("More", Icons.Outlined.MoreHoriz),
)

/** The app frame: six tabs at the bottom, the chosen screen above. */
@Composable
fun MizanApp(store: Store, content: Content, openTab: Int? = null, onOpened: () -> Unit = {}) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var more by rememberSaveable { mutableStateOf("more") }
    var startWorkout by rememberSaveable { mutableStateOf(false) }   // which screen of the More tab is open
    remember { store.seedFoods(content.quickFoods) }
    remember { Toasts.clear() }   // a message left from an earlier launch must not cover the new screen
    LaunchedEffect(openTab) { openTab?.let { tab = it; onOpened() } }   // a tapped reminder
    LaunchedEffect(profileLink) { if (profileLink != null) { tab = 5; more = "profile" } }   // "why does it read my health data?"
    BackHandler(enabled = tab != 0) { if (tab == 5 && more == "account") more = "profile" else if (tab == 5 && more != "more") more = "more" else tab = 0 }
    Scaffold(
        containerColor = Garden.Bg,
        bottomBar = {
            if (tab != 1 || store.draft == null) NavigationBar(containerColor = Garden.Surface) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { if (i == 5 && tab == 5) more = "more"; tab = i },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Garden.Apricot, selectedTextColor = Garden.Apricot,
                            indicatorColor = Garden.Surface2,
                            unselectedIconColor = Garden.Muted, unselectedTextColor = Garden.Muted,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Garden.BgTop, Garden.Bg)))
                .padding(pad),
        ) {
            when (tab) {
                0 -> TodayScreen(store, content, onRoutine = { tab = 4 }, onWorkout = { start -> startWorkout = start; tab = 1 }, onJournal = { more = "journal"; tab = 5 })
                1 -> ExerciseScreen(content.training(store), content, startWorkout, onFinished = { tab = 0 }) { startWorkout = false }
                2 -> MealsScreen(store, content)
                3 -> CareScreen(store, content.care(store))
                4 -> RoutineScreen(store, content, onWorkout = { start -> startWorkout = start; tab = 1 }, onCare = { tab = 3 })
                5 -> MoreSection(store, content, more) { more = it }
                else -> ComingSoon(tabs[tab].label)
            }
            ToastHost(Modifier.align(Alignment.BottomCenter).padding(12.dp))
        }
    }
}

/** A tab that has not been rebuilt in Kotlin yet. */
@Composable
private fun ComingSoon(name: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(name, style = MaterialTheme.typography.displaySmall, color = Garden.Text)
        Text(
            "This part is still being rebuilt. Use the current Mizan app for it until then.",
            color = Garden.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
        )
    }
}
