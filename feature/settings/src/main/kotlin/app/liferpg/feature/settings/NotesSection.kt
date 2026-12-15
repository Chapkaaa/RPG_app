package app.liferpg.feature.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.notes.NotesFolderAccess
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing

/** Notes folder (SAF tree, re-pickable) and the daily-note template (spec §5, §9). */
@Composable
internal fun NotesSection(vm: SettingsViewModel) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching { NotesFolderAccess.persist(context.contentResolver, uri) }.getOrNull()?.let { vm.setNotesFolder(uri.toString(), it) }
        }
    }
    var template by rememberSaveable(s.dailyTemplate) { mutableStateOf(s.dailyTemplate) }
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        Text(
            s.notesFolderName?.let { stringResource(R.string.settings_notes_folder_in_use, it) } ?: stringResource(R.string.settings_notes_folder_none),
            style = t.body, color = c.text,
        )
        LrSecondaryButton(
            stringResource(if (s.notesTreeUri == null) R.string.settings_notes_pick else R.string.settings_notes_repick),
            { picker.launch(null) }, icon = LrIcon.Folder,
        )
        Text(stringResource(R.string.settings_notes_repick_hint), style = t.bodySmall, color = c.textMuted)
        LrTextField(
            template, { template = it.take(2_000) }, label = stringResource(R.string.settings_daily_template),
            helper = stringResource(R.string.settings_daily_template_hint), singleLine = false,
        )
        LrSecondaryButton(stringResource(app.liferpg.core.design.R.string.common_save), { vm.setDailyTemplate(template) }, enabled = template != s.dailyTemplate)
    }
}
