package app.liferpg.feature.notes

import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.notes.Markdown
import app.liferpg.core.data.notes.MdEdit
import app.liferpg.core.data.notes.MdText
import app.liferpg.core.design.R as DR
import app.liferpg.core.design.component.LrBottomSheet
import app.liferpg.core.design.component.LrDialog
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrToast
import app.liferpg.core.design.component.LrToastKind
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrShapes
import app.liferpg.core.design.theme.LrSpacing
import kotlinx.coroutines.delay
import java.time.format.TextStyle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NoteEditorScreen(onBack: () -> Unit, navigate: (Any) -> Unit, replace: (Any) -> Unit, viewModel: NoteEditorViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val value = viewModel.value
    val backlinks by viewModel.backlinks.collectAsStateWithLifecycle()
    val all by viewModel.allNotes.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val th = rememberMdTheme()
    val bodyFocus = remember { FocusRequester() }
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val weekdays = remember(locale) { java.time.DayOfWeek.entries.map { it.getDisplayName(TextStyle.FULL_STANDALONE, locale) } }
    LaunchedEffect(Unit) { viewModel.load(weekdays) }

    // save when the app goes to the background; pick up external edits when it comes back
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_PAUSE -> viewModel.flush()
                Lifecycle.Event.ON_RESUME -> viewModel.refreshIfChanged()
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }

    var menu by rememberSaveable { mutableStateOf(false) }
    var moving by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val back = { viewModel.flush(); onBack() }

    fun openTap(tap: MdTap) {
        when (tap) {
            is MdTap.Wiki -> viewModel.openLink(tap.target) { id -> navigate(NoteEditorRoute(id, preview = true)) }
            is MdTap.Tag -> navigate(NotesTagsRoute(tap.tag))
            is MdTap.Check -> viewModel.toggleCheck(tap.sourceOffset)
            is MdTap.Url -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, tap.url.toUri())) }
        }
    }

    LrScaffold(
        title = "",
        onBack = back,
        actions = {
            if (ui.status == EditorStatus.READY) {
                LrIconButton(if (ui.preview) LrIcon.Edit else LrIcon.Preview, stringResource(if (ui.preview) R.string.notes_edit_mode else R.string.notes_read_mode), viewModel::togglePreview)
                LrIconButton(if (ui.pinned) LrIcon.Unpin else LrIcon.Pin, stringResource(if (ui.pinned) R.string.notes_unpin else R.string.notes_pin), viewModel::togglePin)
                LrIconButton(LrIcon.More, stringResource(R.string.notes_more), { menu = true })
            }
        },
    ) { pad ->
        when (ui.status) {
            EditorStatus.LOADING -> return@LrScaffold
            EditorStatus.NO_FOLDER -> {
                Column(Modifier.padding(pad), verticalArrangement = Arrangement.spacedBy(LrSpacing.s16)) {
                    Text(stringResource(R.string.notes_pick_first), style = t.body, color = c.text)
                    LrPrimaryButton(stringResource(R.string.notes_open_notes), { replace(NotesRoute()) }, icon = LrIcon.Folder)
                }
                return@LrScaffold
            }
            EditorStatus.NOT_FOUND -> {
                Text(stringResource(R.string.notes_not_found), style = t.body, color = c.textMuted, modifier = Modifier.padding(pad))
                return@LrScaffold
            }
            EditorStatus.READY -> Unit
        }
        val mdText = MdText(value.text, value.selection.start, value.selection.end)
        val query = if (ui.preview) null else MdEdit.linkQuery(mdText)
        val linkHere = if (ui.preview || query != null) null else MdEdit.linkAt(value.text, value.selection.start)
        Column(Modifier.fillMaxSize().consumeWindowInsets(pad).imePadding()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(pad),
                verticalArrangement = Arrangement.spacedBy(LrSpacing.s12),
            ) {
                TitleField(ui.title, ui.folder, selectAll = viewModel.selectTitle, onRename = viewModel::rename, onNext = { runCatching { bodyFocus.requestFocus() } })
                if (ui.preview) {
                    val rendered = remember(value.text, th) { renderMarkdown(value.text, th) { openTap(it) } }
                    Text(rendered, style = t.body.copy(color = c.text), modifier = Modifier.fillMaxWidth())
                    if (value.text.isBlank()) Text(stringResource(R.string.notes_empty_note), style = t.body, color = c.textMuted)
                } else {
                    Editor(value, viewModel::onValue, th, Modifier.focusRequester(bodyFocus))
                }
                Backlinks(backlinks) { id -> navigate(NoteEditorRoute(id, preview = true)) }
            }
            // autocomplete for [[links]] / "open this link" while the caret is inside one
            if (query != null) {
                val (q, at) = query
                val matches = all.filter { it.id != ui.id && it.title.contains(q, ignoreCase = true) }.take(8)
                if (matches.isNotEmpty() || q.isNotBlank()) {
                    Row(
                        Modifier.fillMaxWidth().background(c.surface).horizontalScroll(rememberScrollState()).padding(LrSpacing.s8),
                        horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8),
                    ) {
                        matches.forEach { n -> LrFilterChip(n.title, false, { viewModel.apply { MdEdit.complete(it, at, n.title) } }) }
                        if (q.isNotBlank() && matches.none { it.title.equals(q, ignoreCase = true) }) {
                            LrFilterChip(stringResource(R.string.notes_link_new, q), false, { viewModel.apply { MdEdit.complete(it, at, q.trim()) } })
                        }
                    }
                }
            } else if (linkHere != null) {
                Row(Modifier.fillMaxWidth().background(c.surface).padding(LrSpacing.s8)) {
                    LrFilterChip(stringResource(R.string.notes_link_open, linkHere), false, { openTap(MdTap.Wiki(linkHere)) })
                }
            }
            if (!ui.preview) Toolbar(viewModel)
        }
        ui.message?.let { m ->
            LaunchedEffect(m.nonce) { delay(4_000); viewModel.consumeMessage() }
            Box(Modifier.fillMaxSize().padding(pad).padding(bottom = 72.dp), contentAlignment = Alignment.BottomCenter) {
                LrToast(if (m.arg != null) stringResource(m.res, m.arg) else stringResource(m.res), LrToastKind.Info)
            }
        }
    }

    if (menu) {
        LrBottomSheet(onDismiss = { menu = false }, title = ui.title) {
            Text(ui.path, style = t.bodySmall, color = c.textMuted)
            LrListRow(stringResource(if (ui.pinned) R.string.notes_unpin else R.string.notes_pin), leading = LrIcon.Pin, onClick = { viewModel.togglePin(); menu = false })
            LrListRow(stringResource(R.string.notes_move), leading = LrIcon.Move, onClick = { menu = false; moving = true })
            LrListRow(stringResource(R.string.notes_delete), leading = LrIcon.Delete, onClick = { menu = false; confirmDelete = true })
        }
    }
    if (moving) {
        val folders by viewModel.folders.collectAsStateWithLifecycle()
        FolderChooser(folders, ui.folder, exclude = null, onDismiss = { moving = false }) { viewModel.move(it); moving = false }
    }
    if (confirmDelete) {
        LrDialog(
            title = stringResource(R.string.notes_delete_title), body = stringResource(R.string.notes_delete_body),
            confirmText = stringResource(R.string.notes_delete), onConfirm = { confirmDelete = false; viewModel.trash(onBack) },
            dismissText = stringResource(DR.string.common_cancel), onDismiss = { confirmDelete = false }, destructive = true, icon = LrIcon.Delete,
        )
    }
}

/**
 * Title = file name. Renames the file when editing ends (keyboard Done or focus leaves). A new note
 * opens with the whole title selected and the keyboard up, so typing replaces "Untitled"; Done
 * moves on to the text.
 */
@Composable
private fun TitleField(title: String, folder: String, selectAll: Boolean, onRename: (String) -> Unit, onNext: () -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    var asked by rememberSaveable { mutableStateOf(false) }
    var text by remember(title) { mutableStateOf(TextFieldValue(title, if (selectAll && !asked) TextRange(0, title.length) else TextRange(title.length))) }
    var focused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    if (selectAll && !asked && title.isNotEmpty()) {
        LaunchedEffect(Unit) { delay(150); focus.requestFocus(); keyboard?.show(); asked = true }
    }
    Column {
        if (folder.isNotEmpty()) Text(folder, style = t.bodySmall, color = c.textMuted)
        BasicTextField(
            value = text,
            onValueChange = {
                // Enter in the title (hardware keys, some keyboards) = move on to the text
                if (it.text.contains('\n')) {
                    val clean = it.text.replace("\n", "")
                    text = TextFieldValue(clean, TextRange(clean.length))
                    onRename(clean); onNext()
                } else text = it
            },
            textStyle = t.h1.copy(color = c.text, fontFamily = displayFamilyFor(text.text, t)),
            cursorBrush = SolidColor(c.secondary),
            singleLine = false,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { onRename(text.text); onNext() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { f ->
                if (focused && !f.isFocused) onRename(text.text)
                focused = f.isFocused
            },
        )
    }
}

@Composable
private fun Editor(value: androidx.compose.ui.text.input.TextFieldValue, onValue: (androidx.compose.ui.text.input.TextFieldValue) -> Unit, th: MdTheme, modifier: Modifier = Modifier) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    // Plain holder, not state: writing state from onTextLayout would re-layout forever.
    val layout = remember { arrayOfNulls<TextLayoutResult>(1) }
    val spans = remember(value.text) { Markdown.spans(value.text) }
    val transformation = remember(th) { MarkdownTransformation(th) { Markdown.spans(it) } }
    val placeholder = stringResource(R.string.notes_start_typing)
    BasicTextField(
        value = value,
        onValueChange = onValue,
        textStyle = t.body.copy(color = c.text),
        cursorBrush = SolidColor(c.secondary),
        visualTransformation = transformation,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        onTextLayout = { layout[0] = it },
        modifier = modifier.fillMaxWidth().heightIn(min = 240.dp)
            .markdownBlocks({ layout[0] }, { spans }, c),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().padding(start = 8.dp)) {
                if (value.text.isEmpty()) Text(placeholder, style = t.body, color = c.textMuted)
                inner()
            }
        },
    )
}

/** Formatting toolbar (HANDOFF §8.14): surface-2 bar, top-left cut 14, 48 dp icon buttons, above the keyboard. */
@Composable
private fun Toolbar(vm: NoteEditorViewModel) {
    val c = LifeRpgTheme.colors
    val shape = LrShapes.sheet
    Row(
        Modifier.fillMaxWidth().clip(shape).background(c.surface2).horizontalScroll(rememberScrollState()).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        val items: List<Triple<LrIcon, Int, (MdText) -> MdText>> = listOf(
            Triple(LrIcon.MdHeading, R.string.md_heading) { v -> MdEdit.heading(v) },
            Triple(LrIcon.MdBold, R.string.md_bold) { v -> MdEdit.inline(v, MdEdit.Inline.BOLD) },
            Triple(LrIcon.MdItalic, R.string.md_italic) { v -> MdEdit.inline(v, MdEdit.Inline.ITALIC) },
            Triple(LrIcon.MdStrike, R.string.md_strike) { v -> MdEdit.inline(v, MdEdit.Inline.STRIKE) },
            Triple(LrIcon.ListIcon, R.string.md_bullets) { v -> MdEdit.prefix(v, MdEdit.Prefix.BULLET) },
            Triple(LrIcon.MdNumbered, R.string.md_numbered) { v -> MdEdit.prefix(v, MdEdit.Prefix.NUMBERED) },
            Triple(LrIcon.MdChecklist, R.string.md_checklist) { v -> MdEdit.prefix(v, MdEdit.Prefix.CHECK) },
            Triple(LrIcon.MdQuote, R.string.md_quote) { v -> MdEdit.prefix(v, MdEdit.Prefix.QUOTE) },
            Triple(LrIcon.MdCode, R.string.md_code) { v -> MdEdit.inline(v, MdEdit.Inline.CODE) },
            Triple(LrIcon.MdDivider, R.string.md_divider) { v -> MdEdit.divider(v) },
            Triple(LrIcon.MdLink, R.string.md_link) { v -> MdEdit.wikilink(v) },
            Triple(LrIcon.MdTag, R.string.md_tag) { v -> MdEdit.tag(v) },
        )
        items.forEach { (icon, label, op) ->
            LrIconButton(icon, stringResource(label), { vm.apply(op) }, tint = c.text)
        }
    }
}

@Composable
private fun Backlinks(list: List<app.liferpg.core.data.notes.NoteSummary>, open: (String) -> Unit) {
    if (list.isEmpty()) return // nothing links here: no empty box
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    Column(
        Modifier.fillMaxWidth().padding(top = LrSpacing.s16).clip(LrShapes.listRow).background(c.surface).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(LrSpacing.s4),
    ) {
        Text(stringResource(R.string.notes_backlinks, list.size), style = t.label, color = c.textMuted)
        list.forEach { n ->
            Text(
                n.title, style = t.body.copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline), color = c.secondary,
                modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp).clickable(role = Role.Button) { open(n.id) }.padding(vertical = LrSpacing.s8),
            )
        }
    }
}

/** HANDOFF: Exo 2 for strings containing Cyrillic, Chakra Petch otherwise (user text of unknown script). */
fun displayFamilyFor(text: String, t: app.liferpg.core.design.theme.LrTypography): androidx.compose.ui.text.font.FontFamily? =
    if (text.any { it in 'Ѐ'..'ӿ' }) app.liferpg.core.design.theme.Exo2 else t.h1.fontFamily

/** Picks a target folder (root first). */
@Composable
fun FolderChooser(
    folders: List<app.liferpg.core.data.notes.NoteFolder>,
    current: String,
    exclude: String?,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    val c = LifeRpgTheme.colors
    LrBottomSheet(onDismiss = onDismiss, title = stringResource(R.string.notes_move_to)) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val all = listOf("") + folders.map { it.path }.filter { exclude == null || (it != exclude && !it.startsWith("$exclude/")) }
            all.forEach { p ->
                val depth = if (p.isEmpty()) 0 else p.count { it == '/' } + 1
                LrListRow(
                    if (p.isEmpty()) stringResource(R.string.notes_root) else p.substringAfterLast('/'),
                    modifier = Modifier.padding(start = (depth * 12).dp),
                    leading = LrIcon.Folder,
                    selected = p == current,
                    onClick = { onPick(p) },
                    trailing = { if (p == current) app.liferpg.core.design.icon.LrIcon(LrIcon.Check, null, tint = c.secondary) },
                )
            }
        }
    }
}
