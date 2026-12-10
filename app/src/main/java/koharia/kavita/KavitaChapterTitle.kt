package koharia.kavita

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

object KavitaChapterTitle {
    private val token = Regex("""\{([^{}]+)\}""")
    private val fields = mapOf(
        "volume" to "kavitaVolume",
        "chapter" to "kavitaRange",
        "title" to "kavitaTitle",
        "filename" to "kavitaFilename",
    )

    fun valid(template: String): Boolean = template.length <= 300 &&
        token.findAll(template).all { it.groupValues[1] in fields } &&
        token.replace(template, "").none { it == '{' || it == '}' }

    fun render(template: String, memo: JsonObject): String? {
        if (template.isBlank() || !valid(template) || "kavitaTitle" !in memo) return null
        return token.replace(template) { match ->
            memo[fields.getValue(match.groupValues[1])]?.jsonPrimitive?.contentOrNull.orEmpty()
        }.trim().takeIf(String::isNotBlank)
    }

    fun formatListItem(item: KavitaListItem): String {
        val numberLabel = item.title.trim()
        val chapterTitle = item.chapter?.titleName?.trim().orEmpty()
            .ifBlank { item.chapterTitleName.trim() }
        return combineNumberAndTitle(numberLabel, chapterTitle)
    }

    fun formatChapter(chapter: KavitaChapter, libraryType: Int, volumeName: String = ""): String {
        val rawNum = chapter.range.trim()
            .ifBlank { chapter.number.trim() }
            .ifBlank { chapter.title.trim() }
        val isLooseLeaf = rawNum.isBlank() || rawNum == "-100000" || chapter.isSpecial
        val numberLabel = when {
            libraryType in setOf(1, 5) && !isLooseLeaf -> when {
                rawNum.startsWith("Issue ", ignoreCase = true) -> rawNum
                rawNum.startsWith("#") -> "Issue $rawNum"
                else -> "Issue #$rawNum"
            }
            libraryType == 0 && !isLooseLeaf -> when {
                rawNum.startsWith("Chapter ", ignoreCase = true) ||
                    rawNum.startsWith("Ch.", ignoreCase = true) -> rawNum
                else -> "Chapter $rawNum"
            }
            else -> chapter.title.trim().takeUnless { it == "-100000" }.orEmpty()
        }
        val titleName = chapter.titleName.trim().takeUnless { it == "-100000" }.orEmpty()
        val combined = combineNumberAndTitle(numberLabel, titleName)
        if (combined.isNotBlank()) return combined
        val volumeRange = listOf(
            volumeName.trim(),
            chapter.range.trim().ifBlank { chapter.number.trim() },
        ).filter { it.isNotBlank() && it != "-100000" }.joinToString(" · ")
        if (volumeRange.isNotBlank()) return volumeRange
        return chapter.files.firstOrNull()?.filePath
            ?.replace('\\', '/')
            ?.substringAfterLast('/')
            .orEmpty()
            .ifBlank { chapter.id.toString() }
    }

    private fun combineNumberAndTitle(numberLabel: String, chapterTitle: String): String {
        if (numberLabel.isNotBlank() && chapterTitle.isNotBlank()) {
            return when {
                numberLabel.equals(chapterTitle, ignoreCase = true) ||
                    chapterTitle.startsWith(numberLabel, ignoreCase = true) -> chapterTitle
                numberLabel.contains(chapterTitle, ignoreCase = true) -> numberLabel
                else -> "$numberLabel · $chapterTitle"
            }
        }
        return chapterTitle.ifBlank { numberLabel }
    }
}
