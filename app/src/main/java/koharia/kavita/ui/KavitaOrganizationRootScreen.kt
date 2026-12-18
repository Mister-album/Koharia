package koharia.kavita.ui

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.paging.compose.collectAsLazyPagingItems
import cafe.adriel.voyager.core.model.rememberScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import eu.kanade.core.util.ifSourcesLoaded
import eu.kanade.presentation.browse.BrowseSourceContent
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.library.components.CommonMangaItemDefaults
import eu.kanade.presentation.library.components.LibraryCompletedCorner
import eu.kanade.presentation.library.components.LibraryCornerBadgeStart
import eu.kanade.presentation.library.components.LibraryReadProgressCorner
import eu.kanade.presentation.library.components.MangaComfortableGridItem
import eu.kanade.presentation.library.components.MangaCompactGridItem
import eu.kanade.presentation.library.components.MangaListItem
import eu.kanade.presentation.library.components.MangaReadProgress
import eu.kanade.presentation.library.components.MangaReadProgressDisplay
import eu.kanade.presentation.library.components.displayText
import eu.kanade.presentation.util.Screen
import eu.kanade.tachiyomi.ui.manga.MangaScreen
import koharia.connection.ConnectionOrganizationPage
import koharia.connection.ConnectionPreferences
import koharia.connection.LocalOrganizationScreenOwner
import koharia.connection.readingQueueResumeIndex
import koharia.connection.ui.ConnectionLibraryToolbar
import koharia.connection.ui.LibraryConnectionProfilesScreen
import koharia.kavita.KavitaCbl
import koharia.kavita.KavitaChapterTitle
import koharia.kavita.KavitaCollection
import koharia.kavita.KavitaFilter
import koharia.kavita.KavitaFilterStatement
import koharia.kavita.KavitaList
import koharia.kavita.KavitaListItem
import koharia.kavita.KavitaVersion
import koharia.source.kavita.KavitaSettingsScreen
import koharia.source.kavita.KavitaSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import tachiyomi.domain.library.model.LibraryDisplayMode
import tachiyomi.domain.library.service.LibraryPreferences
import tachiyomi.domain.manga.model.MangaCover
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.Badge
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

data class KavitaOrganizationRootScreen(
    val sourceId: Long,
    val page: ConnectionOrganizationPage,
    val entryId: String? = null,
    val showNavigationUp: Boolean = true,
) : Screen() {
    @Composable
    override fun Content() = Content(pageTabs = {})

    @OptIn(ExperimentalMaterialApi::class)
    @Composable
    fun Content(pageTabs: @Composable () -> Unit, onOrganizationRefresh: () -> Unit = {}) {
        if (!ifSourcesLoaded()) {
            LoadingScreen()
            return
        }
        val source = Injekt.get<SourceManager>().get(sourceId) as? KavitaSource ?: return
        if (!source.hasValidConnection()) {
            EmptyScreen(stringRes = MR.strings.connection_unavailable)
            return
        }
        val remoteId = entryId?.toLongOrNull()
        val session = remember(source, source.instanceKey) { source.session() }
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val snackbar = remember { SnackbarHostState() }
        val libraryPreferences = remember { Injekt.get<LibraryPreferences>() }
        val displayMode by libraryPreferences.displayMode.collectAsState()
        val showLibraryReadProgress by libraryPreferences.showLibraryReadProgress.collectAsState()
        val orientation = LocalConfiguration.current.orientation
        val columnPreference = if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            libraryPreferences.landscapeColumns
        } else {
            libraryPreferences.portraitColumns
        }
        val columns by columnPreference.collectAsState()
        val gridColumns = if (columns > 0) GridCells.Fixed(columns) else GridCells.Adaptive(120.dp)
        val connections = remember { Injekt.get<ConnectionPreferences>() }
        val profiles by connections.profilesChanges().collectAsState(initial = connections.getProfiles())

        if (remoteId != null && page == ConnectionOrganizationPage.COLLECTIONS) {
            CollectionMembersContent(
                source = source,
                session = session,
                collectionId = remoteId,
                pageTabs = pageTabs,
                onOrganizationRefresh = onOrganizationRefresh,
                displayMode = displayMode,
                onDisplayModeChange = libraryPreferences.displayMode::set,
                gridColumns = gridColumns,
                profiles = profiles,
                connections = connections,
            )
            return
        }

        var collections by remember { mutableStateOf<List<KavitaCollection>>(emptyList()) }
        var readingLists by remember { mutableStateOf<List<KavitaList>>(emptyList()) }
        var readingListProgress by remember { mutableStateOf<Map<Long, KavitaReadingListProgress>>(emptyMap()) }
        var listItems by remember { mutableStateOf<List<KavitaListItem>>(emptyList()) }
        var entryTitle by remember { mutableStateOf<String?>(null) }
        var loaded by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf<Throwable?>(null) }
        var toolbarQuery by remember { mutableStateOf<String?>(null) }
        var createName by remember { mutableStateOf<String?>(null) }
        var busy by remember { mutableStateOf(false) }
        var hideCompletedItems by remember(source.instanceKey, remoteId) { mutableStateOf(false) }
        var readingListFilter by remember(source.instanceKey) { mutableStateOf(KavitaReadingListFilter.ALL) }
        val lifecycleOwner = LocalLifecycleOwner.current

        suspend fun load(refresh: Boolean, showIndicator: Boolean = true) {
            if (showIndicator || !loaded) {
                loading = true
            }
            error = null
            try {
                withContext(Dispatchers.IO) {
                    when {
                        remoteId != null && page == ConnectionOrganizationPage.READ_LISTS -> {
                            val items = session.catalog.readingListItems(remoteId, refresh)
                            val title = session.catalog.lists(refresh)
                                .firstOrNull { it.id == remoteId }
                                ?.let { it.title.ifBlank { it.name } }
                            session.checkActive()
                            listItems = items
                            entryTitle = title
                        }
                        page == ConnectionOrganizationPage.COLLECTIONS -> {
                            val data = session.catalog.collections(refresh)
                            session.checkActive()
                            collections = data
                        }
                        else -> {
                            val data = session.catalog.lists(refresh)
                            session.checkActive()
                            readingLists = data
                            loaded = true
                            val gate = Semaphore(4)
                            val progressEntries = coroutineScope {
                                data.map { list ->
                                    async {
                                        if (list.itemCount <= 0) return@async null
                                        gate.withPermit {
                                            val items = try {
                                                session.catalog.readingListItems(list.id, refresh)
                                            } catch (failure: Exception) {
                                                if (failure is CancellationException) throw failure
                                                return@withPermit null
                                            }
                                            kavitaReadingListProgress(items)?.let { list.id to it }
                                        }
                                    }
                                }.awaitAll()
                            }
                            session.checkActive()
                            readingListProgress = progressEntries.filterNotNull().toMap()
                        }
                    }
                    loaded = true
                }
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                error = failure
            } finally {
                loading = false
            }
        }

        LaunchedEffect(source.instanceKey, page, remoteId) {
            load(false)
        }

        DisposableEffect(lifecycleOwner, source.instanceKey, page, remoteId) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME &&
                    page == ConnectionOrganizationPage.READ_LISTS &&
                    loaded &&
                    !loading
                ) {
                    scope.launch { load(refresh = true, showIndicator = false) }
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        BackHandler(toolbarQuery != null) { toolbarQuery = null }

        val refresh = {
            scope.launch {
                load(true)
                onOrganizationRefresh()
            }
            Unit
        }
        val pull = rememberPullRefreshState(loading, refresh)

        val defaultTitle = stringResource(
            if (page == ConnectionOrganizationPage.COLLECTIONS) {
                MR.strings.komga_collections
            } else {
                MR.strings.komga_filter_read_lists
            },
        )
        val title = entryTitle?.takeIf { it.isNotBlank() } ?: defaultTitle

        val export = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/xml"),
        ) { uri ->
            if (uri != null && remoteId != null) {
                busy = true
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            val bytes = KavitaCbl(session.catalog, session::checkActive).export(remoteId)
                            requireNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(bytes) }
                        }
                    } catch (failure: Exception) {
                        if (failure is CancellationException) throw failure
                        snackbar.showSnackbar(context.kavitaError(failure))
                    } finally {
                        busy = false
                    }
                }
            }
        }

        val actions = buildList {
            if (remoteId != null && page == ConnectionOrganizationPage.READ_LISTS) {
                add(
                    AppBar.OverflowAction(stringResource(MR.strings.action_edit)) {
                        navigator.push(KavitaOrganizationScreen(sourceId, "ReadingList", remoteId))
                    },
                )
            } else if (remoteId == null &&
                page == ConnectionOrganizationPage.READ_LISTS &&
                source.preferences.capabilities.writable
            ) {
                add(
                    AppBar.OverflowAction(stringResource(MR.strings.action_add)) {
                        createName = ""
                    },
                )
                if (source.preferences.capabilities.version >= KavitaVersion(0, 9, 1)) {
                    add(
                        AppBar.OverflowAction(stringResource(MR.strings.kavita_cbl_import)) {
                            navigator.push(KavitaCblScreen(sourceId))
                        },
                    )
                }
            }
        }

        Scaffold(
            topBar = {
                Column {
                    ConnectionLibraryToolbar(
                        title = title,
                        searchQuery = toolbarQuery,
                        onSearchQueryChange = { toolbarQuery = it },
                        onSearch = { toolbarQuery = it },
                        onCloseSearch = { toolbarQuery = null },
                        displayMode = displayMode,
                        onDisplayModeChange = libraryPreferences.displayMode::set,
                        connectionProfiles = profiles,
                        activeConnectionId = sourceId,
                        onConnectionSelect = {
                            connections.activeConnectionId.set(it)
                            if (showNavigationUp) navigator.popUntilRoot()
                        },
                        onManageConnections = { navigator.push(LibraryConnectionProfilesScreen()) },
                        onFilterClick = {},
                        showFilterAction = false,
                        onRefresh = refresh,
                        navigateUp = if (showNavigationUp) ({ navigator.pop() }) else null,
                        showConnectionAction = profiles.size > 1,
                        additionalActions = actions,
                    )
                    pageTabs()
                    HorizontalDivider()
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Box(Modifier.fillMaxSize().pullRefresh(pull)) {
                val query = toolbarQuery.orEmpty().trim()
                if (!loaded && loading) {
                    LoadingScreen(Modifier.padding(padding))
                } else if (!loaded && error != null) {
                    KavitaShelfError(
                        error = error!!,
                        onRetry = { scope.launch { load(true) } },
                        onSettings = { navigator.push(KavitaSettingsScreen(sourceId)) },
                    )
                } else if (remoteId != null && page == ConnectionOrganizationPage.READ_LISTS) {
                    val visibleItems = listItems.filter { item ->
                        (!hideCompletedItems || !item.isCompleted) && (
                            query.isEmpty() ||
                                item.seriesName.contains(query, ignoreCase = true) ||
                                item.title.contains(query, ignoreCase = true) ||
                                KavitaChapterTitle.formatListItem(item).contains(query, ignoreCase = true)
                            )
                    }
                    val completedCount = listItems.count { it.isCompleted }
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                enabled = !busy && listItems.isNotEmpty(),
                                onClick = {
                                    val index = readingQueueResumeIndex(
                                        listItems.map { it.isCompleted },
                                        -1,
                                    ) ?: return@TextButton
                                    busy = true
                                    scope.launch {
                                        try {
                                            launchKavitaReadingListItem(
                                                context,
                                                source,
                                                remoteId,
                                                listItems[index],
                                                listItems,
                                            )
                                        } catch (failure: Exception) {
                                            if (failure is CancellationException) throw failure
                                            snackbar.showSnackbar(context.kavitaError(failure))
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                            ) {
                                Text(stringResource(MR.strings.action_resume))
                            }
                            TextButton(
                                enabled = !busy && listItems.isNotEmpty(),
                                onClick = { export.launch("$title.cbl") },
                            ) {
                                Text(stringResource(MR.strings.kavita_cbl_export))
                            }
                            FilterChip(
                                selected = hideCompletedItems,
                                onClick = { hideCompletedItems = !hideCompletedItems },
                                label = { Text(stringResource(MR.strings.action_filter_unread)) },
                            )
                            if (listItems.isNotEmpty()) {
                                Text(
                                    text = "$completedCount/${listItems.size}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (visibleItems.isEmpty()) {
                            EmptyScreen(stringResource(MR.strings.no_results_found), Modifier.weight(1f))
                        } else {
                            OrganizationGridOrList(
                                items = visibleItems,
                                key = { "${it.id}-${it.chapterId}-${it.order}" },
                                label = {
                                    val name = listOf(
                                        it.seriesName,
                                        KavitaChapterTitle.formatListItem(it),
                                    ).filter { s ->
                                        s.isNotBlank()
                                    }.joinToString(" — ")
                                    "${it.order + 1}. $name"
                                },
                                badge = { (it.order + 1).toString() },
                                completed = { it.isCompleted },
                                readProgress = { item ->
                                    if (showLibraryReadProgress && !item.isCompleted && item.pagesTotal > 0) {
                                        MangaReadProgress(
                                            readCount = (item.pagesRead.toLong() * 100 / item.pagesTotal).coerceIn(
                                                0,
                                                99,
                                            ),
                                            totalChapterCount = 100,
                                            display = MangaReadProgressDisplay.PERCENTAGE,
                                        )
                                    } else {
                                        null
                                    }
                                },
                                cover = { item ->
                                    MangaCover(
                                        mangaId = item.chapterId.takeIf { it > 0 } ?: item.seriesId,
                                        sourceId = sourceId,
                                        isMangaFavorite = false,
                                        url = if (item.chapterId > 0) {
                                            session.api.chapterCover(item.chapterId)
                                        } else {
                                            session.api.cover(item.seriesId)
                                        },
                                        lastModified = 0L,
                                    )
                                },
                                mode = displayMode,
                                columns = gridColumns,
                                padding = PaddingValues(0.dp),
                                onClick = { item ->
                                    if (busy) return@OrganizationGridOrList
                                    busy = true
                                    scope.launch {
                                        try {
                                            launchKavitaReadingListItem(context, source, remoteId, item, listItems)
                                        } catch (failure: Exception) {
                                            if (failure is CancellationException) throw failure
                                            snackbar.showSnackbar(context.kavitaError(failure))
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                            )
                        }
                    }
                } else if (page == ConnectionOrganizationPage.COLLECTIONS) {
                    val visible = collections.filter {
                        query.isEmpty() || it.title.contains(query, ignoreCase = true)
                    }
                    if (visible.isEmpty()) {
                        EmptyScreen(stringResource(MR.strings.no_results_found), Modifier.padding(padding))
                    } else {
                        OrganizationGridOrList(
                            items = visible,
                            key = { it.id },
                            label = { it.title },
                            badge = { it.itemCount.takeIf { c -> c > 0 }?.toString() },
                            cover = { item ->
                                MangaCover(
                                    mangaId = item.id,
                                    sourceId = sourceId,
                                    isMangaFavorite = false,
                                    url = session.api.collectionCover(item.id),
                                    lastModified = 0L,
                                )
                            },
                            mode = displayMode,
                            columns = gridColumns,
                            padding = padding,
                            onClick = { item ->
                                navigator.push(copy(entryId = item.id.toString(), showNavigationUp = true))
                            },
                            onLongClick = { item ->
                                navigator.push(KavitaOrganizationScreen(sourceId, "Collection", item.id))
                            },
                        )
                    }
                } else {
                    val visible = filterAndSortKavitaReadingLists(
                        readingLists,
                        readingListProgress,
                        readingListFilter,
                    ).filter {
                        query.isEmpty() || it.title.ifBlank { it.name }.contains(query, ignoreCase = true)
                    }
                    Column(Modifier.fillMaxSize().padding(padding)) {
                        if (readingLists.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilterChip(
                                    selected = readingListFilter == KavitaReadingListFilter.ALL,
                                    onClick = { readingListFilter = KavitaReadingListFilter.ALL },
                                    label = { Text(stringResource(MR.strings.all)) },
                                )
                                FilterChip(
                                    selected = readingListFilter == KavitaReadingListFilter.READING,
                                    onClick = { readingListFilter = KavitaReadingListFilter.READING },
                                    label = { Text(stringResource(MR.strings.reading)) },
                                )
                                FilterChip(
                                    selected = readingListFilter == KavitaReadingListFilter.UNREAD,
                                    onClick = { readingListFilter = KavitaReadingListFilter.UNREAD },
                                    label = { Text(stringResource(MR.strings.action_filter_unread)) },
                                )
                                FilterChip(
                                    selected = readingListFilter == KavitaReadingListFilter.COMPLETED,
                                    onClick = { readingListFilter = KavitaReadingListFilter.COMPLETED },
                                    label = { Text(stringResource(MR.strings.completed)) },
                                )
                            }
                        }
                        if (visible.isEmpty()) {
                            EmptyScreen(stringResource(MR.strings.no_results_found), Modifier.weight(1f))
                        } else {
                            OrganizationGridOrList(
                                items = visible,
                                key = { it.id },
                                label = { it.title.ifBlank { it.name } },
                                badge = { it.itemCount.takeIf { c -> c > 0 }?.toString() },
                                completed = { readingListProgress[it.id]?.isCompleted == true },
                                readProgress = { item ->
                                    if (showLibraryReadProgress) {
                                        readingListProgress[item.id]
                                            ?.takeUnless { it.isCompleted }
                                            ?.let {
                                                MangaReadProgress(
                                                    readCount = it.percentage.toLong(),
                                                    totalChapterCount = 100,
                                                    display = MangaReadProgressDisplay.PERCENTAGE,
                                                )
                                            }
                                    } else {
                                        null
                                    }
                                },
                                cover = { item ->
                                    MangaCover(
                                        mangaId = item.id,
                                        sourceId = sourceId,
                                        isMangaFavorite = false,
                                        url = session.api.readingListCover(item.id),
                                        lastModified = 0L,
                                    )
                                },
                                mode = displayMode,
                                columns = gridColumns,
                                padding = PaddingValues(0.dp),
                                onClick = { item ->
                                    navigator.push(copy(entryId = item.id.toString(), showNavigationUp = true))
                                },
                                onLongClick = { item ->
                                    navigator.push(KavitaOrganizationScreen(sourceId, "ReadingList", item.id))
                                },
                            )
                        }
                    }
                }
                PullRefreshIndicator(
                    loading,
                    pull,
                    Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding()),
                )
            }
        }

        if (createName != null) {
            AlertDialog(
                onDismissRequest = { if (!busy) createName = null },
                title = { Text(stringResource(MR.strings.kavita_reading_lists)) },
                text = { OutlinedTextField(createName.orEmpty(), { createName = it }, singleLine = true) },
                confirmButton = {
                    TextButton(enabled = !createName.isNullOrBlank() && !busy, onClick = {
                        val name = createName.orEmpty()
                        createName = null
                        busy = true
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    session.organization.createList(name)
                                }
                                load(true)
                                onOrganizationRefresh()
                            } catch (failure: Exception) {
                                if (failure is CancellationException) throw failure
                                snackbar.showSnackbar(context.kavitaError(failure))
                            } finally {
                                busy = false
                            }
                        }
                    }) { Text(stringResource(MR.strings.action_add)) }
                },
                dismissButton = {
                    TextButton(onClick = { createName = null }) { Text(stringResource(MR.strings.action_cancel)) }
                },
            )
        }
    }

    @OptIn(ExperimentalMaterialApi::class)
    @Composable
    private fun CollectionMembersContent(
        source: KavitaSource,
        session: KavitaSource.Session,
        collectionId: Long,
        pageTabs: @Composable () -> Unit,
        onOrganizationRefresh: () -> Unit,
        displayMode: LibraryDisplayMode,
        onDisplayModeChange: (LibraryDisplayMode) -> Unit,
        gridColumns: GridCells,
        profiles: List<koharia.connection.LibraryConnectionProfile>,
        connections: ConnectionPreferences,
    ) {
        val navigator = LocalNavigator.currentOrThrow
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val snackbar = remember { SnackbarHostState() }
        val filterJson = remember(collectionId) {
            session.api.json.encodeToString(
                KavitaFilter(listOf(KavitaFilterStatement(7, 0, collectionId.toString()))),
            )
        }
        val modelOwner = LocalOrganizationScreenOwner.current ?: this
        val model = modelOwner.rememberScreenModel(tag = "${source.instanceKey}:collection:$collectionId") {
            KavitaLibraryScreenModel(source, initialQuery = null, filterJson = filterJson)
        }
        val state by model.state.collectAsState()
        val readProgressByUrl by model.readProgressByUrl.collectAsState()
        val readingUnitCounts by model.readingUnitCounts.collectAsState()
        val showLibraryReadProgress by Injekt.get<LibraryPreferences>().showLibraryReadProgress.collectAsState()
        val pages = model.pages.collectAsLazyPagingItems()
        var collectionTitle by remember { mutableStateOf<String?>(null) }
        var opening by remember { mutableStateOf(false) }

        LaunchedEffect(source.instanceKey, collectionId) {
            runCatching {
                withContext(Dispatchers.IO) {
                    session.catalog.collections(false).firstOrNull { it.id == collectionId }?.title
                }
            }.getOrNull()?.let { collectionTitle = it }
        }

        BackHandler(state.toolbarQuery != null) { model.exitSearch() }

        val refresh = {
            model.refresh()
            onOrganizationRefresh()
        }
        val pull = rememberPullRefreshState(state.refreshing, refresh)

        Scaffold(
            topBar = {
                Column {
                    ConnectionLibraryToolbar(
                        title = collectionTitle ?: stringResource(MR.strings.komga_collections),
                        searchQuery = state.toolbarQuery,
                        onSearchQueryChange = model::setToolbarQuery,
                        onSearch = model::search,
                        onCloseSearch = model::exitSearch,
                        displayMode = displayMode,
                        onDisplayModeChange = onDisplayModeChange,
                        connectionProfiles = profiles,
                        activeConnectionId = sourceId,
                        onConnectionSelect = {
                            connections.activeConnectionId.set(it)
                            if (showNavigationUp) navigator.popUntilRoot()
                        },
                        onManageConnections = { navigator.push(LibraryConnectionProfilesScreen()) },
                        onFilterClick = {},
                        showFilterAction = false,
                        onRefresh = refresh,
                        navigateUp = if (showNavigationUp) ({ navigator.pop() }) else null,
                        showConnectionAction = profiles.size > 1,
                        additionalActions = listOf(
                            AppBar.OverflowAction(stringResource(MR.strings.action_edit)) {
                                navigator.push(KavitaOrganizationScreen(sourceId, "Collection", collectionId))
                            },
                        ),
                    )
                    pageTabs()
                    HorizontalDivider()
                }
            },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).pullRefresh(pull)) {
                BrowseSourceContent(
                    modifier = Modifier.fillMaxSize(),
                    source = source,
                    mangaList = pages,
                    columns = gridColumns,
                    displayMode = displayMode,
                    snackbarHostState = snackbar,
                    contentPadding = PaddingValues(0.dp),
                    showLibraryBadges = false,
                    readProgress = if (showLibraryReadProgress) {
                        { manga -> readProgressByUrl[manga.url] }
                    } else {
                        null
                    },
                    readingUnitCount = { manga -> readingUnitCounts[manga.url] },
                    onWebViewClick = { navigator.push(KavitaSettingsScreen(sourceId)) },
                    onHelpClick = { navigator.push(KavitaSettingsScreen(sourceId)) },
                    onMangaClick = { manga ->
                        if (opening) return@BrowseSourceContent
                        opening = true
                        scope.launch {
                            try {
                                val local = withContext(Dispatchers.IO) { source.materialize(manga) }
                                navigator.push(MangaScreen(local.id))
                            } catch (failure: Exception) {
                                if (failure is CancellationException) throw failure
                                snackbar.showSnackbar(context.kavitaError(failure))
                            } finally {
                                opening = false
                            }
                        }
                    },
                    onMangaLongClick = {},
                    onRefresh = refresh,
                )
                PullRefreshIndicator(state.refreshing, pull, Modifier.align(Alignment.TopCenter))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun <T> OrganizationGridOrList(
    items: List<T>,
    key: (T) -> Any,
    label: (T) -> String,
    badge: (T) -> String?,
    cover: (T) -> MangaCover,
    mode: LibraryDisplayMode,
    columns: GridCells,
    padding: PaddingValues,
    onClick: (T) -> Unit,
    onLongClick: (T) -> Unit = {},
    header: (@Composable () -> Unit)? = null,
    readProgress: (T) -> MangaReadProgress? = { null },
    completed: (T) -> Boolean = { false },
) {
    if (mode == LibraryDisplayMode.List) {
        LazyColumn(contentPadding = padding) {
            if (header != null) {
                item { header() }
            }
            items(items, key = key) { item ->
                val progressText = readProgress(item)?.displayText()
                val isCompleted = completed(item)
                MangaListItem(
                    coverData = cover(item),
                    title = label(item),
                    onClick = { onClick(item) },
                    onLongClick = { onLongClick(item) },
                    badge = {
                        badge(item)?.let { Badge(text = it) }
                        if (isCompleted) {
                            Badge(
                                imageVector = Icons.Filled.Check,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                iconColor = MaterialTheme.colorScheme.primary,
                            )
                        } else {
                            progressText?.let { Badge(text = it) }
                        }
                    },
                )
            }
        }
    } else {
        val gridCacheWindow = remember { LazyLayoutCacheWindow(aheadFraction = 0.5f, behindFraction = 0.2f) }
        val gridState = rememberLazyGridState(cacheWindow = gridCacheWindow)
        LazyVerticalGrid(
            state = gridState,
            columns = columns,
            contentPadding = PaddingValues(
                start = padding.calculateLeftPadding(LayoutDirection.Ltr) + 8.dp,
                top = padding.calculateTopPadding() + 8.dp,
                end = padding.calculateRightPadding(LayoutDirection.Ltr) + 8.dp,
                bottom = padding.calculateBottomPadding() + 8.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(CommonMangaItemDefaults.GridHorizontalSpacer),
            verticalArrangement = Arrangement.spacedBy(CommonMangaItemDefaults.GridVerticalSpacer),
        ) {
            if (header != null) {
                item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header() }
            }
            items(items, key = key, contentType = { mode }) { item ->
                val badgeText = badge(item)
                val progress = readProgress(item)
                val progressText = progress?.displayText()
                val isCompleted = completed(item)
                val coverOverlay: (@Composable BoxScope.() -> Unit)? =
                    if (badgeText != null || isCompleted || (progress != null && progressText != null)) {
                        {
                            if (badgeText != null) {
                                LibraryCornerBadgeStart(
                                    text = badgeText,
                                    modifier = Modifier.align(Alignment.TopStart),
                                )
                            }
                            if (isCompleted) {
                                LibraryCompletedCorner(
                                    modifier = Modifier.align(Alignment.TopEnd),
                                )
                            } else if (progress != null && progressText != null) {
                                LibraryReadProgressCorner(
                                    readCount = progress.readCount,
                                    totalChapterCount = progress.totalChapterCount,
                                    text = progressText,
                                    modifier = Modifier.align(Alignment.TopEnd),
                                )
                            }
                        }
                    } else {
                        null
                    }
                if (mode == LibraryDisplayMode.ComfortableGrid) {
                    MangaComfortableGridItem(
                        coverData = cover(item),
                        title = label(item),
                        onClick = { onClick(item) },
                        onLongClick = { onLongClick(item) },
                        coverOverlay = coverOverlay,
                    )
                } else {
                    MangaCompactGridItem(
                        coverData = cover(item),
                        onClick = { onClick(item) },
                        onLongClick = { onLongClick(item) },
                        title = label(item).takeUnless { mode == LibraryDisplayMode.CoverOnlyGrid },
                        coverOverlay = coverOverlay,
                    )
                }
            }
        }
    }
}

internal data class KavitaReadingListProgress(
    val percentage: Int,
    val isCompleted: Boolean,
)

internal enum class KavitaReadingListFilter {
    ALL,
    READING,
    UNREAD,
    COMPLETED,
}

internal fun filterAndSortKavitaReadingLists(
    lists: List<KavitaList>,
    progressById: Map<Long, KavitaReadingListProgress>,
    filter: KavitaReadingListFilter,
): List<KavitaList> {
    val filtered = when (filter) {
        KavitaReadingListFilter.ALL -> lists
        KavitaReadingListFilter.READING -> lists.filter { list ->
            val p = progressById[list.id]
            p != null && !p.isCompleted && p.percentage > 0
        }
        KavitaReadingListFilter.UNREAD -> lists.filter { list ->
            val p = progressById[list.id]
            p == null || (!p.isCompleted && p.percentage == 0)
        }
        KavitaReadingListFilter.COMPLETED -> lists.filter { list ->
            progressById[list.id]?.isCompleted == true
        }
    }
    return if (filter == KavitaReadingListFilter.ALL) {
        filtered.sortedBy { progressById[it.id]?.isCompleted == true }
    } else {
        filtered
    }
}

internal fun kavitaReadingListProgress(items: List<KavitaListItem>): KavitaReadingListProgress? {
    if (items.isEmpty()) return null
    if (items.all { it.isCompleted }) {
        return KavitaReadingListProgress(percentage = 100, isCompleted = true)
    }
    val totalPages = items.sumOf { it.pagesTotal.coerceAtLeast(0).toLong() }
    if (totalPages <= 0L) return null
    val readPages = items.sumOf {
        val total = it.pagesTotal.coerceAtLeast(0)
        it.pagesRead.coerceIn(0, total).toLong()
    }
    val percentage = ((readPages * 100L) / totalPages).toInt().coerceIn(0, 99)
    return KavitaReadingListProgress(percentage = percentage, isCompleted = false)
}
