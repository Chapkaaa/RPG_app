package app.liferpg.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import app.liferpg.core.design.gallery.DesignGallery
import kotlinx.serialization.Serializable

@Serializable
data object SettingsRoute

@Serializable
data object CreditsRoute

/** Hidden QA screen, reached from Developer tools (version tapped 7 times). */
@Serializable
data object DesignGalleryRoute

fun NavGraphBuilder.settingsScreens(
    appVersion: String,
    onBack: () -> Unit,
    onOpenCredits: () -> Unit,
    onOpenExternalApp: () -> Unit,
    onOpenDevTools: () -> Unit,
    onOpenNotifications: () -> Unit = {},
) {
    composable<SettingsRoute> {
        SettingsScreen(
            appVersion = appVersion,
            onBack = onBack,
            onOpenCredits = onOpenCredits,
            onOpenExternalApp = onOpenExternalApp,
            onOpenDevTools = onOpenDevTools,
            onOpenNotifications = onOpenNotifications,
        )
    }
    composable<CreditsRoute> { CreditsScreen(onBack) }
    composable<DesignGalleryRoute> { DesignGallery(onBack) }
}
