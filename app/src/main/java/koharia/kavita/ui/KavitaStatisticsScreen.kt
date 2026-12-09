package koharia.kavita.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import koharia.kavita.KavitaActivityDay
import koharia.kavita.KavitaFavoriteAuthor
import koharia.kavita.KavitaHistoryItem
import koharia.kavita.KavitaIntCount
import koharia.kavita.KavitaMonthCount
import koharia.kavita.KavitaProfileStats
import koharia.kavita.KavitaReadingPace
import koharia.kavita.KavitaStatSection
import koharia.kavita.KavitaStatistics
import koharia.kavita.KavitaStringBreakdown
import koharia.kavita.KavitaStringCount
import koharia.kavita.KavitaTimeByHour
import koharia.kavita.KavitaUserReadStats
import koharia.source.kavita.KavitaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.EInkLinearProgressIndicator
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

private class StatsState {
    var profile by mutableStateOf<KavitaStatSection<KavitaProfileStats>>(KavitaStatSection.Loading)
    var read by mutableStateOf<KavitaStatSection<KavitaUserReadStats>>(KavitaStatSection.Loading)
    var pace by mutableStateOf<KavitaStatSection<KavitaReadingPace>>(KavitaStatSection.Loading)
    var activity by mutableStateOf<KavitaStatSection<Map<LocalDate, KavitaActivityDay>>>(KavitaStatSection.Loading)
    var hours by mutableStateOf<KavitaStatSection<KavitaTimeByHour>>(KavitaStatSection.Loading)
    var weekdays by mutableStateOf<KavitaStatSection<List<KavitaIntCount>>>(KavitaStatSection.Loading)
    var months by mutableStateOf<KavitaStatSection<List<KavitaMonthCount>>>(KavitaStatSection.Loading)
    var genres by mutableStateOf<KavitaStatSection<KavitaStringBreakdown>>(KavitaStatSection.Loading)
    var authors by mutableStateOf<KavitaStatSection<List<KavitaFavoriteAuthor>>>(KavitaStatSection.Loading)
    var history by mutableStateOf<KavitaStatSection<List<KavitaHistoryItem>>>(KavitaStatSection.Loading)

    fun reset() {
        profile = KavitaStatSection.Loading
        read = KavitaStatSection.Loading
        pace = KavitaStatSection.Loading
        activity = KavitaStatSection.Loading
        hours = KavitaStatSection.Loading
        weekdays = KavitaStatSection.Loading
        months = KavitaStatSection.Loading
        genres = KavitaStatSection.Loading
        authors = KavitaStatSection.Loading
        history = KavitaStatSection.Loading
    }

    val loading: Boolean
        get() = listOf(profile, read, pace, activity, hours, weekdays, months, genres, authors, history)
            .any { it is KavitaStatSection.Loading }
}

class KavitaStatisticsScreen(
    private val sourceId: Long,
    private val showNavigationUp: Boolean = true,
) : Screen() {
    @Composable
    override fun Content() {
        val source = Injekt.get<SourceManager>().get(sourceId) as? KavitaSource
        if (source == null || !source.hasValidConnection()) {
            EmptyScreen(stringRes = MR.strings.connection_unavailable)
            return
        }
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val currentYear = remember { LocalDate.now().year }
        var year by remember { mutableIntStateOf(currentYear) }
        var reload by remember { mutableIntStateOf(0) }
        val state = remember { StatsState() }

        LaunchedEffect(source, year, reload) {
            state.reset()
            val session = source.session()
            val json = session.api.json
            val userId = withContext(Dispatchers.IO) { runCatching { session.api.getAccount().id }.getOrDefault(0L) }
            val refresh = reload > 0

            suspend fun fetch(path: String) = session.catalog.resource(path, refresh)
            coroutineScope {
                launch {
                    state.profile = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            KavitaProfileStats.serializer(),
                            fetch("Stats/user-stats?" + KavitaStatistics.query(userId, year)),
                        )
                    }
                }
                launch {
                    state.read = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            KavitaUserReadStats.serializer(),
                            fetch("Stats/user-read?userId=$userId"),
                        )
                    }
                }
                launch {
                    state.pace = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            KavitaReadingPace.serializer(),
                            fetch("Stats/reading-pace?" + KavitaStatistics.query(userId, year, range = false)),
                        )
                    }
                }
                launch {
                    state.activity = KavitaStatistics.section {
                        KavitaStatistics.parseActivity(
                            json,
                            fetch("Stats/reading-activity?" + KavitaStatistics.query(userId, year, range = false)),
                        )
                    }
                }
                launch {
                    state.hours = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            KavitaTimeByHour.serializer(),
                            fetch("Stats/avg-time-by-hour?" + KavitaStatistics.query(userId, year)),
                        )
                    }
                }
                launch {
                    state.weekdays = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            ListSerializer(KavitaIntCount.serializer()),
                            fetch("Stats/day-breakdown?userId=$userId"),
                        )
                    }
                }
                launch {
                    state.months = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            ListSerializer(KavitaMonthCount.serializer()),
                            fetch("Stats/reads-by-month?" + KavitaStatistics.query(userId, year)),
                        )
                    }
                }
                launch {
                    state.genres = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            KavitaStringBreakdown.serializer(),
                            fetch("Stats/genre-breakdown?" + KavitaStatistics.query(userId, year)),
                        )
                    }
                }
                launch {
                    state.authors = KavitaStatistics.section {
                        KavitaStatistics.parseAuthors(
                            json,
                            fetch("Stats/favorite-authors?" + KavitaStatistics.query(userId, year)),
                        )
                    }
                }
                launch {
                    state.history = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            ListSerializer(KavitaHistoryItem.serializer()),
                            fetch(
                                "Stats/reading-history?" + KavitaStatistics.query(userId, year) +
                                    "&PageNumber=1&PageSize=20",
                            ),
                        )
                    }
                }
            }
        }

        Scaffold(topBar = {
            AppBar(
                title = stringResource(MR.strings.kavita_statistics),
                navigateUp = if (showNavigationUp) ({ navigator.pop() }) else null,
                actions = {
                    TextButton(enabled = !state.loading, onClick = { reload++ }) {
                        Text(stringResource(MR.strings.connection_refresh))
                    }
                },
            )
        }) { padding ->
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.loading) item { EInkLinearProgressIndicator(Modifier.fillMaxWidth()) }
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        IconButton(onClick = { year-- }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null) }
                        Text(
                            stringResource(MR.strings.kavita_stats_year) + " $year",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(enabled = year < currentYear, onClick = { year++ }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
                        }
                    }
                }
                item { SummaryCard(state) }
                item {
                    StatCard(MR.strings.kavita_stats_activity, state.activity) { Heatmap(year, it) }
                }
                item { StatCard(MR.strings.kavita_stats_by_hour, state.hours) { HourChart(it.stats) } }
                item { StatCard(MR.strings.kavita_stats_by_weekday, state.weekdays) { WeekdayChart(it) } }
                item { StatCard(MR.strings.kavita_stats_by_month, state.months) { MonthChart(year, it) } }
                item { StatCard(MR.strings.kavita_stats_genres, state.genres) { GenreBars(it.data) } }
                item { StatCard(MR.strings.kavita_stats_top_authors, state.authors) { AuthorList(it) } }
                item {
                    StatCard(MR.strings.kavita_stats_sessions, state.history) { rows ->
                        if (rows.isEmpty()) {
                            Text(stringResource(MR.strings.kavita_stats_no_data))
                        }
                    }
                }
                val sessions = (state.history as? KavitaStatSection.Ready)?.value.orEmpty()
                items(sessions, key = { "${it.sessionId}-${it.startTimeUtc}-${it.seriesId}" }) { row ->
                    ListItem(
                        headlineContent = {
                            Text(row.seriesName.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = {
                            Text(
                                row.startTimeUtc.take(10) + " · " + formatDuration(row.durationSeconds) + " · " +
                                    row.pagesRead,
                            )
                        },
                        modifier = Modifier.clickable(enabled = row.seriesId > 0) {
                            scope.launch {
                                runCatching {
                                    val manga = withContext(Dispatchers.IO) {
                                        val session = source.session()
                                        session.checkActive()
                                        source.materialize(source.toManga(session.catalog.series(row.seriesId)))
                                    }
                                    navigator.push(MangaScreen(manga.id, true, sourceId, manga.url))
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val minutes = seconds / 60
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
}

@Composable
private fun <T> StatCard(
    title: dev.icerock.moko.resources.StringResource,
    section: KavitaStatSection<T>,
    content: @Composable (T) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
            when (section) {
                KavitaStatSection.Loading -> Unit
                KavitaStatSection.Unavailable ->
                    Text(stringResource(MR.strings.kavita_stats_section_unavailable))
                is KavitaStatSection.Ready -> content(section.value)
            }
        }
    }
}

@Composable
private fun SummaryCard(state: StatsState) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(MR.strings.kavita_statistics), style = MaterialTheme.typography.titleSmall)
            when (val profile = state.profile) {
                is KavitaStatSection.Ready -> {
                    val value = profile.value
                    SummaryLine(MR.strings.kavita_stats_books, value.booksRead)
                    SummaryLine(MR.strings.kavita_stats_comics, value.comicsRead)
                    SummaryLine(MR.strings.kavita_stats_pages, value.pagesRead)
                    SummaryLine(MR.strings.kavita_stats_words, value.wordsRead)
                    SummaryLine(MR.strings.kavita_stats_authors, value.authorsRead)
                    SummaryLine(MR.strings.kavita_stats_reviews, value.reviews)
                    SummaryLine(MR.strings.kavita_stats_ratings, value.ratings)
                }
                KavitaStatSection.Unavailable -> Text(stringResource(MR.strings.kavita_stats_section_unavailable))
                KavitaStatSection.Loading -> Unit
            }
            when (val pace = state.pace) {
                is KavitaStatSection.Ready -> SummaryLine(MR.strings.kavita_stats_hours, pace.value.hoursRead)
                KavitaStatSection.Unavailable -> Text(stringResource(MR.strings.kavita_stats_section_unavailable))
                KavitaStatSection.Loading -> Unit
            }
            (state.read as? KavitaStatSection.Ready)?.value?.let {
                Text(
                    stringResource(MR.strings.kavita_stats_avg_week) + ": " +
                        "%.1f".format(it.avgHoursPerWeekSpentReading),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SummaryLine(label: dev.icerock.moko.resources.StringResource, value: Long) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
        Text(value.toString(), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun Heatmap(year: Int, days: Map<LocalDate, KavitaActivityDay>) {
    val ink = MaterialTheme.colorScheme.onSurface
    val first = LocalDate.of(year, 1, 1)
    val offset = first.dayOfWeek.value % 7 // Sunday-first rows
    val max = days.values.maxOfOrNull { it.totalTimeReadingSeconds } ?: 0L
    Canvas(Modifier.fillMaxWidth().height(100.dp)) {
        val columns = 53
        val cell = size.width / columns
        val gap = cell * 0.15f
        val side = (cell - gap).coerceAtMost(size.height / 7 - gap)
        for (index in 0 until first.lengthOfYear()) {
            val date = first.plusDays(index.toLong())
            val slot = index + offset
            val level = KavitaStatistics.level(days[date]?.totalTimeReadingSeconds ?: 0, max)
            drawRect(
                color = ink.copy(alpha = if (level == 0) 0.08f else 0.2f + level * 0.2f),
                topLeft = Offset(slot / 7 * cell, (slot % 7) * (side + gap)),
                size = Size(side, side),
            )
        }
    }
}

@Composable
private fun BarChart(values: List<Float>, labels: List<String>) {
    val ink = MaterialTheme.colorScheme.onSurface
    val max = values.maxOrNull()?.takeIf { it > 0f } ?: 1f
    Canvas(Modifier.fillMaxWidth().height(80.dp)) {
        if (values.isEmpty()) return@Canvas
        val slot = size.width / values.size
        values.forEachIndexed { index, value ->
            val barHeight = size.height * (value / max)
            drawRect(
                color = ink.copy(alpha = if (value > 0f) 0.7f else 0.1f),
                topLeft = Offset(index * slot + slot * 0.15f, size.height - barHeight.coerceAtLeast(2f)),
                size = Size(slot * 0.7f, barHeight.coerceAtLeast(2f)),
            )
        }
    }
    Row(Modifier.fillMaxWidth()) {
        labels.forEach {
            Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

@Composable
private fun HourChart(stats: List<KavitaIntCount>) {
    val byHour = stats.associate { it.value to it.count.toFloat() }
    BarChart(
        values = (0..23).map { byHour[it] ?: 0f },
        labels = (0..23).map { if (it % 6 == 0) it.toString() else "" },
    )
}

@Composable
private fun WeekdayChart(stats: List<KavitaIntCount>) {
    // Kavita encodes System.DayOfWeek: Sunday = 0.
    val byDay = stats.associate { it.value to it.count.toFloat() }
    val locale = Locale.getDefault()
    BarChart(
        values = (0..6).map { byDay[it] ?: 0f },
        labels = (0..6).map { DayOfWeek.of(if (it == 0) 7 else it).getDisplayName(TextStyle.NARROW, locale) },
    )
}

@Composable
private fun MonthChart(year: Int, stats: List<KavitaMonthCount>) {
    val byMonth = stats.filter { it.value.year == year }.associate { it.value.month to it.count.toFloat() }
    val locale = Locale.getDefault()
    BarChart(
        values = (1..12).map { byMonth[it] ?: 0f },
        labels = (1..12).map { Month.of(it).getDisplayName(TextStyle.NARROW, locale) },
    )
}

@Composable
private fun GenreBars(rows: List<KavitaStringCount>) {
    val top = rows.filter { !it.value.isNullOrBlank() }.sortedByDescending { it.count }.take(8)
    if (top.isEmpty()) {
        Text(stringResource(MR.strings.kavita_stats_no_data))
        return
    }
    val max = top.first().count.coerceAtLeast(1)
    val ink = MaterialTheme.colorScheme.onSurface
    top.forEach { row ->
        Column {
            Text("${row.value} · ${row.count}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                drawRect(ink.copy(alpha = 0.1f), size = size)
                drawRect(ink.copy(alpha = 0.7f), size = Size(size.width * row.count / max, size.height))
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun AuthorList(rows: List<KavitaFavoriteAuthor>) {
    if (rows.isEmpty()) {
        Text(stringResource(MR.strings.kavita_stats_no_data))
        return
    }
    rows.take(10).forEach {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(it.authorName.orEmpty(), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(it.totalChaptersRead.toString())
        }
    }
}
