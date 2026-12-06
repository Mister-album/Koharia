package eu.kanade.presentation.manga.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ChapterCoverRatioTest {
    @BeforeEach
    fun clearCache() {
        ChapterCoverRatioCache.clear()
    }

    @Test
    fun `landscape covers clamp to landscape ratio`() {
        assertEquals(1.6f, resolveChapterCoverRatio(320, 200) ?: Float.NaN, FLOAT_TOLERANCE)
        assertEquals(1.6f, resolveChapterCoverRatio(232, 136) ?: Float.NaN, FLOAT_TOLERANCE)
        assertEquals(1.6f, resolveChapterCoverRatio(1920, 1080) ?: Float.NaN, FLOAT_TOLERANCE)
    }

    @Test
    fun `portrait covers clamp to book ratio`() {
        val bookRatio = 2f / 3f
        assertEquals(bookRatio, resolveChapterCoverRatio(200, 300) ?: Float.NaN, FLOAT_TOLERANCE)
        assertEquals(bookRatio, resolveChapterCoverRatio(51, 300) ?: Float.NaN, FLOAT_TOLERANCE)
    }

    @Test
    fun `square covers use square ratio`() {
        assertEquals(1f, resolveChapterCoverRatio(300, 300) ?: Float.NaN, FLOAT_TOLERANCE)
    }

    @Test
    fun `invalid dimensions return null`() {
        assertNull(resolveChapterCoverRatio(0, 200))
        assertNull(resolveChapterCoverRatio(200, 0))
        assertNull(resolveChapterCoverRatio(-1, 100))
        assertNull(resolveChapterCoverRatio(0, 0))
    }

    @Test
    fun `cache stores retrieves and clears ratios`() {
        assertNull(ChapterCoverRatioCache.get("manga:1"))
        ChapterCoverRatioCache.put("manga:1", 1.5f)
        assertEquals(1.5f, ChapterCoverRatioCache.get("manga:1") ?: 0f, FLOAT_TOLERANCE)
        ChapterCoverRatioCache.clear()
        assertNull(ChapterCoverRatioCache.get("manga:1"))
    }

    private companion object {
        private const val FLOAT_TOLERANCE = 0.0001f
    }
}
