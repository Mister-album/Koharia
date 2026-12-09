package koharia.kavita

import koharia.connection.ConnectionOrganizationDirectory
import koharia.connection.ConnectionOrganizationEntry
import koharia.connection.ConnectionOrganizationPage
import koharia.connection.ConnectionShelfUpdates
import koharia.source.kavita.KavitaSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

class KavitaOrganizationDirectory(
    private val connectionId: Long,
    override val namespace: String,
    private val catalogProvider: () -> KavitaCatalog,
    private val activeCheck: () -> Unit,
) : ConnectionOrganizationDirectory {

    constructor(source: KavitaSource) : this(
        connectionId = source.id,
        namespace = source.organizationNamespace,
        catalogProvider = { source.session().catalog },
        activeCheck = { source.session().checkActive() },
    )

    override val changes: Flow<Unit> =
        ConnectionShelfUpdates.changes
            .filter { it == connectionId }
            .map { }

    override fun checkActive() = activeCheck()

    override suspend fun entries(
        pages: List<ConnectionOrganizationPage>,
        refresh: Boolean,
    ): List<ConnectionOrganizationEntry> {
        checkActive()
        val catalog = catalogProvider()
        val result = pages.flatMap { page ->
            when (page) {
                ConnectionOrganizationPage.COLLECTIONS -> catalog.collections(refresh).map {
                    ConnectionOrganizationEntry(page, it.id.toString(), it.title)
                }
                ConnectionOrganizationPage.READ_LISTS -> catalog.lists(refresh).map {
                    ConnectionOrganizationEntry(page, it.id.toString(), it.title.ifBlank { it.name })
                }
            }
        }
        checkActive()
        return result
    }
}
