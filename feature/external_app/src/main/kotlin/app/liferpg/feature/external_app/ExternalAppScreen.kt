package app.liferpg.feature.external_app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.liferpg.core.data.settings.SettingsRepository
import app.liferpg.core.design.component.LrBottomSheet
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrTertiaryButton
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExternalAppViewModel @Inject constructor(
    private val settings: SettingsRepository,
) : ViewModel() {
    val savedPackage = settings.settings.map { it.externalAppPackage.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(pkg: String) = viewModelScope.launch { settings.setExternalAppPackage(pkg) }
}

@Composable
fun ExternalAppScreen(onBack: () -> Unit, viewModel: ExternalAppViewModel = hiltViewModel()) {
    val saved by viewModel.savedPackage.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    var input by rememberSaveable { mutableStateOf<String?>(null) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    var launchFailed by rememberSaveable { mutableStateOf(false) }
    var savedNow by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(saved) { if (input == null && saved != null) input = saved }
    val text = input.orEmpty()

    LrScaffold(title = stringResource(R.string.external_title), onBack = onBack) { padding ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s16),
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                LrIcon(LrIcon.Crypto, null, tint = c.violet, size = 56.dp)
                Text(stringResource(R.string.external_coming_soon), style = t.h1, color = c.text)
                Text(stringResource(R.string.external_explainer), style = t.body, color = c.textMuted, textAlign = TextAlign.Center)
                val linked = saved?.takeIf { it.isNotBlank() }
                app.liferpg.core.design.component.LrTagChip(
                    if (linked != null) stringResource(R.string.external_linked, linked) else stringResource(R.string.external_not_linked),
                    if (linked != null) c.success else c.textMuted,
                )
            }
            LrCardColumn(Modifier.fillMaxWidth(), spacing = LrSpacing.s8) {
                Text(stringResource(R.string.external_planned), style = t.label, color = c.textMuted)
                listOf(R.string.external_planned_1, R.string.external_planned_2, R.string.external_planned_3).forEach {
                    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                        LrIcon(LrIcon.Star, null, tint = c.violet, size = 16.dp)
                        Text(stringResource(it), style = t.bodySmall, color = c.text)
                    }
                }
            }
            LrCardColumn(Modifier.fillMaxWidth()) {
                LrTextField(
                    value = text,
                    onValueChange = { input = it.trim(); launchFailed = false; savedNow = false },
                    label = stringResource(R.string.external_package_label),
                    placeholder = "com.example.app",
                    error = if (launchFailed) stringResource(R.string.external_launch_failed) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.None, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth(),
                )
                LrSecondaryButton(stringResource(R.string.external_pick_installed), { pickerOpen = true }, Modifier.fillMaxWidth())
                LrPrimaryButton(stringResource(R.string.external_save), { viewModel.save(text); savedNow = true }, Modifier.fillMaxWidth())
                if (savedNow) Text(stringResource(if (text.isBlank()) R.string.external_saved_cleared else R.string.external_saved), style = t.bodySmall, color = c.success)
                LrTertiaryButton(
                    stringResource(R.string.external_test_launch),
                    { launchFailed = !ExternalAppLauncher.launch(context, text) },
                    enabled = text.isNotBlank(),
                )
            }
        }
    }

    if (pickerOpen) {
        val apps = remember { ExternalAppLauncher.launchableApps(context) }
        LrBottomSheet(onDismiss = { pickerOpen = false }, title = stringResource(R.string.external_pick_installed)) {
            LazyColumn(Modifier.heightIn(max = 480.dp), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                items(apps, key = { it.packageName }) { app ->
                    LrListRow(app.label, subtitle = app.packageName, onClick = {
                        input = app.packageName; pickerOpen = false; launchFailed = false
                    })
                }
            }
        }
    }
}
