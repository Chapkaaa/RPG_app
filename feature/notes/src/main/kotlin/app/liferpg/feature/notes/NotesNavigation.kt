package app.liferpg.feature.notes

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Notes browser for [folder] (`""` = root of the picked folder). */
@Serializable
data class NotesRoute(val folder: String = "")

/** Editor for note [id]; [daily] = open (or create) today's daily note instead; [isNew] = just created (title selected for typing). */
@Serializable
data class NoteEditorRoute(val id: String? = null, val daily: Boolean = false, val preview: Boolean = false, val isNew: Boolean = false)

/** Tag browser; [tag] = notes with that tag. */
@Serializable
data class NotesTagsRoute(val tag: String? = null)

fun NavGraphBuilder.notesScreens(onBack: () -> Unit, navigate: (Any) -> Unit, replace: (Any) -> Unit) {
    composable<NotesRoute> { NotesScreen(onBack = onBack, navigate = navigate) }
    composable<NoteEditorRoute> { NoteEditorScreen(onBack = onBack, navigate = navigate, replace = replace) }
    composable<NotesTagsRoute> { NotesTagsScreen(onBack = onBack, navigate = navigate) }
}
