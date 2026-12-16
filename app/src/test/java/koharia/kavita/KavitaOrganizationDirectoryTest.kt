package koharia.kavita

import com.sun.net.httpserver.HttpServer
import koharia.connection.ConnectionOrganizationEntry
import koharia.connection.ConnectionOrganizationPage
import koharia.kavita.ui.KavitaReadingListFilter
import koharia.kavita.ui.KavitaReadingListProgress
import koharia.kavita.ui.filterAndSortKavitaReadingLists
import koharia.kavita.ui.kavitaReadingListProgress
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetSocketAddress

class KavitaOrganizationDirectoryTest {
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { exchange ->
            val path = exchange.requestURI.path
            val body = when {
                path.endsWith("authenticate") || path.endsWith("refresh-account") ->
                    """{"id":1,"username":"reader","token":"fixture","roles":["Login"],"kavitaVersion":"0.9.1.4"}"""
                path.endsWith("/Collection") ->
                    """[{"id":10,"title":"DC Absolute","itemCount":4},{"id":11,"title":"Sci-Fi","itemCount":2}]"""
                path.endsWith("ReadingList/lists") ->
                    """[{"id":20,"title":"Flashpoint","name":"Flashpoint","itemCount":5},{"id":21,"title":"","name":"Crisis","itemCount":3}]"""
                else -> "[]"
            }.toByteArray()
            if (path.endsWith("ReadingList/lists")) {
                exchange.responseHeaders.add(
                    "Pagination",
                    """{"currentPage":1,"itemsPerPage":100,"totalItems":2,"totalPages":1}""",
                )
            }
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
            exchange.close()
        }
        start()
    }

    private val api = KavitaApiClient(
        okhttp3.OkHttpClient(),
        "http://127.0.0.1:${server.address.port}",
        "fixture",
        "test",
    )

    @AfterEach
    fun close() {
        api.close()
        server.stop(0)
    }

    @Test
    fun `entries maps collections and reading lists with title fallback`() = runTest {
        val catalog = KavitaCatalog(1L, "acc-a", MemoryKavitaRepository(), api) {}
        val directory = KavitaOrganizationDirectory(
            connectionId = 1L,
            namespace = "1-acc-a",
            catalogProvider = { catalog },
            activeCheck = {},
        )

        val entries = directory.entries(
            listOf(ConnectionOrganizationPage.COLLECTIONS, ConnectionOrganizationPage.READ_LISTS),
            refresh = true,
        )

        assertEquals(
            listOf(
                ConnectionOrganizationEntry(ConnectionOrganizationPage.COLLECTIONS, "10", "DC Absolute"),
                ConnectionOrganizationEntry(ConnectionOrganizationPage.COLLECTIONS, "11", "Sci-Fi"),
                ConnectionOrganizationEntry(ConnectionOrganizationPage.READ_LISTS, "20", "Flashpoint"),
                ConnectionOrganizationEntry(ConnectionOrganizationPage.READ_LISTS, "21", "Crisis"),
            ),
            entries,
        )
    }

    @Test
    fun `directory namespaces isolate different accounts`() {
        val catalog = KavitaCatalog(1L, "acc-a", MemoryKavitaRepository(), api) {}
        val first = KavitaOrganizationDirectory(1L, "1-acc-a", { catalog }, {})
        val second = KavitaOrganizationDirectory(1L, "1-acc-b", { catalog }, {})

        assertNotEquals(first.namespace, second.namespace)
    }

    @Test
    fun `list item decodes page progress and computes completion`() {
        val json = Json { ignoreUnknownKeys = true }
        val completed = json.decodeFromString<KavitaListItem>(
            """{"id":1,"order":0,"chapterId":10,"seriesId":2,"pagesRead":24,"pagesTotal":24}""",
        )
        val inProgress = json.decodeFromString<KavitaListItem>(
            """{"id":2,"order":1,"chapterId":11,"seriesId":2,"pagesRead":5,"pagesTotal":24}""",
        )
        val unknownTotal = json.decodeFromString<KavitaListItem>(
            """{"id":3,"order":2,"chapterId":12,"seriesId":2,"pagesRead":5,"pagesTotal":0}""",
        )

        assertEquals(24, completed.pagesRead)
        assertEquals(24, completed.pagesTotal)
        assertTrue(completed.isCompleted)
        assertFalse(inProgress.isCompleted)
        assertFalse(unknownTotal.isCompleted)
    }

    @Test
    fun `kavitaReadingListProgress computes percentage and completion`() {
        val doneA = KavitaListItem(id = 1, order = 0, chapterId = 10, pagesRead = 20, pagesTotal = 20)
        val doneB = KavitaListItem(id = 2, order = 1, chapterId = 11, pagesRead = 15, pagesTotal = 15)
        val partial = KavitaListItem(id = 3, order = 2, chapterId = 12, pagesRead = 5, pagesTotal = 20)
        val unread = KavitaListItem(id = 4, order = 3, chapterId = 13, pagesRead = 0, pagesTotal = 20)
        val almost = KavitaListItem(id = 5, order = 4, chapterId = 14, pagesRead = 999, pagesTotal = 1000)
        val unknown = KavitaListItem(id = 6, order = 5, chapterId = 15, pagesRead = 0, pagesTotal = 0)

        assertEquals(null, kavitaReadingListProgress(emptyList()))
        assertEquals(KavitaReadingListProgress(100, true), kavitaReadingListProgress(listOf(doneA, doneB)))
        assertEquals(KavitaReadingListProgress(62, false), kavitaReadingListProgress(listOf(doneA, partial)))
        assertEquals(KavitaReadingListProgress(0, false), kavitaReadingListProgress(listOf(unread, unread)))
        assertEquals(KavitaReadingListProgress(99, false), kavitaReadingListProgress(listOf(doneA, almost)))
        assertEquals(null, kavitaReadingListProgress(listOf(unknown)))
    }

    @Test
    fun `filterAndSortKavitaReadingLists filters by status and sorts completed last in ALL`() {
        val completed = KavitaList(id = 1, title = "Done")
        val reading = KavitaList(id = 2, title = "Reading")
        val unread = KavitaList(id = 3, title = "Unread")
        val noProgress = KavitaList(id = 4, title = "NoProgress")
        val lists = listOf(completed, reading, unread, noProgress)
        val progress = mapOf(
            1L to KavitaReadingListProgress(100, true),
            2L to KavitaReadingListProgress(35, false),
            3L to KavitaReadingListProgress(0, false),
        )

        assertEquals(
            listOf(reading, unread, noProgress, completed),
            filterAndSortKavitaReadingLists(lists, progress, KavitaReadingListFilter.ALL),
        )
        assertEquals(
            listOf(reading),
            filterAndSortKavitaReadingLists(lists, progress, KavitaReadingListFilter.READING),
        )
        assertEquals(
            listOf(unread, noProgress),
            filterAndSortKavitaReadingLists(lists, progress, KavitaReadingListFilter.UNREAD),
        )
        assertEquals(
            listOf(completed),
            filterAndSortKavitaReadingLists(lists, progress, KavitaReadingListFilter.COMPLETED),
        )
    }
}
