package koharia.kavita

import koharia.connection.LibraryContentScope
import koharia.kavita.ui.kavitaBuiltinDashboardFilter
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class KavitaHomeAndScopesTest {
    @Test fun kavitaContentScopesReflectsServerAndVisibleLibraries() {
        val comic = KavitaLibrary(id = 1L, name = "Comics", type = 5)
        val book = KavitaLibrary(id = 2L, name = "Books", type = 2)
        val manga = KavitaLibrary(id = 3L, name = "Manga", type = 0)

        assertEquals(setOf(LibraryContentScope.COMIC), kavitaContentScopes(listOf(comic), null))
        assertEquals(setOf(LibraryContentScope.BOOK), kavitaContentScopes(listOf(book), null))
        assertEquals(
            setOf(LibraryContentScope.COMIC, LibraryContentScope.BOOK),
            kavitaContentScopes(listOf(comic, book, manga), null),
        )
        assertEquals(
            setOf(LibraryContentScope.COMIC),
            kavitaContentScopes(listOf(comic, book), setOf(1L)),
        )
        assertEquals(setOf(LibraryContentScope.ALL), kavitaContentScopes(emptyList(), null))
    }

    @Test fun builtinDashboardFiltersResolveKnownStreams() {
        listOf("on-deck", "recently-updated", "newly-added", "want-to-read", "all-series").forEach { name ->
            assertNotNull(kavitaBuiltinDashboardFilter(name), name)
        }
        assertNull(kavitaBuiltinDashboardFilter("collections"))
        assertNull(kavitaBuiltinDashboardFilter("reading-lists"))
    }
}
