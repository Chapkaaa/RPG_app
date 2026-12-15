package app.liferpg.feature.hero

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object HeroRoute

@Serializable
data object EconomyLogRoute

@Serializable
data object WardrobeRoute

/** [achievementsRoute] / [roadmapRoute] live in feature:stats (which depends on this module). */
fun NavGraphBuilder.heroScreens(onBack: () -> Unit, navigate: (Any) -> Unit, achievementsRoute: Any, roadmapRoute: Any) {
    composable<HeroRoute> {
        HeroScreen(
            onBack = onBack,
            onOpenLog = { navigate(EconomyLogRoute) },
            onOpenWardrobe = { navigate(WardrobeRoute) },
            onOpenAchievements = { navigate(achievementsRoute) },
            onOpenRoadmap = { navigate(roadmapRoute) },
        )
    }
    composable<WardrobeRoute> { WardrobeScreen(onBack = onBack) }
    composable<EconomyLogRoute> { EconomyLogScreen(onBack = onBack) }
}
