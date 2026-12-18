package koharia.kavita

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId

@Serializable
data class KavitaProfileStats(
    val booksRead: Long = 0,
    val comicsRead: Long = 0,
    val pagesRead: Long = 0,
    val wordsRead: Long = 0,
    val authorsRead: Long = 0,
    val reviews: Long = 0,
    val ratings: Long = 0,
)

@Serializable
data class KavitaUserReadStats(
    val totalPagesRead: Long = 0,
    val totalWordsRead: Long = 0,
    val timeSpentReading: Long = 0,
    val avgHoursPerWeekSpentReading: Double = 0.0,
    val lastActiveUtc: String? = null,
)

@Serializable
data class KavitaReadingPace(
    val hoursRead: Long = 0,
    val pagesRead: Long = 0,
    val wordsRead: Long = 0,
    val booksRead: Long = 0,
    val comicsRead: Long = 0,
    val daysInRange: Long = 0,
)

@Serializable
data class KavitaActivityDay(
    val date: String = "",
    val totalTimeReadingSeconds: Long = 0,
    val totalPages: Long = 0,
    val totalWords: Long = 0,
    val totalChaptersFullyRead: Long = 0,
)

@Serializable
data class KavitaIntCount(val value: Int = 0, val count: Long = 0)

@Serializable
data class KavitaStringCount(val value: String? = null, val count: Long = 0)

@Serializable
data class KavitaYearMonth(val year: Int = 0, val month: Int = 0)

@Serializable
data class KavitaMonthCount(val value: KavitaYearMonth = KavitaYearMonth(), val count: Long = 0)

@Serializable
data class KavitaTimeByHour(val stats: List<KavitaIntCount> = emptyList())

@Serializable
data class KavitaStringBreakdown(val data: List<KavitaStringCount> = emptyList())

@Serializable
data class KavitaSpreadBucket(val label: String = "", val count: Long = 0)

@Serializable
data class KavitaFavoriteAuthor(
    val authorId: Long = 0,
    val authorName: String? = null,
    val totalChaptersRead: Long = 0,
)

@Serializable
data class KavitaHistoryItem(
    val sessionId: Long = 0,
    val startTimeUtc: String = "",
    val seriesId: Long = 0,
    val seriesName: String? = null,
    val libraryName: String? = null,
    val pagesRead: Long = 0,
    val wordsRead: Long = 0,
    val durationSeconds: Long = 0,
)

/** One independently loaded card: a failing endpoint only affects its own section. */
sealed interface KavitaStatSection<out T> {
    data object Loading : KavitaStatSection<Nothing>
    data class Ready<T>(val value: T) : KavitaStatSection<T>
    data object Unavailable : KavitaStatSection<Nothing>
}

/** Read-only GET routes under Stats; no write route exists for statistics. */
object KavitaStatistics {
    fun query(
        userId: Long,
        year: Int? = null,
        zone: String = ZoneId.systemDefault().id,
        range: Boolean = true,
        libraryIds: List<Long> = emptyList(),
        booksOnly: Boolean? = null,
    ): String = buildList {
        add("userId=$userId")
        if (zone.isNotBlank()) {
            add("timeZoneId=${URLEncoder.encode(zone, "UTF-8")}")
        }
        libraryIds.forEach { add("libraries=$it") }
        if (booksOnly != null) {
            add("booksOnly=$booksOnly")
        }
        if (year != null) {
            if (range) {
                add("StartDate=$year-01-01T00:00:00")
                add("EndDate=$year-12-31T23:59:59")
            } else {
                add("year=$year")
            }
        }
    }.joinToString("&")

    fun parseActivity(json: Json, element: JsonElement): Map<LocalDate, KavitaActivityDay> {
        val entries: List<KavitaActivityDay> = when (element) {
            is JsonArray -> element.map { json.decodeFromJsonElement(KavitaActivityDay.serializer(), it) }
            is JsonObject -> element.map { (key, value) ->
                json.decodeFromJsonElement(KavitaActivityDay.serializer(), value)
                    .let { if (it.date.isBlank()) it.copy(date = key) else it }
            }
            else -> emptyList()
        }
        return buildMap {
            for (entry in entries) {
                val day = runCatching { LocalDate.parse(entry.date.take(10)) }.getOrNull() ?: continue
                val previous = get(day)
                put(
                    day,
                    if (previous == null) {
                        entry
                    } else {
                        entry.copy(
                            totalTimeReadingSeconds = entry.totalTimeReadingSeconds + previous.totalTimeReadingSeconds,
                            totalPages = entry.totalPages + previous.totalPages,
                            totalWords = entry.totalWords + previous.totalWords,
                            totalChaptersFullyRead = entry.totalChaptersFullyRead + previous.totalChaptersFullyRead,
                        )
                    },
                )
            }
        }
    }

    /** Favorite authors is an array on current servers; tolerate a single object. */
    fun parseAuthors(json: Json, element: JsonElement): List<KavitaFavoriteAuthor> = when (element) {
        is JsonArray -> element.map { json.decodeFromJsonElement(KavitaFavoriteAuthor.serializer(), it) }
        is JsonObject -> listOf(json.decodeFromJsonElement(KavitaFavoriteAuthor.serializer(), element))
        else -> emptyList()
    }.filter { !it.authorName.isNullOrBlank() }

    @Suppress("UNUSED_PARAMETER")
    fun parseSpread(json: Json, element: JsonElement): List<KavitaSpreadBucket> {
        val array = when (element) {
            is JsonArray -> element
            is JsonObject ->
                (element["buckets"] as? JsonArray)
                    ?: (element["data"] as? JsonArray)
                    ?: (element["stats"] as? JsonArray)
                    ?: return emptyList()
            else -> return emptyList()
        }
        return array.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val start = obj["rangeStart"]?.jsonPrimitive?.intOrNull
            val end = obj["rangeEnd"]?.jsonPrimitive?.intOrNull
            val label = if (start != null) {
                if (end != null) "$start-$end" else "$start+"
            } else {
                obj["value"]?.jsonPrimitive?.contentOrNull
                    ?: obj["label"]?.jsonPrimitive?.contentOrNull
                    ?: obj["name"]?.jsonPrimitive?.contentOrNull
                    ?: ""
            }
            if (label.isBlank()) return@mapNotNull null
            val count = obj["count"]?.jsonPrimitive?.longOrNull ?: 0L
            KavitaSpreadBucket(label = label, count = count)
        }
    }

    /** Maps seconds read to a 0..4 intensity bucket relative to the busiest day. */
    fun level(seconds: Long, max: Long): Int = when {
        seconds <= 0 || max <= 0 -> 0
        else -> ((seconds * 4 + max - 1) / max).toInt().coerceIn(1, 4)
    }

    /** Steps backward along the year filter: All -> currentYear -> (year - 1). */
    fun previousYearFilter(year: Int?, currentYear: Int): Int = when (year) {
        null -> currentYear
        else -> year - 1
    }

    /** Steps forward along the year filter: (year < currentYear) -> (year + 1), currentYear -> All (null). */
    fun nextYearFilter(year: Int?, currentYear: Int): Int? = when {
        year == null -> null
        year < currentYear -> year + 1
        else -> null
    }

    suspend fun <T> section(load: suspend () -> T): KavitaStatSection<T> = try {
        KavitaStatSection.Ready(load())
    } catch (failure: CancellationException) {
        throw failure
    } catch (_: Exception) {
        KavitaStatSection.Unavailable
    }
}
