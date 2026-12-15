package app.liferpg.feature.hub

import androidx.annotation.Keep
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable

@Serializable
data object HubRoute

/** Modules that are not built yet show a placeholder screen. */
@Serializable
data class ModulePlaceholderRoute(val module: HubModule)

@Keep
@Serializable
enum class HubModule { NOTES, HABITS, TASKS, FINANCE, CRYPTO, STATS }

fun NavGraphBuilder.hubScreen(
    onOpenModule: (HubModule) -> Unit,
    onOpenHero: () -> Unit,
    onLongPressModule: (HubModule) -> Unit,
    onBack: () -> Unit,
    onOpenDailyNote: () -> Unit = {},
) {
    composable<HubRoute> { HubScreen(onOpenModule = onOpenModule, onOpenHero = onOpenHero, onLongPressModule = onLongPressModule, onOpenDailyNote = onOpenDailyNote) }
    composable<ModulePlaceholderRoute> { entry ->
        val route = entry.toRoute<ModulePlaceholderRoute>()
        ModulePlaceholderScreen(route.module, onBack)
    }
}
