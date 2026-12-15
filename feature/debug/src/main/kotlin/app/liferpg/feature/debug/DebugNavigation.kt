package app.liferpg.feature.debug

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object DevToolsRoute

@Serializable
data object DebugPanelRoute

fun NavGraphBuilder.debugScreens(onBack: () -> Unit, onOpenDebug: () -> Unit, onOpenGallery: () -> Unit) {
    composable<DevToolsRoute> { DevToolsScreen(onBack, onOpenDebug, onOpenGallery) }
    composable<DebugPanelRoute> { DebugPanelScreen(onBack) }
}
