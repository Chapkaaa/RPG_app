package app.liferpg.feature.tasks

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object TasksRoute

/** id == null → new task (optionally a subtask of [parentId], in list [listId]). */
@Serializable
data class TaskEditRoute(val id: String? = null, val parentId: String? = null, val listId: String? = null)

fun NavGraphBuilder.tasksScreens(onBack: () -> Unit, onOpenTask: (TaskEditRoute) -> Unit) {
    composable<TasksRoute> { TasksScreen(onBack = onBack, onOpenTask = onOpenTask) }
    composable<TaskEditRoute> { TaskEditScreen(onDone = onBack, onOpenTask = onOpenTask) }
}
