package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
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
import io.github.idarkdeveloper.mizan.data.weatherLoad
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import kotlinx.coroutines.delay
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

/** Wide screens get a rail at the side instead of the bar at the bottom (the web app's sidebar, same width). */
private const val WIDE_DP = 960

/**
 * The app frame: six tabs at the bottom, the chosen screen above.
 * The More tab keeps its own path of screens ("more/areas/goals"), so Back returns the way you came.
 */
@Composable
fun MizanApp(store: Store, content: Content, open: String? = null, onOpened: () -> Unit = {}) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var path by rememberSaveable { mutableStateOf("more") }
    var again by rememberSaveable { mutableIntStateOf(0) }           // goes up when you tap the tab you are on
    var startWorkout by rememberSaveable { mutableStateOf(false) }
    remember { store.seedFoods(content.quickFoods) }
    remember { Toasts.clear() }   // a message left from an earlier launch must not cover the new screen
    var nextWeek by rememberSaveable { mutableStateOf(false) }       // the Meal tab was opened for next week's plan
    // A tapped reminder or sign-in link opens its own page from the top, also when that tab was showing something else.
    LaunchedEffect(open) {
        when (open) {
            null -> return@LaunchedEffect
            "plan" -> { nextWeek = java.time.LocalDate.now().dayOfWeek.value >= 5; tab = 2 }      // from Friday it is about next week
            "prayers" -> { path = "more/prayers"; tab = 5 }
            "account" -> { path = "more/profile/account"; tab = 5 }
            else -> tab = 0
        }
        SharedReport.close(); again++; onOpened()
    }

    fun go(route: String) { val at = path.split("/"); path = (if (route in at) at.subList(0, at.indexOf(route) + 1) else at + route).joinToString("/") }
    // A screen opened straight from another tab (the journal from Today) goes back to that tab.
    fun back() { if ("/" in path) path = path.substringBeforeLast('/') else { if (path != "more") path = "more"; tab = 0 } }
    BackHandler(enabled = tab != 0) { if (tab == 5 && path != "more") back() else tab = 0 }
    fun pick(i: Int) {
        if (i == tab) again++                                      // back to the top of this section
        if (i == 5) path = "more"
        nextWeek = false
        SharedReport.close()
        tab = i
    }

    LaunchedEffect(profileLink) { if (profileLink != null) { tab = 5; path = "more/profile" } }   // "why does it read my health data?"

    val wide = LocalConfiguration.current.screenWidthDp >= WIDE_DP
    val bars = tab != 1 || store.draft == null                     // a workout has the screen to itself
    Scaffold(
        containerColor = Garden.Bg,
        bottomBar = {
            if (bars && !wide) NavigationBar(containerColor = Garden.Surface) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { pick(i) },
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
        val bar = Garden.palette.bar; val glow = Garden.palette.id == "garden"
        val bleed = Chrome.bleed > 0                               // a photo that runs up under the status bar
        val side = LocalLayoutDirection.current
        Row(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Garden.BgTop, Garden.Bg))).drawBehind {
                // Garden's purple glow from the top right corner, and the theme colour behind the status bar
                if (glow) drawRect(Brush.radialGradient(listOf(Color(0xFF3B2550), Color.Transparent), Offset(size.width * 0.85f, -size.height * 0.1f), size.height * 0.4f))
                if (!bleed) drawRect(bar, size = Size(size.width, pad.calculateTopPadding().toPx()))
            }.padding(start = pad.calculateStartPadding(side), end = pad.calculateEndPadding(side), top = if (bleed) 0.dp else pad.calculateTopPadding(), bottom = pad.calculateBottomPadding()),
        ) {
            if (bars && wide) NavigationRail(containerColor = Garden.Surface) {
                tabs.forEachIndexed { i, t ->
                    NavigationRailItem(
                        selected = tab == i,
                        onClick = { pick(i) },
                        icon = { Icon(t.icon, contentDescription = null) },
                        label = { Text(t.label, maxLines = 1) },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = Garden.Apricot, selectedTextColor = Garden.Apricot,
                            indicatorColor = Garden.Surface2,
                            unselectedIconColor = Garden.Muted, unselectedTextColor = Garden.Muted,
                        ),
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                // A new screen rises in once, as in the web app. Compose turns this off with the system's "remove animations".
                key(tab, again, if (tab == 5) path else "") {
                    val rise = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { rise.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
                    Box(Modifier.fillMaxSize().graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * 12.dp.toPx() }) {
                        // A device that just signed in shows the page's shape until the account's data arrives, 8 s at most.
                        var waited by remember { mutableStateOf(false) }
                        if (SharedReport.active != null) SharedReportHost(store, content) else if (tab in listOf(0, 2, 4) && !waited && firstPull(store)) {
                            LaunchedEffect(Unit) { delay(8000); waited = true }
                            SkeletonPage()
                        } else when (tab) {
                            0 -> TodayScreen(store, content, onRoutine = { tab = 4 }, onWorkout = { start -> startWorkout = start; tab = 1 }, onJournal = { path = "journal"; tab = 5 }, loadWeather = { store.weatherLoad() })
                            1 -> ExerciseScreen(content.training(store), content, startWorkout, onFinished = { tab = 0 }) { startWorkout = false }
                            2 -> MealsScreen(store, content, onRoutine = { tab = 4 }, nextWeek = nextWeek)
                            3 -> CareScreen(store, content)
                            4 -> RoutineScreen(store, content, onWorkout = { start -> startWorkout = start; tab = 1 }, loadWeather = { store.weatherLoad() })
                            5 -> MoreSection(store, content, path.substringAfterLast('/'), ::go, ::back) { exerciseLink = it; tab = 1 }
                            else -> ComingSoon(tabs[tab].label)
                        }
                    }
                }
                ToastHost(Modifier.align(Alignment.BottomCenter).padding(12.dp))
            }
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
            "This part isn't in the app yet. Use the Mizan website for it until then.",
            color = Garden.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp),
        )
    }
}
