package app.liferpg.feature.game

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrFilterChip
import app.liferpg.core.design.component.LrPrimaryButton
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrTertiaryButton
import app.liferpg.core.design.component.LrXpBar
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.feature.hero.GameText
import app.liferpg.game.Items
import app.liferpg.game.QuestOffer
import app.liferpg.game.QuestTier
import app.liferpg.game.Rarity
import app.liferpg.game.Stat

/** Names of board cards: built from the template and its data, never prose (master prompt § 4). */
object QuestText {
    @Composable
    fun title(o: QuestOffer): String {
        val district = o.stat?.let { stringResource(NeonText.district(it)) } ?: ""
        val src = o.sourceName ?: ""
        return when {
            o.templateId.endsWith("_actions") -> stringResource(R.string.quest_stat_actions, district)
            o.templateId.endsWith("_days") && o.stat != null && o.metric.startsWith("stat_days") -> stringResource(R.string.quest_stat_days, district)
            o.templateId.endsWith("_habits") -> stringResource(R.string.quest_stat_habits, district)
            else -> when (o.templateId) {
                "str_hard" -> stringResource(R.string.quest_hard, district)
                "int_notes" -> stringResource(R.string.quest_notes)
                "int_daily_notes" -> stringResource(R.string.quest_daily_notes)
                "dis_on_time" -> stringResource(R.string.quest_on_time)
                "dis_tasks" -> stringResource(R.string.quest_tasks)
                "dis_perfect_days" -> stringResource(R.string.quest_perfect_days)
                "wlt_tx_days" -> stringResource(R.string.quest_tx_days)
                "wil_clean_days" -> stringResource(R.string.quest_clean_days)
                "wild_vow_habit" -> stringResource(R.string.quest_vow_habit, src)
                "wild_vow_each" -> stringResource(R.string.quest_vow_each)
                "wild_shadow_clean" -> stringResource(R.string.quest_shadow_clean, src)
                "wild_oldest_task" -> stringResource(R.string.quest_oldest_task, src)
                "wild_active_days" -> stringResource(R.string.quest_active_days)
                else -> o.templateId
            }
        }
    }

    fun tier(t: QuestTier): Int = when (t) {
        QuestTier.BRONZE -> R.string.tier_bronze
        QuestTier.SILVER -> R.string.tier_silver
        QuestTier.GOLD -> R.string.tier_gold
    }

    fun item(id: String): Int = when (id) {
        Items.FREEZE -> R.string.item_freeze
        Items.POTION -> R.string.item_potion
        Items.FOCUS -> R.string.item_focus
        Items.REROLL -> R.string.item_reroll
        else -> R.string.item_voucher
    }

    fun rarity(r: Rarity): Int = when (r) {
        Rarity.COMMON -> R.string.rarity_common
        Rarity.RARE -> R.string.rarity_rare
        Rarity.EPIC -> R.string.rarity_epic
        Rarity.LEGENDARY -> R.string.rarity_legendary
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardCard(ui: GameUi, tiers: Map<String, QuestTier>, onTier: (String, QuestTier) -> Unit, onAccept: (String) -> Unit, onReroll: (String) -> Unit) {
    val board = ui.board ?: return
    val q = ui.economy.quest
    val c = LifeRpgTheme.colors
    LrSectionLabel(stringResource(R.string.board_title, board.weekId.substringAfter("-W").toIntOrNull() ?: 0))
    val rerollsLeft = (q.rerollsPerWeek + board.extraRerolls - board.rerollsUsed).coerceAtLeast(0).coerceAtMost(board.reserve.size - board.rerollsUsed)
    Text(
        stringResource(R.string.board_status, board.accepted.size, q.acceptMax, rerollsLeft),
        style = LifeRpgTheme.type.counterTiny, color = c.textMuted,
    )
    if (!ui.canAccept && board.accepted.size < q.acceptMax) {
        Text(stringResource(R.string.board_closed), style = LifeRpgTheme.type.bodySmall, color = c.textMuted)
    }
    board.offers.forEach { o ->
        val acc = board.accepted[o.offerId]
        LrCardColumn(spacing = LrSpacing.s8, borderColor = if (acc?.done == true) c.success else c.outline) {
            Text(QuestText.title(o), style = LifeRpgTheme.type.bodyStrong, color = c.text)
            if (acc != null) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(QuestText.tier(acc.tier)), style = LifeRpgTheme.type.counterTiny, color = c.textMuted)
                    Text(stringResource(R.string.board_progress, minOf(acc.progress, acc.target), acc.target), style = LifeRpgTheme.type.counterSmall, color = c.text)
                }
                LrXpBar(minOf(acc.progress, acc.target).toFloat() / acc.target.coerceAtLeast(1), Modifier.fillMaxWidth())
                if (acc.done) Text(stringResource(R.string.board_done), style = LifeRpgTheme.type.bodySmall, color = c.success)
            } else if (ui.canAccept && board.accepted.size < q.acceptMax) {
                val picked = tiers[o.offerId] ?: QuestTier.BRONZE
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    QuestTier.entries.forEach { t ->
                        LrFilterChip(
                            stringResource(R.string.board_tier_chip, stringResource(QuestText.tier(t)), o.target(t)),
                            picked == t, { onTier(o.offerId, t) },
                        )
                    }
                }
                val i = picked.ordinal
                val reward = stringResource(R.string.board_reward, q.tierXp[i], q.tierCredits[i])
                Text(
                    if (picked == QuestTier.GOLD) stringResource(R.string.board_reward_gold, reward, q.goldChestPercent) else reward,
                    style = LifeRpgTheme.type.bodySmall, color = c.textMuted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                    LrPrimaryButton(stringResource(R.string.board_accept), { onAccept(o.offerId) })
                    if (rerollsLeft > 0) LrTertiaryButton(stringResource(R.string.board_reroll), { onReroll(o.offerId) })
                }
            } else {
                Text(stringResource(R.string.board_targets, o.target(QuestTier.BRONZE), o.target(QuestTier.SILVER), o.target(QuestTier.GOLD)), style = LifeRpgTheme.type.counterTiny, color = c.textMuted)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InventoryCard(ui: GameUi, loot: Loot?, onOpenChest: () -> Unit, onDismissLoot: () -> Unit, onBuy: (String) -> Unit, onUse: (String, Stat?) -> Unit, onOpenWardrobe: () -> Unit) {
    val c = LifeRpgTheme.colors
    val cons = ui.economy.consumables
    LrSectionLabel(stringResource(R.string.inventory_title))
    LrCardColumn(spacing = LrSpacing.s8) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.inventory_chests, ui.chests), style = LifeRpgTheme.type.counterSmall, color = c.text)
            if (ui.chests > 0) LrPrimaryButton(stringResource(R.string.inventory_open), onOpenChest)
        }
        loot?.let { l ->
            val parts = buildList {
                if (l.credits > 0) add(stringResource(R.string.loot_credits, l.credits))
                l.items.forEach { (id, n) ->
                    val name = if (id.startsWith("voucher.")) {
                        val r = Rarity.entries.firstOrNull { "voucher.${it.name}" == id }
                        stringResource(R.string.item_voucher_rarity, r?.let { stringResource(QuestText.rarity(it)) } ?: "")
                    } else stringResource(QuestText.item(id))
                    add(stringResource(R.string.loot_item, name, n))
                }
                if (l.shards > 0) add(stringResource(R.string.loot_shard, l.shards))
            }
            Text(stringResource(R.string.loot_line, parts.joinToString(", ")), style = LifeRpgTheme.type.body, color = c.text)
            LrTertiaryButton(stringResource(R.string.loot_ok), onDismissLoot)
        }
        Text(stringResource(R.string.inventory_shards, ui.shards, ui.economy.surprise.shardsForLegendary), style = LifeRpgTheme.type.counterTiny, color = c.textMuted)
        val vouchers = Rarity.entries.mapNotNull { r -> (ui.inventory[Items.voucher(r)] ?: 0).takeIf { it > 0 }?.let { r to it } }
        if (vouchers.isNotEmpty()) {
            val list = vouchers.map { (r, n) -> stringResource(R.string.loot_item, stringResource(QuestText.rarity(r)), n) }
            Text(stringResource(R.string.inventory_vouchers, list.joinToString(", ")), style = LifeRpgTheme.type.counterTiny, color = c.textMuted)
            LrSecondaryButton(stringResource(R.string.inventory_to_wardrobe), onOpenWardrobe, Modifier.fillMaxWidth())
        }
    }
    LrCardColumn(spacing = LrSpacing.s8) {
        var focusStat by remember { mutableStateOf<Stat?>(null) }
        Items.CONSUMABLES.forEach { id ->
            val have = ui.inventory[id] ?: 0
            val price = cons.prices[id] ?: 0
            Text(stringResource(R.string.inventory_item, stringResource(QuestText.item(id)), have), style = LifeRpgTheme.type.bodyStrong, color = c.text)
            val hint = when (id) {
                Items.FREEZE -> stringResource(R.string.item_freeze_hint, cons.maxHeld[id] ?: 0)
                Items.POTION -> stringResource(R.string.item_potion_hint, cons.potionHp)
                else -> stringResource(itemHint(id))
            }
            Text(hint, style = LifeRpgTheme.type.bodySmall, color = c.textMuted)
            if (id == Items.FOCUS && have > 0) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                    Stat.entries.forEach { s -> LrFilterChip(stringResource(GameText.statShort(s)), focusStat == s, { focusStat = s }) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8), verticalAlignment = Alignment.CenterVertically) {
                LrSecondaryButton(stringResource(R.string.inventory_buy, price), { onBuy(id) }, enabled = ui.credits >= price)
                val canUse = have > 0 && id != Items.FREEZE && (id != Items.FOCUS || focusStat != null)
                if (canUse) LrTertiaryButton(stringResource(R.string.inventory_use), { onUse(id, if (id == Items.FOCUS) focusStat else null) })
            }
        }
    }
}

private fun itemHint(id: String): Int = when (id) {
    Items.FOCUS -> R.string.item_focus_hint
    else -> R.string.item_reroll_hint
}
