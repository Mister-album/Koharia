package koharia.kavita.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.library.components.LibraryReadProgressCorner
import eu.kanade.presentation.library.components.MangaCompactGridItem
import eu.kanade.presentation.library.components.MangaReadProgress
import eu.kanade.presentation.library.components.MangaReadProgressDisplay
import eu.kanade.presentation.library.components.displayText
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import koharia.kavita.KavitaFilter
import koharia.kavita.KavitaFilterStatement
import koharia.kavita.KavitaSeries
import koharia.kavita.KavitaSort
import koharia.kavita.longValue
import koharia.kavita.textValue
import koharia.source.kavita.KavitaSettingsScreen
import koharia.source.kavita.KavitaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import tachiyomi.presentation.core.util.collectAsState as collectPrefAsState

internal fun kavitaBuiltinDashboardFilter(name: String): KavitaFilter? = when (name) {
    "on-deck" -> KavitaFilter(
        statements = listOf(
            KavitaFilterStatement(20, 1, "0"),
            KavitaFilterStatement(20, 3, "100"),
        ),
    )
    "recently-updated" -> KavitaFilter(sortOptions = KavitaSort(4, false))
    "newly-added" -> KavitaFilter(sortOptions = KavitaSort(2, false))
    "want-to-read" -> KavitaFilter(statements = listOf(KavitaFilterStatement(26, 0, "true")))
    "all-series" -> KavitaFilter()
    else -> null
}

private data class KavitaHomeShelf(
    val id: Long,
    val row: JsonObject,
    val filterJson: String?,
    val series: List<KavitaSeries>,
)

class KavitaHomeScreen(private val sourceId: Long) : Screen() {
    @OptIn(ExperimentalMaterialApi::class, ExperimentalFoundationApi::class)
    @Composable
    override fun Content() {
        val source = Injekt.get<SourceManager>().get(sourceId) as? KavitaSource
        if (source == null || !source.hasValidConnection()) {
            EmptyScreen(stringRes = MR.strings.connection_unavailable)
            return
        }
        val session = remember(source) { source.session() }
        val navigator = LocalNavigator.currentOrThrow
        val scope = rememberCoroutineScope()
        val dashboardRevision by source.dashboardRevision.collectAsState()
        val visibleLibrariesRevision by source.visibleLibrariesRevision.collectAsState()
        val showReadProgress by remember {
            Injekt.get<LibraryPreferences>().showLibraryReadProgress
        }.collectPrefAsState()
        var shelves by remember { mutableStateOf<List<KavitaHomeShelf>>(emptyList()) }
        var loaded by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(false) }
        var opening by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<Throwable?>(null) }

        suspend fun load(refresh: Boolean) {
            loading = true
            try {
                val loadedShelves = withContext(Dispatchers.IO) {
                    val rows = session.catalog.resource("Stream/dashboard?visibleOnly=true", refresh)
                        .jsonArray
                        .map { it.jsonObject }
                        .filter { it["visible"]?.jsonPrimitive?.booleanOrNull != false }
                        .sortedBy { it.longValue("order") }
                    val visibleLibIds = source.preferences.visibleLibraryIds
                    coroutineScope {
                        rows.map { row ->
                            async {
                                val id = row.longValue("id")
                                val smartFilterId = row.longValue("smartFilterId")
                                val encoded = row.textValue("smartFilterEncoded")
                                val entityType = row.longValue("entityType")
                                val filter: KavitaFilter? = when {
                                    smartFilterId > 0 && encoded.isNotBlank() && entityType == 0L -> {
                                        val decoded = session.catalog.postResource(
                                            "Filter/decode",
                                            buildJsonObject { put("encodedFilter", encoded) },
                                            refresh,
                                        )
                                        runCatching {
                                            session.api.json.decodeFromString<KavitaFilter>(decoded.toString())
                                        }.getOrNull()
                                    }
                                    else -> kavitaBuiltinDashboardFilter(row.textValue("name"))
                                }
                                if (filter == null) return@async null
                                val items = session.catalog.page(1, filter).items
                                    .let { list ->
                                        if (visibleLibIds == null) list else list.filter { it.libraryId in visibleLibIds }
                                    }
                                    .take(20)
                                if (items.isEmpty()) return@async null
                                val filterJson = runCatching { session.api.json.encodeToString(filter) }.getOrNull()
                                KavitaHomeShelf(id = id, row = row, filterJson = filterJson, series = items)
                            }
                        }.awaitAll().filterNotNull()
                    }
                }
                session.checkActive()
                shelves = loadedShelves
                error = null
                loaded = true
            } catch (failure: Throwable) {
                if (failure is CancellationException) throw failure
                error = failure
            } finally {
                loading = false
            }
        }

        LaunchedEffect(session, dashboardRevision, visibleLibrariesRevision) {
            load(refresh = dashboardRevision > 0L)
        }

        val pull = rememberPullRefreshState(loading && loaded, { scope.launch { load(true) } })
        Scaffold(
            topBar = {
                AppBar(
                    title = stringResource(MR.strings.label_home),
                    actions = {
                        IconButton(onClick = { navigator.push(KavitaDashboardScreen(sourceId)) }) {
                            Icon(
                                Icons.Outlined.Tune,
                                contentDescription = stringResource(MR.strings.kavita_dashboard),
                            )
                        }
                        IconButton(enabled = !loading, onClick = { scope.launch { load(true) } }) {
                            Icon(
                                Icons.Outlined.Refresh,
                                contentDescription = stringResource(MR.strings.connection_refresh),
                            )
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().pullRefresh(pull)) {
                when {
                    !loaded && loading -> LoadingScreen(Modifier.padding(padding))
                    !loaded && error != null -> KavitaShelfError(
                        error = error!!,
                        onRetry = { scope.launch { load(true) } },
                        onSettings = { navigator.push(KavitaSettingsScreen(sourceId)) },
                    )
                    loaded && shelves.isEmpty() -> Box(
                        Modifier.fillMaxSize().padding(padding).padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(MR.strings.kavita_home_empty),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            TextButton(onClick = { navigator.push(KavitaDashboardScreen(sourceId)) }) {
                                Text(stringResource(MR.strings.kavita_dashboard))
                            }
                        }
                    }
                    else -> {
                        val cacheWindow = remember { LazyLayoutCacheWindow(aheadFraction = 0.5f, behindFraction = 0.2f) }
                        val listState = rememberLazyListState(cacheWindow = cacheWindow)
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                top = padding.calculateTopPadding() + 8.dp,
                                bottom = padding.calculateBottomPadding() + 16.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            items(shelves, key = { it.id }, contentType = { "shelf" }) { shelf ->
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = dashboardTitle(shelf.row),
                                            style = MaterialTheme.typography.titleMedium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        shelf.filterJson?.let { json ->
                                            TextButton(onClick = {
                                                navigator.push(KavitaLibraryScreen(sourceId, null, true, json))
                                            }) {
                                                Text(stringResource(MR.strings.kavita_home_see_all))
                                            }
                                        }
                                    }
                                    val rowState = rememberLazyListState(cacheWindow = cacheWindow)
                                    LazyRow(
                                        state = rowState,
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                    items(
                                        shelf.series,
                                        key = { "${shelf.id}-${it.id}" },
                                        contentType = { "series_card" },
                                    ) { series ->
                                        val readProgress = remember(showReadProgress, series.pages, series.pagesRead) {
                                            if (showReadProgress && series.pages > 0) {
                                                MangaReadProgress(
                                                    readCount = (series.pagesRead.toLong() * 100 / series.pages)
                                                        .coerceIn(0, 100),
                                                    totalChapterCount = 100,
                                                    display = MangaReadProgressDisplay.PERCENTAGE,
                                                )
                                            } else {
                                                null
                                            }
                                        }
                                        val readProgressText = readProgress?.displayText()
                                        val coverData = remember(sourceId, series.id, series.coverImage) {
                                            MangaCover(
                                                mangaId = series.id,
                                                sourceId = sourceId,
                                                isMangaFavorite = false,
                                                url = session.api.cover(series.id, series.coverImage),
                                                lastModified = 0L,
                                            )
                                        }
                                        val title = remember(series.localizedName, series.name) {
                                            series.localizedName.ifBlank { series.name }
                                        }
                                        Box(Modifier.width(132.dp)) {
                                            MangaCompactGridItem(
                                                coverData = coverData,
                                                title = title,
                                                coverOverlay = if (readProgress != null && readProgressText != null) {
                                                    {
                                                        LibraryReadProgressCorner(
                                                            readCount = readProgress.readCount,
                                                            totalChapterCount = readProgress.totalChapterCount,
                                                            text = readProgressText,
                                                            modifier = Modifier.align(Alignment.TopEnd),
                                                        )
                                                    }
                                                } else {
                                                    null
                                                },
                                                onClick = {
                                                    if (opening) return@MangaCompactGridItem
                                                    opening = true
                                                    scope.launch {
                                                        try {
                                                            val manga = withContext(Dispatchers.IO) {
                                                                session.checkActive()
                                                                source.materialize(source.toManga(series, session))
                                                            }
                                                            session.checkActive()
                                                            navigator.push(
                                                                MangaScreen(manga.id, true, sourceId, manga.url),
                                                            )
                                                        } finally {
                                                            opening = false
                                                        }
                                                    }
                                                },
                                                onLongClick = {},
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                }
                PullRefreshIndicator(loading && loaded, pull, Modifier.align(Alignment.TopCenter))
            }
        }
    }
}
