package koharia.kavita

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class KavitaStatisticsTest {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Test fun profileAndReadStatsTolerateUnknownAndMissingFields() {
        val profile = json.decodeFromString<KavitaProfileStats>(
            """{"booksRead":3,"comicsRead":4,"pagesRead":500,"wordsRead":9000,"authorsRead":2,"reviews":1,"ratings":5,"extra":1}""",
        )
        assertEquals(KavitaProfileStats(3, 4, 500, 9000, 2, 1, 5), profile)
        val read = json.decodeFromString<KavitaUserReadStats>(
            """{"totalPagesRead":10,"timeSpentReading":3600,"avgHoursPerWeekSpentReading":1.5,"lastActiveUtc":null}""",
        )
        assertEquals(1.5, read.avgHoursPerWeekSpentReading)
        assertEquals(0L, read.totalWordsRead)
        val pace = json.decodeFromString<KavitaReadingPace>("""{"hoursRead":12,"daysInRange":365}""")
        assertEquals(12L, pace.hoursRead)
    }

    @Test fun activityParsesMapAndArrayShapesAndMergesDuplicateDays() {
        val map = KavitaStatistics.parseActivity(
            json,
            json.parseToJsonElement(
                """{"2026-03-01":{"totalTimeReadingSeconds":60,"totalPages":2},
                    "bad":{"totalTimeReadingSeconds":5}}""",
            ),
        )
        assertEquals(60L, map.getValue(LocalDate.of(2026, 3, 1)).totalTimeReadingSeconds)
        assertEquals(1, map.size)
        val array = KavitaStatistics.parseActivity(
            json,
            json.parseToJsonElement(
                """[{"date":"2026-03-02T00:00:00","totalTimeReadingSeconds":10,"totalPages":1},
                    {"date":"2026-03-02T10:00:00","totalTimeReadingSeconds":20,"totalPages":2}]""",
            ),
        )
        assertEquals(30L, array.getValue(LocalDate.of(2026, 3, 2)).totalTimeReadingSeconds)
        assertEquals(3L, array.getValue(LocalDate.of(2026, 3, 2)).totalPages)
    }

    @Test fun breakdownsAndHistoryDecode() {
        val hours = json.decodeFromString<KavitaTimeByHour>("""{"dataSince":"x","stats":[{"value":9,"count":4}]}""")
        assertEquals(KavitaIntCount(9, 4), hours.stats.single())
        val months = json.decodeFromString(
            ListSerializer(KavitaMonthCount.serializer()),
            """[{"value":{"year":2026,"month":3},"count":7}]""",
        )
        assertEquals(3, months.single().value.month)
        val genres = json.decodeFromString<KavitaStringBreakdown>(
            """{"data":[{"value":"Fantasy","count":2},{"value":null,"count":1}],"total":3}""",
        )
        assertEquals("Fantasy", genres.data.first().value)
        val history = json.decodeFromString(
            ListSerializer(KavitaHistoryItem.serializer()),
            """[{"sessionId":1,"startTimeUtc":"2026-03-01T10:00:00Z","seriesId":9,"seriesName":"A","durationSeconds":90,"pagesRead":4}]""",
        )
        assertEquals(9L, history.single().seriesId)
    }

    @Test fun authorsAcceptArrayOrSingleObjectAndDropBlankNames() {
        val array = KavitaStatistics.parseAuthors(
            json,
            json.parseToJsonElement(
                """[{"authorId":1,"authorName":"A","totalChaptersRead":3},{"authorId":2,"authorName":null}]""",
            ),
        )
        assertEquals(listOf("A"), array.map { it.authorName })
        val single = KavitaStatistics.parseAuthors(json, json.parseToJsonElement("""{"authorId":1,"authorName":"B"}"""))
        assertEquals(1, single.size)
    }

    @Test fun queriesAreReadOnlyGetParametersWithEncodedZone() {
        val query = KavitaStatistics.query(7, 2026, "Europe/Istanbul")
        assertTrue(query.contains("userId=7"))
        assertTrue(query.contains("TimeZoneId=Europe%2FIstanbul"))
        assertTrue(query.contains("StartDate=2026-01-01"))
        assertTrue(KavitaStatistics.query(7, 2026, "UTC", range = false).endsWith("year=2026"))
    }

    @Test fun heatLevelsAreBounded() {
        assertEquals(0, KavitaStatistics.level(0, 100))
        assertEquals(1, KavitaStatistics.level(1, 100))
        assertEquals(4, KavitaStatistics.level(100, 100))
        assertEquals(0, KavitaStatistics.level(10, 0))
    }
}
