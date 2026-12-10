package koharia.kavita.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.util.Screen
import eu.kanade.presentation.util.isTabletUi
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import koharia.kavita.KavitaActivityDay
import koharia.kavita.KavitaFavoriteAuthor
import koharia.kavita.KavitaHistoryItem
import koharia.kavita.KavitaIntCount
import koharia.kavita.KavitaLibrary
import koharia.kavita.KavitaMonthCount
import koharia.kavita.KavitaProfileStats
import koharia.kavita.KavitaReadingPace
import koharia.kavita.KavitaSpreadBucket
import koharia.kavita.KavitaStatSection
import koharia.kavita.KavitaStatistics
import koharia.kavita.KavitaStringBreakdown
import koharia.kavita.KavitaStringCount
import koharia.kavita.KavitaTimeByHour
import koharia.kavita.KavitaUserReadStats
import koharia.source.kavita.KavitaSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.EInkLinearProgressIndicator
import tachiyomi.presentation.core.components.TwoPanelBox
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
    var paceBooks by mutableStateOf<KavitaStatSection<KavitaReadingPace>>(KavitaStatSection.Loading)
    var pace by mutableStateOf<KavitaStatSection<KavitaReadingPace>>(KavitaStatSection.Loading)
    var activity by mutableStateOf<KavitaStatSection<Map<LocalDate, KavitaActivityDay>>>(KavitaStatSection.Loading)
    var hours by mutableStateOf<KavitaStatSection<KavitaTimeByHour>>(KavitaStatSection.Loading)
    var weekdays by mutableStateOf<KavitaStatSection<List<KavitaIntCount>>>(KavitaStatSection.Loading)
    var months by mutableStateOf<KavitaStatSection<List<KavitaMonthCount>>>(KavitaStatSection.Loading)
    var genres by mutableStateOf<KavitaStatSection<KavitaStringBreakdown>>(KavitaStatSection.Loading)
    var tags by mutableStateOf<KavitaStatSection<KavitaStringBreakdown>>(KavitaStatSection.Loading)
    var pageSpread by mutableStateOf<KavitaStatSection<List<KavitaSpreadBucket>>>(KavitaStatSection.Loading)
    var wordSpread by mutableStateOf<KavitaStatSection<List<KavitaSpreadBucket>>>(KavitaStatSection.Loading)
    var authors by mutableStateOf<KavitaStatSection<List<KavitaFavoriteAuthor>>>(KavitaStatSection.Loading)
    var history by mutableStateOf<KavitaStatSection<List<KavitaHistoryItem>>>(KavitaStatSection.Loading)

    fun reset() {
        profile = KavitaStatSection.Loading
        read = KavitaStatSection.Loading
        paceBooks = KavitaStatSection.Loading
        pace = KavitaStatSection.Loading
        activity = KavitaStatSection.Loading
        hours = KavitaStatSection.Loading
        weekdays = KavitaStatSection.Loading
        months = KavitaStatSection.Loading
        genres = KavitaStatSection.Loading
        tags = KavitaStatSection.Loading
        pageSpread = KavitaStatSection.Loading
        wordSpread = KavitaStatSection.Loading
        authors = KavitaStatSection.Loading
        history = KavitaStatSection.Loading
    }

    val loading: Boolean
        get() = listOf(
            profile,
            read,
            paceBooks,
            pace,
            activity,
            hours,
            weekdays,
            months,
            genres,
            tags,
            pageSpread,
            wordSpread,
            authors,
            history,
        ).any { it is KavitaStatSection.Loading }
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
        var year by remember { mutableStateOf<Int?>(null) }
        var libraries by remember { mutableStateOf<List<KavitaLibrary>>(emptyList()) }
        var selectedLibraryIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
        var reload by remember { mutableIntStateOf(0) }
        val state = remember { StatsState() }

        LaunchedEffect(source, year, reload, selectedLibraryIds) {
            state.reset()
            val session = source.session()
            val json = session.api.json
            val userId = withContext(Dispatchers.IO) { runCatching { session.api.getAccount().id }.getOrDefault(0L) }
            val libs = withContext(Dispatchers.IO) {
                runCatching { session.catalog.libraries() }.getOrDefault(emptyList())
            }
            libraries = libs
            val activeLibraryIds = if (selectedLibraryIds.isEmpty()) {
                libs.map { it.id }
            } else {
                selectedLibraryIds.toList()
            }
            val refresh = reload > 0

            suspend fun fetch(path: String) = try {
                session.catalog.resource(path, refresh)
            } catch (failure: Exception) {
                if (failure is kotlinx.coroutines.CancellationException) throw failure
                android.util.Log.w("KavitaStats", "fetch $path failed: ${failure.message}")
                throw failure
            }
            coroutineScope {
                launch {
                    val q = KavitaStatistics.query(userId, year, libraryIds = activeLibraryIds)
                    state.profile = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            KavitaProfileStats.serializer(),
                            fetch("Stats/user-stats?$q"),
                        )
                    }
                }
                val readDeferred = async {
                    KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            KavitaUserReadStats.serializer(),
                            fetch("Stats/user-read?userId=$userId"),
                        )
                    }
                }
                launch {
                    val readSection = readDeferred.await()
                    state.read = readSection
                    val queryYear = year
                        ?: (readSection as? KavitaStatSection.Ready)?.value?.lastActiveUtc?.take(4)?.toIntOrNull()
                        ?: currentYear
                    launch {
                        val q = KavitaStatistics.query(
                            userId,
                            queryYear,
                            range = false,
                            libraryIds = activeLibraryIds,
                            booksOnly = true,
                        )
                        state.paceBooks = KavitaStatistics.section {
                            json.decodeFromJsonElement(
                                KavitaReadingPace.serializer(),
                                fetch("Stats/reading-pace?$q"),
                            )
                        }
                    }
                    launch {
                        val q = KavitaStatistics.query(
                            userId,
                            queryYear,
                            range = false,
                            libraryIds = activeLibraryIds,
                            booksOnly = false,
                        )
                        state.pace = KavitaStatistics.section {
                            json.decodeFromJsonElement(
                                KavitaReadingPace.serializer(),
                                fetch("Stats/reading-pace?$q"),
                            )
                        }
                    }
                    launch {
                        val q = KavitaStatistics.query(
                            userId,
                            queryYear,
                            range = false,
                            libraryIds = activeLibraryIds,
                        )
                        state.activity = KavitaStatistics.section {
                            KavitaStatistics.parseActivity(
                                json,
                                fetch("Stats/reading-activity?$q"),
                            )
                        }
                    }
                }
                launch {
                    val q = KavitaStatistics.query(userId, year, libraryIds = activeLibraryIds)
                    state.hours = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            KavitaTimeByHour.serializer(),
                            fetch("Stats/avg-time-by-hour?$q"),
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
                    val q = KavitaStatistics.query(userId, year, libraryIds = activeLibraryIds)
                    state.months = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            ListSerializer(KavitaMonthCount.serializer()),
                            fetch("Stats/reads-by-month?$q"),
                        )
                    }
                }
                launch {
                    val q = KavitaStatistics.query(userId, year, libraryIds = activeLibraryIds)
                    state.genres = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            KavitaStringBreakdown.serializer(),
                            fetch("Stats/genre-breakdown?$q"),
                        )
                    }
                }
                launch {
                    val q = KavitaStatistics.query(userId, year, libraryIds = activeLibraryIds)
                    state.tags = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            KavitaStringBreakdown.serializer(),
                            fetch("Stats/tag-breakdown?$q"),
                        )
                    }
                }
                launch {
                    val q = KavitaStatistics.query(userId, year, libraryIds = activeLibraryIds)
                    state.pageSpread = KavitaStatistics.section {
                        KavitaStatistics.parseSpread(json, fetch("Stats/page-spread?$q"))
                    }
                }
                launch {
                    val q = KavitaStatistics.query(userId, year, libraryIds = activeLibraryIds)
                    state.wordSpread = KavitaStatistics.section {
                        KavitaStatistics.parseSpread(json, fetch("Stats/word-spread?$q"))
                    }
                }
                launch {
                    val q = KavitaStatistics.query(userId, year, libraryIds = activeLibraryIds)
                    state.authors = KavitaStatistics.section {
                        KavitaStatistics.parseAuthors(
                            json,
                            fetch("Stats/favorite-authors?$q"),
                        )
                    }
                }
                launch {
                    val q = KavitaStatistics.query(userId, year, libraryIds = activeLibraryIds)
                    state.history = KavitaStatistics.section {
                        json.decodeFromJsonElement(
                            ListSerializer(KavitaHistoryItem.serializer()),
                            fetch("Stats/reading-history?$q&PageNumber=1&PageSize=20"),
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
            val isTablet = isTabletUi()
            val displayYear = year
                ?: (state.read as? KavitaStatSection.Ready)?.value?.lastActiveUtc?.take(4)?.toIntOrNull()
                ?: currentYear
            Column(Modifier.fillMaxSize().padding(padding)) {
                if (state.loading) {
                    EInkLinearProgressIndicator(Modifier.fillMaxWidth())
                }
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    if (isTablet) {
                        TwoPanelBox(
                            modifier = Modifier.fillMaxSize(),
                            startContent = {
                                LazyColumn(
                                    modifier = Modifier.fillMaxHeight(),
                                    contentPadding = PaddingValues(
                                        start = 12.dp,
                                        top = 12.dp,
                                        end = 6.dp,
                                        bottom = 12.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    item {
                                        YearFilterRow(year = year, currentYear = currentYear) { year = it }
                                    }
                                    if (libraries.isNotEmpty()) {
                                        item {
                                            LibraryFilterRow(
                                                libraries = libraries,
                                                selectedLibraryIds = selectedLibraryIds,
                                            ) { selectedLibraryIds = it }
                                        }
                                    }
                                    item { SummaryCard(state) }
                                    item { PaceBooksCard(state) }
                                    item { PaceComicsCard(state) }
                                    item {
                                        StatCard(MR.strings.kavita_stats_top_authors, state.authors) {
                                            AuthorList(it)
                                        }
                                    }
                                }
                            },
                            endContent = {
                                BoxWithConstraints(Modifier.fillMaxSize()) {
                                    val pairCharts = maxWidth >= 560.dp
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(
                                            start = 6.dp,
                                            top = 12.dp,
                                            end = 12.dp,
                                            bottom = 12.dp,
                                        ),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        item {
                                            StatCard(MR.strings.kavita_stats_activity, state.activity) {
                                                Heatmap(displayYear, it)
                                            }
                                        }
                                        pairedStatItems(
                                            paired = pairCharts,
                                            first = {
                                                StatCard(MR.strings.kavita_stats_by_month, state.months) {
                                                    MonthChart(year, displayYear, it)
                                                }
                                            },
                                            second = {
                                                StatCard(MR.strings.kavita_stats_by_weekday, state.weekdays) {
                                                    WeekdayChart(it)
                                                }
                                            },
                                        )
                                        item {
                                            StatCard(MR.strings.kavita_stats_by_hour, state.hours) {
                                                HourChart(it.stats)
                                            }
                                        }
                                        pairedStatItems(
                                            paired = pairCharts,
                                            first = {
                                                StatCard(MR.strings.kavita_stats_genres, state.genres) {
                                                    GenreBars(it.data)
                                                }
                                            },
                                            second = {
                                                StatCard(MR.strings.kavita_stats_tags, state.tags) {
                                                    GenreBars(it.data)
                                                }
                                            },
                                        )
                                        pairedStatItems(
                                            paired = pairCharts,
                                            first = {
                                                StatCard(MR.strings.kavita_stats_page_spread, state.pageSpread) {
                                                    SpreadChart(it)
                                                }
                                            },
                                            second = {
                                                StatCard(MR.strings.kavita_stats_word_spread, state.wordSpread) {
                                                    SpreadChart(it)
                                                }
                                            },
                                        )
                                        sessionItems(state, source, sourceId, scope, navigator)
                                    }
                                }
                            },
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            item {
                                YearFilterRow(year = year, currentYear = currentYear) { year = it }
                            }
                            if (libraries.isNotEmpty()) {
                                item {
                                    LibraryFilterRow(
                                        libraries = libraries,
                                        selectedLibraryIds = selectedLibraryIds,
                                    ) { selectedLibraryIds = it }
                                }
                            }
                            item { SummaryCard(state) }
                            item {
                                StatCard(MR.strings.kavita_stats_activity, state.activity) {
                                    Heatmap(displayYear, it)
                                }
                            }
                            item {
                                StatCard(MR.strings.kavita_stats_by_month, state.months) {
                                    MonthChart(year, displayYear, it)
                                }
                            }
                            item {
                                StatCard(MR.strings.kavita_stats_by_hour, state.hours) {
                                    HourChart(it.stats)
                                }
                            }
                            item {
                                StatCard(MR.strings.kavita_stats_by_weekday, state.weekdays) {
                                    WeekdayChart(it)
                                }
                            }
                            item { PaceBooksCard(state) }
                            item { PaceComicsCard(state) }
                            item {
                                StatCard(MR.strings.kavita_stats_genres, state.genres) {
                                    GenreBars(it.data)
                                }
                            }
                            item {
                                StatCard(MR.strings.kavita_stats_tags, state.tags) {
                                    GenreBars(it.data)
                                }
                            }
                            item {
                                StatCard(MR.strings.kavita_stats_page_spread, state.pageSpread) {
                                    SpreadChart(it)
                                }
                            }
                            item {
                                StatCard(MR.strings.kavita_stats_word_spread, state.wordSpread) {
                                    SpreadChart(it)
                                }
                            }
                            item {
                                StatCard(MR.strings.kavita_stats_top_authors, state.authors) {
                                    AuthorList(it)
                                }
                            }
                            sessionItems(state, source, sourceId, scope, navigator)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YearFilterRow(
    year: Int?,
    currentYear: Int,
    onYearChange: (Int?) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onYearChange(KavitaStatistics.previousYearFilter(year, currentYear)) }) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null)
        }
        Text(
            if (year == null) {
                stringResource(MR.strings.all)
            } else {
                stringResource(MR.strings.kavita_stats_year) + " $year"
            },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        if (year != null) {
            TextButton(onClick = { onYearChange(null) }) {
                Text(stringResource(MR.strings.all))
            }
        }
        IconButton(
            enabled = year != null,
            onClick = { onYearChange(KavitaStatistics.nextYearFilter(year, currentYear)) },
        ) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
        }
    }
}

@Composable
private fun LibraryFilterRow(
    libraries: List<KavitaLibrary>,
    selectedLibraryIds: Set<Long>,
    onSelectionChange: (Set<Long>) -> Unit,
) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            FilterChip(
                selected = selectedLibraryIds.isEmpty(),
                onClick = { onSelectionChange(emptySet()) },
                label = { Text(stringResource(MR.strings.all)) },
            )
        }
        items(libraries, key = { it.id }) { lib ->
            val selected = lib.id in selectedLibraryIds
            FilterChip(
                selected = selected,
                onClick = {
                    onSelectionChange(
                        if (selected) {
                            selectedLibraryIds - lib.id
                        } else {
                            selectedLibraryIds + lib.id
                        },
                    )
                },
                label = { Text(lib.name) },
            )
        }
    }
}

@Composable
private fun PaceBooksCard(state: StatsState) {
    StatCard(MR.strings.kavita_stats_pace_books, state.paceBooks) { pace ->
        SummaryLine(MR.strings.kavita_stats_hours, pace.hoursRead)
        SummaryLine(MR.strings.kavita_stats_words, pace.wordsRead)
        SummaryLine(MR.strings.kavita_stats_books, pace.booksRead)
    }
}

@Composable
private fun PaceComicsCard(state: StatsState) {
    StatCard(MR.strings.kavita_stats_pace_comics, state.pace) { pace ->
        SummaryLine(MR.strings.kavita_stats_hours, pace.hoursRead)
        SummaryLine(MR.strings.kavita_stats_pages, pace.pagesRead)
        SummaryLine(MR.strings.kavita_stats_comics, pace.comicsRead)
    }
}

private fun LazyListScope.pairedStatItems(
    paired: Boolean,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) {
    if (paired) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.weight(1f)) { first() }
                Box(Modifier.weight(1f)) { second() }
            }
        }
    } else {
        item { first() }
        item { second() }
    }
}

private fun LazyListScope.sessionItems(
    state: StatsState,
    source: KavitaSource,
    sourceId: Long,
    scope: CoroutineScope,
    navigator: Navigator,
) {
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
                SummaryLine(MR.strings.kavita_stats_total_pages, it.totalPagesRead)
                SummaryLine(MR.strings.kavita_stats_total_words, it.totalWordsRead)
                SummaryLine(MR.strings.kavita_stats_time_spent, formatDuration(it.timeSpentReading * 60))
                it.lastActiveUtc?.take(10)?.takeIf { date -> date.isNotBlank() }?.let { date ->
                    SummaryLine(MR.strings.kavita_stats_last_active, date)
                }
                SummaryLine(
                    MR.strings.kavita_stats_avg_week,
                    "%.1f".format(it.avgHoursPerWeekSpentReading),
                )
            }
        }
    }
}

@Composable
private fun SummaryLine(label: dev.icerock.moko.resources.StringResource, value: Long) {
    SummaryLine(label, value.toString())
}

@Composable
private fun SummaryLine(label: dev.icerock.moko.resources.StringResource, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium)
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
private fun MonthChart(year: Int?, fallbackYear: Int, stats: List<KavitaMonthCount>) {
    val targetYear = year ?: stats.maxOfOrNull { it.value.year } ?: fallbackYear
    val byMonth = stats.filter { it.value.year == targetYear }.associate { it.value.month to it.count.toFloat() }
    val locale = Locale.getDefault()
    BarChart(
        values = (1..12).map { byMonth[it] ?: 0f },
        labels = (1..12).map { Month.of(it).getDisplayName(TextStyle.NARROW, locale) },
    )
}

@Composable
private fun GenreBars(rows: List<KavitaStringCount>) {
    val nonBlank = rows.filter { !it.value.isNullOrBlank() }
    val top = nonBlank.sortedByDescending { it.count }.take(8)
    if (top.isEmpty()) {
        Text(stringResource(MR.strings.kavita_stats_no_data))
        return
    }
    val total = nonBlank.sumOf { it.count }.coerceAtLeast(1)
    val max = top.first().count.coerceAtLeast(1)
    val ink = MaterialTheme.colorScheme.onSurface
    top.forEach { row ->
        val pct = row.count * 100.0 / total
        Column {
            Text(
                "${row.value} · ${row.count} (${"%.1f".format(pct)}%)",
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
            )
            Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                drawRect(ink.copy(alpha = 0.1f), size = size)
                drawRect(ink.copy(alpha = 0.7f), size = Size(size.width * row.count / max, size.height))
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun SpreadChart(buckets: List<KavitaSpreadBucket>) {
    if (buckets.isEmpty()) {
        Text(stringResource(MR.strings.kavita_stats_no_data))
        return
    }
    BarChart(
        values = buckets.map { it.count.toFloat() },
        labels = buckets.map { it.label },
    )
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
