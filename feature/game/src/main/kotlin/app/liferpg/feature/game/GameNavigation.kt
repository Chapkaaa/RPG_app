package app.liferpg.feature.game

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** The Game section: opened by tapping the hero on the Hub (Neon City, spec § 1.1). */
@Serializable
data object GameRoute

@Serializable
data object CharacterCreationRoute

fun NavGraphBuilder.gameScreens(
    onBack: () -> Unit,
    navigate: (Any) -> Unit,
    heroSheetRoute: Any,
    wardrobeRoute: Any,
    onOpenHabits: () -> Unit,
) {
    composable<GameRoute> {
        GameScreen(
            onBack = onBack,
            onCreateCharacter = { navigate(CharacterCreationRoute) },
            onOpenHeroSheet = { navigate(heroSheetRoute) },
            onOpenWardrobe = { navigate(wardrobeRoute) },
        )
    }
    composable<CharacterCreationRoute> {
        CharacterCreationScreen(
            onClose = onBack,
            onOpenHabits = onOpenHabits,
            onOpenWardrobe = { navigate(wardrobeRoute) },
        )
    }
}
