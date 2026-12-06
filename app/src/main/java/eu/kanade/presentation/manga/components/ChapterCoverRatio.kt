package eu.kanade.presentation.manga.components

internal fun resolveChapterCoverRatio(width: Int, height: Int): Float? {
    if (width <= 0 || height <= 0) return null
    val raw = width.toFloat() / height.toFloat()
    if (!raw.isFinite() || raw <= 0f) return null
    return raw.coerceIn(MangaCover.Book.ratio, MangaCover.Landscape.ratio)
}

internal object ChapterCoverRatioCache {
    private const val MAX_ENTRIES = 256

    private val entries = object : LinkedHashMap<String, Float>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    @Synchronized
    fun get(key: String): Float? = entries[key]

    @Synchronized
    fun put(key: String, ratio: Float) {
        entries[key] = ratio
    }

    @Synchronized
    fun clear() {
        entries.clear()
    }
}
