package koharia.connection

import cafe.adriel.voyager.core.screen.Screen

/** Optional reading statistics tab provided by a connection. */
interface ConnectionStatisticsAdapter {
    fun statisticsScreen(): Screen
}
