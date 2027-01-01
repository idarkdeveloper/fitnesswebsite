package io.github.idarkdeveloper.mizan.ui

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.seedFoods
import io.github.idarkdeveloper.mizan.data.shops
import io.github.idarkdeveloper.mizan.data.weatherLoad
import kotlinx.coroutines.delay

private data class Tab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Today", Sym.Home),
    Tab("Exercise", Sym.Run),
    Tab("Meal", Sym.Meal),
    Tab("Care", Sym.Care),
    Tab("Routine", Sym.Calendar),
    Tab("More", Sym.More),
)

/** Wide screens get a rail at the side instead of the bar at the bottom (the web app's sidebar, same width). */
private const val WIDE_DP = 600

/** Pages stay readable on a tablet: no wider than this, in the middle. */
private val PAGE_MAX = 840.dp

/**
 * The app frame: six tabs at the bottom, the chosen screen above.
 * The More tab keeps its own path of screens ("more/areas/goals"), so Back returns the way you came.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun MizanApp(store: Store, content: Content, open: String? = null, onOpened: () -> Unit = {}) {
    val view = LocalView.current
    DisposableEffect(view) {
        Feel.tick = { view.performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.CONTEXT_CLICK) }
        onDispose { Feel.tick = {} }
    }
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
            "plan" -> { nextWeek = store.shops.week(java.time.LocalDate.now()) == 1; tab = 2 }      // from Friday, or earlier before a holiday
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
            if (bars && !wide) TabBar(tab, ::pick)
        },
    ) { pad ->
        val bar = Garden.palette.bar; val glow = Garden.palette.id == "garden"
        val bleed = Chrome.bleed > 0                               // a photo that runs up under the status bar
        val side = LocalLayoutDirection.current
        // Pages scroll on behind the floating menu; pagePadding() leaves room for it at their end.
        val under = if (bars && !wide) pad.calculateBottomPadding() else 0.dp
        // Moving through a page with a keyboard: what gets the focus must end up above the menu, not behind it.
        val covered = with(LocalDensity.current) { under.toPx() }
        val clearOfMenu = remember(covered) {
            object : BringIntoViewSpec {
                override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = super.calculateScrollDistance(offset, size, if (containerSize > covered * 3) containerSize - covered else containerSize)
            }
        }
        Row(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Garden.BgTop, Garden.Bg))).drawBehind {
                // Garden's purple glow from the top right corner, and the theme colour behind the status bar
                if (glow) drawRect(Brush.radialGradient(listOf(Color(0xFF3B2550), Color.Transparent), Offset(size.width * 0.85f, -size.height * 0.1f), size.height * 0.4f))
                if (!bleed) drawRect(bar, size = Size(size.width, pad.calculateTopPadding().toPx()))
            }.padding(start = pad.calculateStartPadding(side), end = pad.calculateEndPadding(side), top = if (bleed) 0.dp else pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() - under),
        ) {
            if (bars && wide) NavigationRail(containerColor = Garden.Surface, modifier = Modifier.testTag("rail"), windowInsets = WindowInsets(0)) {
              Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {      // a phone on its side is too low for six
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
            }
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                // A new screen rises in once, as in the web app. Compose turns this off with the system's "remove animations".
                key(tab, again, if (tab == 5) path else "") {
                    val rise = remember { Animatable(0f) }
                    LaunchedEffect(Unit) { rise.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
                    Box(Modifier.widthIn(max = PAGE_MAX).fillMaxSize().graphicsLayer { alpha = rise.value; translationY = (1f - rise.value) * 12.dp.toPx() }) {
                        // A device that just signed in shows the page's shape until the account's data arrives, 8 s at most.
                        var waited by remember { mutableStateOf(false) }
                        if (SharedReport.active != null) SharedReportHost(store, content) else if (tab in listOf(0, 2, 4) && !waited && firstPull(store)) {
                            LaunchedEffect(Unit) { delay(8000); waited = true }
                            SkeletonPage()
                        } else CompositionLocalProvider(LocalUnder provides under, LocalBringIntoViewSpec provides clearOfMenu) { when (tab) {
                            0 -> TodayScreen(store, content, onRoutine = { tab = 4 }, onWorkout = { start -> startWorkout = start; tab = 1 }, onJournal = { path = "journal"; tab = 5 }, loadWeather = { store.weatherLoad() })
                            1 -> ExerciseScreen(content.training(store), content, startWorkout, onFinished = { tab = 0 }) { startWorkout = false }
                            2 -> MealsScreen(store, content, onRoutine = { tab = 4 }, nextWeek = nextWeek)
                            3 -> CareScreen(store, content)
                            4 -> RoutineScreen(store, content, onWorkout = { start -> startWorkout = start; tab = 1 }, loadWeather = { store.weatherLoad() })
                            5 -> MoreSection(store, content, path.substringAfterLast('/'), ::go, ::back, train = { start -> startWorkout = start; tab = 1 }) { exerciseLink = it; tab = 1 }
                            else -> ComingSoon(tabs[tab].label)
                        } }
                    }
                }
                ToastHost(Modifier.align(Alignment.BottomCenter).padding(bottom = under).padding(12.dp))
            }
        }
    }
}

/** The website's floating menu: a rounded bar with a pill behind the active icon. */
@Composable
private fun TabBar(active: Int, onPick: (Int) -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val minLabel = with(LocalDensity.current) { 11.dp.toSp() }       // six labels share the row; none is ever drawn smaller than this
    Row(
        Modifier.testTag("menu").windowInsetsPadding(WindowInsets.navigationBars).padding(start = 12.dp, end = 12.dp, bottom = 12.dp).fillMaxWidth()
            .shadow(12.dp, shape).background(Garden.Surface, shape).border(1.dp, Garden.Border, shape).padding(6.dp).selectableGroup(),
    ) {
        tabs.forEachIndexed { i, t ->
            val on = i == active; val tint = if (on) Garden.Apricot else Garden.Muted
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).selectable(selected = on, role = Role.Tab) { onPick(i) }.heightIn(min = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Box(Modifier.widthIn(max = 56.dp).fillMaxWidth().background(if (on) Garden.Apricot.copy(alpha = 0.2f) else Color.Transparent, CircleShape).padding(vertical = 3.dp), contentAlignment = Alignment.Center) {
                    Icon(t.icon, contentDescription = null, tint = tint)
                }
                BasicText(t.label, style = LocalTextStyle.current.copy(color = tint, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, lineHeight = 16.sp),
                    maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(minLabel, 12.sp, 0.5.sp), modifier = Modifier.padding(top = 2.dp))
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
