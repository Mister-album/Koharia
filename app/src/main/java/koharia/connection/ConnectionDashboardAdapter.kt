package koharia.connection

import cafe.adriel.voyager.core.screen.Screen

/** Provider-agnostic home dashboard capability (e.g. Kavita Custom shelves). */
interface ConnectionDashboardAdapter {
    fun dashboardHomeScreen(): Screen
}
