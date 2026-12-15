package app.liferpg.feature.external_app

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object ExternalAppRoute

fun NavGraphBuilder.externalAppScreen(onBack: () -> Unit) {
    composable<ExternalAppRoute> { ExternalAppScreen(onBack) }
}
