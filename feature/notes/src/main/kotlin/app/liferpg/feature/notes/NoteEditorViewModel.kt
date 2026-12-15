package app.liferpg.feature.notes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import app.liferpg.core.data.di.ApplicationScope
import app.liferpg.core.data.notes.FileStamp
import app.liferpg.core.data.notes.MdEdit
import app.liferpg.core.data.notes.MdText
import app.liferpg.core.data.notes.NoteFolder
import app.liferpg.core.data.notes.NoteOpResult
import app.liferpg.core.data.notes.NoteSave
import app.liferpg.core.data.notes.NoteSummary
import app.liferpg.core.data.notes.NotesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

enum class EditorStatus { LOADING, NO_FOLDER, NOT_FOUND, READY }

/** Short messages shown as a toast (string resource + optional argument). */
data class EditorMessage(val res: Int, val arg: String? = null, val nonce: Long = System.nanoTime())

data class EditorUi(
    val status: EditorStatus = EditorStatus.LOADING,
    val id: String? = null,
    val path: String = "",
    val title: String = "",
    val folder: String = "",
    val pinned: Boolean = false,
    val preview: Boolean = false,
    val dirty: Boolean = false,
    val message: EditorMessage? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class NoteEditorViewModel @Inject constructor(
    private val notes: NotesRepository,
    handle: SavedStateHandle,
    @param:ApplicationScope private val appScope: CoroutineScope,
) : ViewModel() {

    private val route = handle.toRoute<NoteEditorRoute>()

    /** True once for a note just created from the FAB: the title starts selected with the keyboard up. */
    val selectTitle: Boolean = route.isNew

    private val _ui = MutableStateFlow(EditorUi(preview = route.preview))
    val ui: StateFlow<EditorUi> = _ui.asStateFlow()

    /**
     * The editor text is Compose state, updated synchronously from the keyboard. Going through a
     * StateFlow made every keystroke arrive a frame late, which restarted the keyboard's input
     * session (lost auto-capitals, jumpy suggestions).
     */
    var value by mutableStateOf(TextFieldValue(""))
        private set

    private var baseline: FileStamp? = null
    private var savedText: String = ""
    private var saveJob: Job? = null
    private val saveLock = Mutex()

    val allNotes: StateFlow<List<NoteSummary>> = notes.notes.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val folders: StateFlow<List<NoteFolder>> = notes.folders.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val idFlow = MutableStateFlow<String?>(null)
    val backlinks: StateFlow<List<NoteSummary>> = idFlow.flatMapLatest { id -> if (id == null) flowOf(emptyList()) else notes.backlinks(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Keeps pin / title / path in sync with the index (renames, moves, external changes). */
    init {
        viewModelScope.launch {
            idFlow.flatMapLatest { id -> notes.notes.map { list -> list.firstOrNull { it.id == id } } }.collect { n ->
                if (n != null) _ui.update { it.copy(path = n.path, title = n.title, folder = n.folder, pinned = n.pinned) }
            }
        }
    }

    private var loadedFor: String? = null

    fun load(weekdays: List<String>) {
        if (loadedFor != null) return
        loadedFor = weekdays.firstOrNull().orEmpty()
        viewModelScope.launch {
            if (notes.location.first() == null) { _ui.update { it.copy(status = EditorStatus.NO_FOLDER) }; return@launch }
            val id = route.id ?: if (route.daily) notes.openDaily(weekdays) else null
            if (id == null) { _ui.update { it.copy(status = EditorStatus.NOT_FOUND) }; return@launch }
            openId(id)
        }
    }

    private suspend fun openId(id: String) {
        val doc = notes.open(id) ?: run { _ui.update { it.copy(status = EditorStatus.NOT_FOUND) }; return }
        baseline = doc.stamp
        savedText = doc.text
        value = TextFieldValue(doc.text, TextRange(doc.text.length))
        idFlow.value = id
        _ui.update { it.copy(status = EditorStatus.READY, id = id, path = doc.path, title = doc.title, dirty = false) }
    }

    // ------------------------------------------------------------------ editing & autosave

    fun onValue(v: TextFieldValue) {
        val changed = v.text != value.text
        value = v
        if (changed) scheduleSave()
    }

    private fun scheduleSave() {
        _ui.update { it.copy(dirty = true) }
        // cancelling only ever stops the wait: once a save has started it runs to the end, otherwise
        // its write would land without baseline/savedText being updated (false "conflict" copies)
        saveJob?.cancel()
        saveJob = viewModelScope.launch { delay(AUTOSAVE_MS); withContext(NonCancellable) { save() } }
    }

    /** Saves now (screen stops, back, preview). Runs in the app scope so leaving the screen can't cut it short. */
    fun flush() {
        saveJob?.cancel()
        if (value.text == savedText) return
        appScope.launch { save() }
    }

    private suspend fun save() = saveLock.withLock {
        val id = _ui.value.id ?: return@withLock
        val text = value.text
        if (text == savedText) { _ui.update { it.copy(dirty = false) }; return@withLock }
        when (val r = notes.save(id, text, baseline, savedText)) {
            is NoteSave.Saved -> {
                baseline = r.stamp
                savedText = text
                _ui.update { it.copy(dirty = value.text != text) }
            }
            is NoteSave.Conflict -> {
                // keep editing our version, now in its own file next to the external one
                baseline = r.stamp
                savedText = text
                idFlow.value = r.id
                _ui.update { it.copy(id = r.id, path = r.path, dirty = false, message = EditorMessage(R.string.notes_conflict_saved, r.path.substringAfterLast('/'))) }
            }
            is NoteSave.Failed -> _ui.update { it.copy(message = EditorMessage(R.string.notes_save_failed, r.message)) }
        }
    }

    /** On resume: pick up changes made elsewhere (Obsidian, Syncthing) if nothing is pending here. */
    fun refreshIfChanged() {
        val id = _ui.value.id ?: return
        if (_ui.value.dirty || value.text != savedText) return
        viewModelScope.launch {
            val doc = notes.open(id) ?: return@launch
            if (doc.text != savedText && !_ui.value.dirty) {
                baseline = doc.stamp
                savedText = doc.text
                val sel = value.selection
                value = TextFieldValue(doc.text, TextRange(sel.start.coerceAtMost(doc.text.length), sel.end.coerceAtMost(doc.text.length)))
                _ui.update { it.copy(message = EditorMessage(R.string.notes_reloaded)) }
            } else baseline = doc.stamp
        }
    }

    fun apply(op: (MdText) -> MdText) {
        val v = value
        val r = op(MdText(v.text, v.selection.start, v.selection.end))
        onValue(TextFieldValue(r.text, TextRange(r.start, r.end)))
    }

    fun toggleCheck(sourceOffset: Int) {
        val t = value.text
        onValue(value.copy(text = MdEdit.toggleCheck(t, sourceOffset)))
        flush()
    }

    fun togglePreview() {
        flush()
        _ui.update { it.copy(preview = !it.preview) }
    }

    fun consumeMessage() = _ui.update { it.copy(message = null) }

    // ------------------------------------------------------------------ note actions

    fun rename(title: String) {
        val id = _ui.value.id ?: return
        if (title.isBlank() || title == _ui.value.title) return
        viewModelScope.launch {
            when (notes.rename(id, title)) {
                NoteOpResult.OK -> Unit
                NoteOpResult.NAME_TAKEN -> _ui.update { it.copy(message = EditorMessage(R.string.notes_name_taken)) }
                NoteOpResult.FAILED -> _ui.update { it.copy(message = EditorMessage(R.string.notes_op_failed)) }
            }
        }
    }

    fun move(folder: String) {
        val id = _ui.value.id ?: return
        viewModelScope.launch {
            save()
            when (notes.move(id, folder)) {
                NoteOpResult.OK -> _ui.update { it.copy(message = EditorMessage(R.string.notes_moved, folder.ifEmpty { "/" })) }
                NoteOpResult.NAME_TAKEN -> _ui.update { it.copy(message = EditorMessage(R.string.notes_name_taken)) }
                NoteOpResult.FAILED -> _ui.update { it.copy(message = EditorMessage(R.string.notes_op_failed)) }
            }
        }
    }

    fun togglePin() {
        val id = _ui.value.id ?: return
        viewModelScope.launch { notes.setPinned(id, !_ui.value.pinned) }
    }

    fun trash(done: () -> Unit) {
        val id = _ui.value.id ?: return
        saveJob?.cancel()
        viewModelScope.launch {
            save()
            if (notes.trash(id)) done() else _ui.update { it.copy(message = EditorMessage(R.string.notes_op_failed)) }
        }
    }

    /** Resolves a `[[link]]` (creating the note like Obsidian does) and hands back its id. */
    fun openLink(target: String, open: (String) -> Unit) {
        viewModelScope.launch {
            save()
            notes.resolveLink(target, _ui.value.folder)?.let(open)
        }
    }

    override fun onCleared() {
        flush()
    }

    private companion object { const val AUTOSAVE_MS = 800L }
}
