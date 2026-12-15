package app.liferpg.feature.notes

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.liferpg.core.data.notes.NoteFolder
import app.liferpg.core.data.notes.NoteOpResult
import app.liferpg.core.data.notes.NoteSummary
import app.liferpg.core.data.notes.NotesFolderAccess
import app.liferpg.core.data.notes.NotesLocation
import app.liferpg.core.data.notes.NotesRepository
import app.liferpg.core.data.db.TagCount
import app.liferpg.core.design.R as DR
import app.liferpg.core.design.component.LrBottomSheet
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrDialog
import app.liferpg.core.design.component.LrFab
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSearchField
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrTagChip
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.component.LrToast
import app.liferpg.core.design.component.LrToastKind
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject

data class BrowserState(
    val location: NotesLocation?,
    val folder: String,
    val subfolders: List<NoteFolder>,
    val notes: List<NoteSummary>,
    val pinned: List<NoteSummary>,
    val recent: List<NoteSummary>,
    val tags: List<TagCount>,
    val total: Int,
)

@HiltViewModel
class NotesViewModel @Inject constructor(private val repo: NotesRepository, handle: SavedStateHandle) : ViewModel() {
    val folder: String = handle.toRoute<NotesRoute>().folder

    val state: StateFlow<BrowserState?> = combine(repo.location, repo.notes, repo.folders, repo.tags) { loc, notes, folders, tags ->
        BrowserState(
            location = loc,
            folder = folder,
            subfolders = folders.filter { it.parent == folder },
            notes = notes.filter { it.folder == folder }.sortedByDescending { it.modified },
            pinned = if (folder.isEmpty()) notes.filter { it.pinned } else emptyList(),
            recent = if (folder.isEmpty()) notes.filter { it.lastOpenedAt != null }.sortedByDescending { it.lastOpenedAt }.take(5) else emptyList(),
            tags = tags,
            total = notes.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val scanning: StateFlow<Boolean> = repo.scanning
    val allFolders: StateFlow<List<NoteFolder>> = repo.folders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()
    private val _results = MutableStateFlow<List<NoteSummary>>(emptyList())
    val results: StateFlow<List<NoteSummary>> = _results.asStateFlow()

    private val _message = MutableStateFlow<Int?>(null)
    val message: StateFlow<Int?> = _message.asStateFlow()

    fun setQuery(q: String) {
        _query.value = q
        viewModelScope.launch { _results.value = if (q.isBlank()) emptyList() else repo.search(q) }
    }

    fun scan() = viewModelScope.launch { repo.scan(); if (_query.value.isNotBlank()) setQuery(_query.value) }

    fun pickFolder(uri: String, name: String) = viewModelScope.launch { repo.setFolder(uri, name) }

    fun newNote(title: String, open: (String) -> Unit) = viewModelScope.launch {
        repo.create(folder, title)?.let(open) ?: run { _message.value = R.string.notes_op_failed }
    }

    fun newFolder(name: String) = viewModelScope.launch { report(repo.createFolder(folder, name)) }
    fun renameFolder(path: String, name: String) = viewModelScope.launch { report(repo.renameFolder(path, name)) }
    fun moveFolder(path: String, to: String) = viewModelScope.launch { report(repo.moveFolder(path, to)) }
    fun trashFolder(path: String) = viewModelScope.launch { if (!repo.trashFolder(path)) _message.value = R.string.notes_op_failed }
    fun clearMessage() { _message.value = null }

    private fun report(r: NoteOpResult) {
        _message.value = when (r) {
            NoteOpResult.OK -> null
            NoteOpResult.NAME_TAKEN -> R.string.notes_name_taken
            NoteOpResult.FAILED -> R.string.notes_op_failed
        }
    }
}

@Composable
fun NotesScreen(onBack: () -> Unit, navigate: (Any) -> Unit, viewModel: NotesViewModel = hiltViewModel()) {
    val st by viewModel.state.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val context = LocalContext.current
    val untitled = stringResource(R.string.notes_untitled)
    var folderSheet by rememberSaveable { mutableStateOf<String?>(null) } // folder path for actions
    var nameDialog by rememberSaveable { mutableStateOf<String?>(null) } // "new" | "rename:<path>"
    var moveFolder by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmTrash by rememberSaveable { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            val name = runCatching { NotesFolderAccess.persist(context.contentResolver, uri) }.getOrNull()
            if (name != null) viewModel.pickFolder(uri.toString(), name)
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_START) viewModel.scan() }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    val s = st
    val title = when {
        s?.location == null -> stringResource(R.string.notes_title)
        viewModel.folder.isEmpty() -> stringResource(R.string.notes_title)
        else -> viewModel.folder.substringAfterLast('/')
    }
    LrScaffold(
        title = title,
        onBack = onBack,
        actions = {
            if (s?.location != null) {
                LrIconButton(LrIcon.MdTag, stringResource(R.string.notes_tags), { navigate(NotesTagsRoute()) })
                LrIconButton(LrIcon.Daily, stringResource(R.string.notes_daily), { navigate(NoteEditorRoute(daily = true)) })
                LrIconButton(LrIcon.FolderNew, stringResource(R.string.notes_new_folder), { nameDialog = "new" })
            }
        },
    ) { pad ->
        if (s == null) return@LrScaffold
        if (s.location == null) {
            Column(Modifier.padding(pad), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
                LrCardColumn {
                    Text(stringResource(R.string.notes_onboarding_title), style = t.h2, color = c.text)
                    Text(stringResource(R.string.notes_onboarding_body), style = t.body, color = c.textMuted)
                    LrPrimaryButton(stringResource(R.string.notes_pick_folder), { picker.launch(null) }, Modifier.fillMaxWidth(), icon = LrIcon.Folder)
                }
            }
            return@LrScaffold
        }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize().padding(pad), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        if (viewModel.folder.isEmpty()) {
                            Text(
                                stringResource(R.string.notes_folder_in_use, s.location.name) + if (scanning) " · " + stringResource(R.string.notes_scanning) else "",
                                style = t.bodySmall, color = c.textMuted,
                            )
                        } else {
                            Text(viewModel.folder, style = t.bodySmall, color = c.textMuted)
                        }
                        LrSearchField(query, viewModel::setQuery, stringResource(R.string.notes_search))
                    }
                }
                if (query.isNotBlank()) {
                    if (results.isEmpty()) item { Text(stringResource(R.string.notes_no_results), style = t.body, color = c.textMuted) }
                    items(results, key = { "r-" + it.id }) { n -> NoteRow(n, showFolder = true) { navigate(NoteEditorRoute(n.id)) } }
                } else {
                    if (s.pinned.isNotEmpty()) {
                        item { LrSectionLabel(stringResource(R.string.notes_pinned)) }
                        items(s.pinned, key = { "p-" + it.id }) { n -> NoteRow(n, showFolder = true) { navigate(NoteEditorRoute(n.id)) } }
                    }
                    if (s.recent.isNotEmpty()) {
                        item { LrSectionLabel(stringResource(R.string.notes_recent)) }
                        items(s.recent, key = { "rc-" + it.id }) { n -> NoteRow(n, showFolder = true) { navigate(NoteEditorRoute(n.id)) } }
                    }
                    if (s.subfolders.isNotEmpty()) {
                        item { LrSectionLabel(stringResource(R.string.notes_folders)) }
                        items(s.subfolders, key = { "f-" + it.path }) { f ->
                            LrListRow(
                                f.name,
                                leading = LrIcon.Folder,
                                onClick = { navigate(NotesRoute(f.path)) },
                                trailing = { LrIconButton(LrIcon.More, stringResource(R.string.notes_folder_actions, f.name), { folderSheet = f.path }) },
                            )
                        }
                    }
                    item { LrSectionLabel(stringResource(if (viewModel.folder.isEmpty()) R.string.notes_in_root else R.string.notes_in_folder)) }
                    if (s.notes.isEmpty()) item { Text(stringResource(R.string.notes_folder_empty), style = t.body, color = c.textMuted) }
                    items(s.notes, key = { "n-" + it.id }) { n -> NoteRow(n, showFolder = false) { navigate(NoteEditorRoute(n.id)) } }
                    if (viewModel.folder.isEmpty() && s.tags.isNotEmpty()) {
                        item { LrSectionLabel(stringResource(R.string.notes_tags)) }
                        item {
                            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                                s.tags.take(20).forEach { tc -> LrTagChip("#${tc.tag} · ${tc.count}", null, onClick = { navigate(NotesTagsRoute(tc.tag)) }) }
                            }
                        }
                    }
                }
                item { Box(Modifier.padding(bottom = 96.dp)) }
            }
            LrFab(LrIcon.NoteNew, stringResource(R.string.notes_new_note), { viewModel.newNote(untitled) { navigate(NoteEditorRoute(it, isNew = true)) } },
                Modifier.align(Alignment.BottomEnd).padding(LrSpacing.s16))
            message?.let { m ->
                LaunchedEffect(m) { delay(4_000); viewModel.clearMessage() }
                LrToast(stringResource(m), LrToastKind.Error, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp, start = LrSpacing.s16, end = LrSpacing.s16))
            }
        }
    }

    folderSheet?.let { path ->
        LrBottomSheet(onDismiss = { folderSheet = null }, title = path.substringAfterLast('/')) {
            LrListRow(stringResource(R.string.notes_rename), leading = LrIcon.Edit, onClick = { folderSheet = null; nameDialog = "rename:$path" })
            LrListRow(stringResource(R.string.notes_move), leading = LrIcon.Move, onClick = { folderSheet = null; moveFolder = path })
            LrListRow(stringResource(R.string.notes_delete_folder), leading = LrIcon.Delete, onClick = { folderSheet = null; confirmTrash = path })
        }
    }
    nameDialog?.let { mode ->
        val renaming = mode.startsWith("rename:")
        val path = mode.removePrefix("rename:")
        var name by rememberSaveable(mode) { mutableStateOf(if (renaming) path.substringAfterLast('/') else "") }
        LrBottomSheet(onDismiss = { nameDialog = null }, title = stringResource(if (renaming) R.string.notes_rename_folder else R.string.notes_new_folder)) {
            LrTextField(name, { name = it.take(80) }, label = stringResource(R.string.notes_folder_name))
            LrPrimaryButton(stringResource(DR.string.common_save), {
                if (name.isNotBlank()) {
                    if (renaming) viewModel.renameFolder(path, name) else viewModel.newFolder(name)
                    nameDialog = null
                }
            }, Modifier.fillMaxWidth(), icon = LrIcon.Check)
        }
    }
    moveFolder?.let { path ->
        val folders by viewModel.allFolders.collectAsStateWithLifecycle()
        FolderChooser(folders, path.substringBeforeLast('/', ""), exclude = path, onDismiss = { moveFolder = null }) { viewModel.moveFolder(path, it); moveFolder = null }
    }
    confirmTrash?.let { path ->
        LrDialog(
            title = stringResource(R.string.notes_delete_folder), body = stringResource(R.string.notes_delete_folder_body, path.substringAfterLast('/')),
            confirmText = stringResource(R.string.notes_delete), onConfirm = { viewModel.trashFolder(path); confirmTrash = null },
            dismissText = stringResource(DR.string.common_cancel), onDismiss = { confirmTrash = null }, destructive = true, icon = LrIcon.Delete,
        )
    }
}

/** HANDOFF §8.7 note row: icon, title, one-line snippet, date. */
@Composable
fun NoteRow(n: NoteSummary, showFolder: Boolean, onClick: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val date = if (n.modified > 0) Instant.ofEpochMilli(n.modified).atZone(ZoneId.systemDefault()).toLocalDate()
        .format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)) else ""
    val sub = listOfNotNull(
        date.takeIf { it.isNotEmpty() },
        n.folder.takeIf { showFolder && it.isNotEmpty() },
        n.snippet.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    LrListRow(
        n.title,
        subtitle = sub.ifEmpty { null },
        leading = if (n.pinned) LrIcon.Pin else if (n.dailyDate != null) LrIcon.Daily else LrIcon.Note,
        onClick = onClick,
    )
}

/** Tag browser: all tags with counts, or the notes carrying one tag. */
@Composable
fun NotesTagsScreen(onBack: () -> Unit, navigate: (Any) -> Unit, viewModel: NotesTagsViewModel = hiltViewModel()) {
    val tags by viewModel.tags.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val t = LifeRpgTheme.type
    val c = LifeRpgTheme.colors
    LrScaffold(title = viewModel.tag?.let { "#$it" } ?: stringResource(R.string.notes_tags), onBack = onBack) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
            if (viewModel.tag == null) {
                if (tags.isEmpty()) item { Text(stringResource(R.string.notes_tags_none), style = t.body, color = c.textMuted) }
                items(tags, key = { it.tag }) { tc ->
                    LrListRow("#${tc.tag}", leading = LrIcon.MdTag, onClick = { navigate(NotesTagsRoute(tc.tag)) },
                        trailing = { Text(tc.count.toString(), style = t.counterSmall, color = c.textMuted) })
                }
            } else {
                items(notes, key = { it.id }) { n -> NoteRow(n, showFolder = true) { navigate(NoteEditorRoute(n.id, preview = true)) } }
                item { Row(Modifier.padding(top = LrSpacing.s16)) { LrSecondaryButton(stringResource(R.string.notes_all_tags), { navigate(NotesTagsRoute()) }) } }
            }
        }
    }
}

@HiltViewModel
class NotesTagsViewModel @Inject constructor(repo: NotesRepository, handle: SavedStateHandle) : ViewModel() {
    val tag: String? = handle.toRoute<NotesTagsRoute>().tag
    val tags: StateFlow<List<TagCount>> = repo.tags.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val notes: StateFlow<List<NoteSummary>> = (tag?.let { repo.withTag(it) } ?: kotlinx.coroutines.flow.flowOf(emptyList()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}
