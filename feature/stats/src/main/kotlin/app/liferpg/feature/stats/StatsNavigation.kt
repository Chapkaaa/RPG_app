package app.liferpg.feature.stats

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable data object StatsRoute
@Serializable data object AchievementsRoute
@Serializable data object RoadmapRoute
@Serializable data object SeasonRecapRoute

fun NavGraphBuilder.statsScreens(onBack: () -> Unit, navigate: (Any) -> Unit, onOpenSettings: () -> Unit) {
    composable<StatsRoute> { StatsScreen(onBack, navigate, onOpenSettings) }
    composable<AchievementsRoute> { AchievementsScreen(onBack) }
    composable<RoadmapRoute> { RoadmapScreen(onBack, navigate) }
    composable<SeasonRecapRoute> { SeasonRecapScreen(onBack) }
}
