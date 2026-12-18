package koharia.connection.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import cafe.adriel.voyager.navigator.tab.TabOptions
import eu.kanade.core.util.ifSourcesLoaded
import koharia.connection.ConnectionDashboardAdapter
import koharia.connection.ConnectionPreferences
import tachiyomi.domain.source.service.SourceManager
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.LoadingScreen
import tachiyomi.presentation.core.util.collectAsState
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get
import eu.kanade.presentation.util.Tab as HomeTab

data object DashboardHomeTab : HomeTab {
    override val options: TabOptions
        @Composable
        get() = TabOptions(
            index = 0u,
            title = stringResource(MR.strings.label_home),
            icon = rememberVectorPainter(Icons.Outlined.Home),
        )

    @Composable
    override fun Content() {
        if (!ifSourcesLoaded()) {
            LoadingScreen()
            return
        }
        val id by Injekt.get<ConnectionPreferences>().activeConnectionId.collectAsState()
        val source = Injekt.get<SourceManager>().get(id) as? ConnectionDashboardAdapter ?: return
        val screen = remember(source, id) { source.dashboardHomeScreen() }
        screen.Content()
    }
}
