package koharia.kavita.ui

import android.content.Context
import eu.kanade.domain.chapter.interactor.SyncChaptersWithSource
import eu.kanade.domain.manga.model.toSManga
import koharia.connection.ChapterFetchOrigin
import koharia.connection.ConnectionReadingQueueController
import koharia.epub.EpubReaderLauncher
import koharia.kavita.KavitaListItem
import koharia.source.kavita.KavitaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tachiyomi.domain.chapter.repository.ChapterRepository
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

internal suspend fun launchKavitaReadingListItem(
    context: Context,
    source: KavitaSource,
    readingListId: Long,
    item: KavitaListItem,
    allItems: List<KavitaListItem>,
) {
    val session = source.session()
    val chapter = withContext(Dispatchers.IO) {
        val manga = source.materialize(
            source.toManga(session.catalog.series(item.seriesId)),
        )
        Injekt.get<SyncChaptersWithSource>().fetchAndSync(
            manga,
            source,
            ChapterFetchOrigin.OPEN,
        )
        Injekt.get<ChapterRepository>().getChapterByMangaId(manga.id).first {
            session.identity.chapter(it.url).chapterId == item.chapterId
        }
    }
    val queue = withContext(Dispatchers.IO) {
        source.createReadingQueue(
            session.catalog.lists().firstOrNull {
                it.id == readingListId
            }?.title.orEmpty(),
            allItems,
        )
    }
    val intent = EpubReaderLauncher().resolveIntent(
        context,
        chapter.mangaId,
        chapter.id,
    )
    context.startActivity(
        ConnectionReadingQueueController.attach(
            intent,
            source.id,
            queue,
            chapter.url,
        ),
    )
}
