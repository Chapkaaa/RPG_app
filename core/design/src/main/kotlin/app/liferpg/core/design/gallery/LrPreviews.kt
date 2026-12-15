package app.liferpg.core.design.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.component.HeroStage
import app.liferpg.core.design.component.HeroStageState
import app.liferpg.core.design.component.HubTile
import app.liferpg.core.design.component.LrCheckbox
import app.liferpg.core.design.component.LrDangerButton
import app.liferpg.core.design.component.LrHpBar
import app.liferpg.core.design.component.LrListRow
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrStatBar
import app.liferpg.core.design.component.LrTagChip
import app.liferpg.core.design.component.LrTextField
import app.liferpg.core.design.component.LrToast
import app.liferpg.core.design.component.LrToastKind
import app.liferpg.core.design.component.LrToggle
import app.liferpg.core.design.component.LrXpBar
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrModule
import app.liferpg.core.design.theme.LrStat

@Preview(name = "Miami Night", backgroundColor = 0xFF0B0614, showBackground = true, widthDp = 360)
@Preview(name = "Miami Day", backgroundColor = 0xFFFFF4EC, showBackground = true, widthDp = 360, uiMode = android.content.res.Configuration.UI_MODE_NIGHT_NO)
internal annotation class LrThemePreviews

@Preview(name = "Night 130%", fontScale = 1.3f, backgroundColor = 0xFF0B0614, showBackground = true, widthDp = 360)
@Preview(name = "Day 130% uk", fontScale = 1.3f, locale = "uk", backgroundColor = 0xFFFFF4EC, showBackground = true, widthDp = 360)
internal annotation class LrFontScalePreviews

@Composable
private fun Both(content: @Composable () -> Unit) {
    Column {
        LifeRpgTheme(darkTheme = true) { Column(Modifier.background(LifeRpgTheme.colors.bg).padding(16.dp)) { content() } }
        LifeRpgTheme(darkTheme = false) { Column(Modifier.background(LifeRpgTheme.colors.bg).padding(16.dp)) { content() } }
    }
}

@LrThemePreviews @LrFontScalePreviews
@Composable
private fun HubTilesPreview() = Both {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HubTile(LrModule.NOTES, "Notes", "128", {}, Modifier.size(104.dp, 120.dp), attention = true, glow = true)
        HubTile(LrModule.TASKS, "Завдання", "5 до сьогодні", {}, Modifier.size(104.dp, 120.dp))
        HubTile(LrModule.STATS, "Статистика", "РІВ 12", {}, Modifier.size(104.dp, 120.dp))
    }
}

@LrThemePreviews
@Composable
private fun HeroStagePreview() = Both {
    HeroStage(HeroStageState(12, "Rising operative", 82, 1240, 1500, "HP", "XP", "LV"), Modifier.fillMaxWidth().height(320.dp)) {}
}

@LrThemePreviews @LrFontScalePreviews
@Composable
private fun ButtonsPreview() = Both {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LrPrimaryButton("Complete", {})
        LrSecondaryButton("Деталі", {})
        LrDangerButton("Relapse", {}, icon = LrIcon.Close)
    }
}

@LrThemePreviews
@Composable
private fun ProgressPreview() = Both {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LrXpBar(0.6f); LrHpBar(86); LrHpBar(52); LrHpBar(18)
        LrStat.entries.forEach { LrStatBar(it, it.name, 0.55f, "55") }
    }
}

@LrThemePreviews @LrFontScalePreviews
@Composable
private fun ControlsPreview() = Both {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row { LrCheckbox(true, {}, "done"); LrToggle(true, {}, "on") }
        LrSegmentedControl(listOf(0 to "Системна", 1 to "Темна", 2 to "Світла"), 1, {})
        LrTextField("", {}, label = "Назва звички", placeholder = "Віджимання")
        LrTagChip("навчання й розвиток", null)
        LrListRow("Ранкова пробіжка", subtitle = "Сила · щодня", leading = LrIcon.Habits, onClick = {})
        LrToast("Звичку виконано · +20 XP", LrToastKind.Success)
    }
}
