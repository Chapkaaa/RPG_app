package app.liferpg.feature.habits

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object HabitsRoute

/** id == null → create a new habit of [kind] (POSITIVE | NEGATIVE). */
@Serializable
data class HabitEditRoute(val id: String? = null, val kind: String = "POSITIVE")

@Serializable
data class HabitDetailRoute(val id: String)

fun NavGraphBuilder.habitsScreens(
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenEdit: (id: String?, kind: String) -> Unit,
) {
    composable<HabitsRoute> { HabitsScreen(onBack = onBack, onOpenDetail = onOpenDetail, onCreate = { kind -> onOpenEdit(null, kind) }) }
    composable<HabitDetailRoute> { HabitDetailScreen(onBack = onBack, onEdit = { id -> onOpenEdit(id, "") }) }
    composable<HabitEditRoute> { HabitEditScreen(onDone = onBack) }
}
