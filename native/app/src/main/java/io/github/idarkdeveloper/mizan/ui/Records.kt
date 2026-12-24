package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.RecordLine
import io.github.idarkdeveloper.mizan.data.Training
import io.github.idarkdeveloper.mizan.data.recordsPage
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.workouts

/** The web app's "Strength records". [openExercise] is given the step's id. */
@Composable
internal fun RecordsScreen(t: Training, openExercise: (String) -> Unit, train: (Boolean) -> Unit, back: () -> Unit) {
    val page = recordsPage(t.store.workouts(), t::find, todayKey())
    BackHandler(onBack = back)
    fun rows(list: List<RecordLine>): List<@Composable () -> Unit> = list.map { l ->
        {
            ListRow(l.name, l.sub, { openExercise(l.progId) }) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(l.big, color = Garden.Text, fontWeight = FontWeight.Bold)
                    l.max?.let { Text(it, color = Garden.Muted, fontSize = 13.sp) }
                }
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Strength records", "Your best set of the hardest version of each exercise.", back, "Records")
        if (page.empty) {
            EmptyNote("Finish a workout and your best sets appear here.")
            val now = t.session(todayKey()).isNotEmpty()      // a rest day has no workout to start
            BigButton(if (now) "Start workout" else "Choose an exercise") { train(now) }
            return@Column
        }
        if (page.news.isNotEmpty()) {
            GroupLabel("Latest records")
            RowGroup(page.news.map { n -> { ListRow(n.name, n.sub, leading = { IconBadge(Sym.Trophy) }) { Text(n.big, color = Garden.Text, fontWeight = FontWeight.Bold) } } })
        }
        page.moved?.let { m ->
            FigureCard(m.title, m.big, m.sub) {
                // eight dates do not fit under eight bars on a phone: every other one, ending with this week
                SmallBars(m.weeks.map { it.kg }, null, m.labels.mapIndexed { i, x -> if (i % 2 == 1) x else "" }, m.spoken) { it == m.weeks.size - 1 }
            }
        }
        if (page.dumbbells.isNotEmpty()) { GroupLabel("Dumbbells"); RowGroup(rows(page.dumbbells)) }
        if (page.bodyweight.isNotEmpty()) { GroupLabel("Bodyweight"); RowGroup(rows(page.bodyweight)) }
        Text("\"Max\" is an estimate for one rep with one dumbbell, worked out from your sets of 12 or fewer. You never need to test it.", color = Garden.Muted, fontSize = 13.sp)
    }
}
