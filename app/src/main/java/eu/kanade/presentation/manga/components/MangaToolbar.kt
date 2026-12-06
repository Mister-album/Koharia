package eu.kanade.presentation.manga.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.ViewModule
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import eu.kanade.presentation.components.AppBar
import eu.kanade.presentation.components.AppBarActions
import eu.kanade.presentation.components.AppBarTitle
import eu.kanade.presentation.components.DownloadDropdownMenu
import eu.kanade.presentation.components.DropdownMenu
import eu.kanade.presentation.components.RadioMenuItem
import eu.kanade.presentation.manga.DownloadAction
import kotlinx.collections.immutable.persistentListOf
import tachiyomi.domain.manga.model.Manga
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.theme.active

@Composable
fun MangaToolbar(
    title: String,
    hasFilters: Boolean,
    isConnectionCacheMode: Boolean,
    chapterCoverDisplayMode: Long?,
    navigateUp: () -> Unit,
    onClickFilter: () -> Unit,
    onChapterCoverDisplayModeChange: (Long) -> Unit,
    onClickShare: (() -> Unit)?,
    onClickDownload: ((DownloadAction) -> Unit)?,
    onClickEditSeriesDetails: (() -> Unit)?,
    onClickEditCategory: (() -> Unit)?,
    editCategoryAsLibraryShelf: Boolean,
    onClickRefresh: () -> Unit,
    onClickMigrate: (() -> Unit)?,
    onClickEditNotes: () -> Unit,

    // For action mode
    actionModeCounter: Int,
    onCancelActionMode: () -> Unit,
    onSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,

    titleAlphaProvider: () -> Float,
    backgroundAlphaProvider: () -> Float,
    modifier: Modifier = Modifier,
    onClickConnectionActions: (() -> Unit)? = null,
    additionalActions: List<AppBar.AppBarAction> = emptyList(),
    onClickTextReplacement: (() -> Unit)? = null,
) {
    val isActionMode = actionModeCounter > 0
    AppBar(
        titleContent = {
            if (isActionMode) {
                AppBarTitle(actionModeCounter.toString())
            } else {
                AppBarTitle(title, modifier = Modifier.alpha(titleAlphaProvider()))
            }
        },
        modifier = modifier,
        backgroundColor = MaterialTheme.colorScheme
            .surfaceColorAtElevation(3.dp)
            .copy(alpha = if (isActionMode) 1f else backgroundAlphaProvider()),
        navigateUp = navigateUp,
        actions = {
            var downloadExpanded by remember { mutableStateOf(false) }
            var displayModeExpanded by remember { mutableStateOf(false) }
            if (onClickDownload != null) {
                val onDismissRequest = { downloadExpanded = false }
                DownloadDropdownMenu(
                    expanded = downloadExpanded,
                    onDismissRequest = onDismissRequest,
                    onDownloadClicked = onClickDownload,
                    isConnectionCacheMode = isConnectionCacheMode,
                )
            }

            val filterTint = if (hasFilters) MaterialTheme.colorScheme.active else LocalContentColor.current
            AppBarActions(
                actions = persistentListOf<AppBar.AppBarAction>().builder().apply {
                    if (isActionMode) {
                        if (onClickTextReplacement != null) {
                            add(
                                AppBar.OverflowAction(
                                    title = stringResource(MR.strings.replacement_title),
                                    onClick = onClickTextReplacement,
                                ),
                            )
                        }
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.action_select_all),
                                icon = Icons.Outlined.SelectAll,
                                onClick = onSelectAll,
                            ),
                        )
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.action_select_inverse),
                                icon = Icons.Outlined.FlipToBack,
                                onClick = onInvertSelection,
                            ),
                        )
                        return@apply
                    }
                    addAll(additionalActions)
                    if (chapterCoverDisplayMode != null) {
                        add(
                            AppBar.Action(
                                title = stringResource(MR.strings.action_display_mode),
                                icon = if (!Manga.isChapterCoverGridMode(chapterCoverDisplayMode)) {
                                    Icons.AutoMirrored.Filled.ViewList
                                } else {
                                    Icons.Filled.ViewModule
                                },
                                onClick = { displayModeExpanded = true },
                            ),
                        )
                    }
                    add(
                        AppBar.Action(
                            title = stringResource(MR.strings.action_filter),
                            icon = Icons.Outlined.FilterList,
                            iconTint = filterTint,
                            onClick = onClickFilter,
                        ),
                    )
                    if (onClickDownload != null) {
                        add(
                            AppBar.Action(
                                title = stringResource(
                                    if (isConnectionCacheMode) {
                                        MR.strings.komga_action_cache
                                    } else {
                                        MR.strings.manga_download
                                    },
                                ),
                                icon = Icons.Outlined.Download,
                                onClick = { downloadExpanded = !downloadExpanded },
                            ),
                        )
                    }
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_webview_refresh),
                            onClick = onClickRefresh,
                        ),
                    )
                    if (onClickConnectionActions != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.connection_series_actions),
                                onClick = onClickConnectionActions,
                            ),
                        )
                    }
                    if (onClickEditSeriesDetails != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_edit_series_details),
                                onClick = onClickEditSeriesDetails,
                            ),
                        )
                    }
                    if (onClickEditCategory != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(
                                    if (editCategoryAsLibraryShelf) {
                                        MR.strings.local_library_move_to_bookshelf
                                    } else {
                                        MR.strings.action_edit_categories
                                    },
                                ),
                                onClick = onClickEditCategory,
                            ),
                        )
                    }
                    if (onClickMigrate != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_migrate),
                                onClick = onClickMigrate,
                            ),
                        )
                    }
                    if (onClickShare != null) {
                        add(
                            AppBar.OverflowAction(
                                title = stringResource(MR.strings.action_share),
                                onClick = onClickShare,
                            ),
                        )
                    }
                    add(
                        AppBar.OverflowAction(
                            title = stringResource(MR.strings.action_notes),
                            onClick = onClickEditNotes,
                        ),
                    )
                }
                    .build(),
            )

            if (!isActionMode && chapterCoverDisplayMode != null) {
                DropdownMenu(
                    expanded = displayModeExpanded,
                    onDismissRequest = { displayModeExpanded = false },
                ) {
                    listOf(
                        MR.strings.action_display_comfortable_grid to
                            Manga.CHAPTER_COVER_DISPLAY_COMFORTABLE,
                        MR.strings.action_display_grid to Manga.CHAPTER_COVER_DISPLAY_COVER_AND_TITLE,
                        MR.strings.action_display_cover_only_grid to Manga.CHAPTER_COVER_DISPLAY_COVER,
                        MR.strings.action_display_thumbnail_list to Manga.CHAPTER_COVER_DISPLAY_THUMBNAIL_LIST,
                        MR.strings.action_display_list to Manga.CHAPTER_COVER_DISPLAY_TEXT,
                    ).forEach { (titleRes, mode) ->
                        RadioMenuItem(
                            text = { Text(text = stringResource(titleRes)) },
                            isChecked = chapterCoverDisplayMode == mode,
                        ) {
                            displayModeExpanded = false
                            onChapterCoverDisplayModeChange(mode)
                        }
                    }
                }
            }
        },
        isActionMode = isActionMode,
        onCancelActionMode = onCancelActionMode,
    )
}
