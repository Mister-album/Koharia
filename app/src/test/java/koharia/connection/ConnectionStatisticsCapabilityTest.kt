package koharia.connection

import koharia.source.kavita.KavitaSource
import koharia.source.komga.KomgaSource
import koharia.source.lanraragi.LanraragiSource
import koharia.source.local.LocalFolderSource
import koharia.source.smanga.SmangaSource
import koharia.source.suwayomi.SuwayomiSource
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ConnectionStatisticsCapabilityTest {
    @Test
    fun `only kavita provides the statistics tab`() {
        val inventory = mapOf(
            KomgaSource::class.java to false,
            KavitaSource::class.java to true,
            LanraragiSource::class.java to false,
            LocalFolderSource::class.java to false,
            SmangaSource::class.java to false,
            SuwayomiSource::class.java to false,
        )
        inventory.forEach { (source, supported) ->
            assertEquals(supported, ConnectionStatisticsAdapter::class.java.isAssignableFrom(source), source.simpleName)
        }
    }
}
