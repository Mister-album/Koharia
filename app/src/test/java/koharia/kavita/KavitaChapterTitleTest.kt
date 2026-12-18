package koharia.kavita

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class KavitaChapterTitleTest {
    @Test fun keepsRangesAndSpecialTitlesAsText() {
        val memo = buildJsonObject {
            put("kavitaVolume", "01")
            put("kavitaRange", "1-3")
            put("kavitaTitle", "特别篇")
            put("kavitaFilename", "book.cbz")
        }
        assertEquals(
            "01 · 1-3 · 特别篇 (book.cbz)",
            KavitaChapterTitle.render("{volume} · {chapter} · {title} ({filename})", memo),
        )
        assertNull(KavitaChapterTitle.render("", memo))
        assertNull(KavitaChapterTitle.render("{title}", buildJsonObject {}))
    }

    @Test fun rejectsUnknownAndIncompleteTokens() {
        listOf("{unknown}", "{file_name}", "{title", "{{title}}", "}", "a".repeat(301)).forEach {
            assertFalse(KavitaChapterTitle.valid(it), it)
        }
    }

    @Test fun formatListItemCombinesNumberAndChapterTitle() {
        assertEquals(
            "Issue #74 · The Return of Barry Allen",
            KavitaChapterTitle.formatListItem(
                KavitaListItem(
                    title = "Issue #74",
                    chapter = KavitaListItemChapter(titleName = "The Return of Barry Allen"),
                ),
            ),
        )
        assertEquals(
            "Issue #75 · Legacy Title",
            KavitaChapterTitle.formatListItem(
                KavitaListItem(
                    title = "Issue #75",
                    chapterTitleName = "Legacy Title",
                ),
            ),
        )
        assertEquals(
            "Issue #76",
            KavitaChapterTitle.formatListItem(KavitaListItem(title = "Issue #76")),
        )
        assertEquals(
            "Issue #74",
            KavitaChapterTitle.formatListItem(
                KavitaListItem(
                    title = "Issue #74",
                    chapter = KavitaListItemChapter(titleName = "Issue #74"),
                ),
            ),
        )
        assertEquals(
            "Issue #74: Foo",
            KavitaChapterTitle.formatListItem(
                KavitaListItem(
                    title = "Issue #74",
                    chapter = KavitaListItemChapter(titleName = "Issue #74: Foo"),
                ),
            ),
        )
    }

    @Test fun formatChapterRespectsLibraryTypeAndAvoidsDuplicates() {
        val comicChapter = KavitaChapter(
            id = 1,
            range = "74",
            titleName = "The Return of Barry Allen",
        )
        assertEquals("Issue #74 · The Return of Barry Allen", KavitaChapterTitle.formatChapter(comicChapter, 1))
        assertEquals("Issue #74 · The Return of Barry Allen", KavitaChapterTitle.formatChapter(comicChapter, 5))

        assertEquals(
            "Issue #74",
            KavitaChapterTitle.formatChapter(KavitaChapter(id = 2, range = "74"), 1),
        )

        assertEquals(
            "Chapter 12 · Awakening",
            KavitaChapterTitle.formatChapter(
                KavitaChapter(id = 3, range = "12", titleName = "Awakening"),
                0,
            ),
        )

        assertEquals(
            "1984",
            KavitaChapterTitle.formatChapter(
                KavitaChapter(id = 4, title = "1984", titleName = "1984", range = "-100000"),
                2,
            ),
        )

        assertEquals(
            "Annual",
            KavitaChapterTitle.formatChapter(
                KavitaChapter(id = 5, range = "1", titleName = "Annual", isSpecial = true),
                1,
            ),
        )
    }
}
