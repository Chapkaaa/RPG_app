package app.liferpg.feature.hero

import androidx.compose.ui.graphics.Color
import app.liferpg.core.design.theme.LrColors
import app.liferpg.game.Rarity

/** Achievement id → name / description string (generated list; ids come from `app.liferpg.game.Achievements`). */
object AchievementText {
    val names: Map<String, Int> = mapOf(
        "first_step" to R.string.ach_first_step_name,
        "week_warrior" to R.string.ach_week_warrior_name,
        "fortnight" to R.string.ach_fortnight_name,
        "iron_routine" to R.string.ach_iron_routine_name,
        "centurion" to R.string.ach_centurion_name,
        "perfect_day" to R.string.ach_perfect_day_name,
        "perfect_week" to R.string.ach_perfect_week_name,
        "variety_pack" to R.string.ach_variety_pack_name,
        "day_one" to R.string.ach_day_one_name,
        "three_days" to R.string.ach_three_days_name,
        "one_week_clean" to R.string.ach_one_week_clean_name,
        "two_weeks_clean" to R.string.ach_two_weeks_clean_name,
        "month_iron_will" to R.string.ach_month_iron_will_name,
        "back_on_the_horse" to R.string.ach_back_on_the_horse_name,
        "ninety" to R.string.ach_ninety_name,
        "getting_things_done" to R.string.ach_getting_things_done_name,
        "ten_down" to R.string.ach_ten_down_name,
        "century_of_tasks" to R.string.ach_century_of_tasks_name,
        "divide_and_conquer" to R.string.ach_divide_and_conquer_name,
        "clean_slate" to R.string.ach_clean_slate_name,
        "deep_project" to R.string.ach_deep_project_name,
        "first_entry" to R.string.ach_first_entry_name,
        "diarist" to R.string.ach_diarist_name,
        "knowledge_base" to R.string.ach_knowledge_base_name,
        "connected" to R.string.ach_connected_name,
        "wordsmith" to R.string.ach_wordsmith_name,
        "tagger" to R.string.ach_tagger_name,
        "first_transaction" to R.string.ach_first_transaction_name,
        "bookkeeper" to R.string.ach_bookkeeper_name,
        "on_budget" to R.string.ach_on_budget_name,
        "saver" to R.string.ach_saver_name,
        "multi_wallet" to R.string.ach_multi_wallet_name,
        "financial_month" to R.string.ach_financial_month_name,
        "level_10" to R.string.ach_level_10_name,
        "level_20" to R.string.ach_level_20_name,
        "fully_dressed" to R.string.ach_fully_dressed_name,
        "phoenix" to R.string.ach_phoenix_name,
        "balanced" to R.string.ach_balanced_name,
        "half_year_hero" to R.string.ach_half_year_hero_name,
    )
    val descriptions: Map<String, Int> = mapOf(
        "first_step" to R.string.ach_first_step_desc,
        "week_warrior" to R.string.ach_week_warrior_desc,
        "fortnight" to R.string.ach_fortnight_desc,
        "iron_routine" to R.string.ach_iron_routine_desc,
        "centurion" to R.string.ach_centurion_desc,
        "perfect_day" to R.string.ach_perfect_day_desc,
        "perfect_week" to R.string.ach_perfect_week_desc,
        "variety_pack" to R.string.ach_variety_pack_desc,
        "day_one" to R.string.ach_day_one_desc,
        "three_days" to R.string.ach_three_days_desc,
        "one_week_clean" to R.string.ach_one_week_clean_desc,
        "two_weeks_clean" to R.string.ach_two_weeks_clean_desc,
        "month_iron_will" to R.string.ach_month_iron_will_desc,
        "back_on_the_horse" to R.string.ach_back_on_the_horse_desc,
        "ninety" to R.string.ach_ninety_desc,
        "getting_things_done" to R.string.ach_getting_things_done_desc,
        "ten_down" to R.string.ach_ten_down_desc,
        "century_of_tasks" to R.string.ach_century_of_tasks_desc,
        "divide_and_conquer" to R.string.ach_divide_and_conquer_desc,
        "clean_slate" to R.string.ach_clean_slate_desc,
        "deep_project" to R.string.ach_deep_project_desc,
        "first_entry" to R.string.ach_first_entry_desc,
        "diarist" to R.string.ach_diarist_desc,
        "knowledge_base" to R.string.ach_knowledge_base_desc,
        "connected" to R.string.ach_connected_desc,
        "wordsmith" to R.string.ach_wordsmith_desc,
        "tagger" to R.string.ach_tagger_desc,
        "first_transaction" to R.string.ach_first_transaction_desc,
        "bookkeeper" to R.string.ach_bookkeeper_desc,
        "on_budget" to R.string.ach_on_budget_desc,
        "saver" to R.string.ach_saver_desc,
        "multi_wallet" to R.string.ach_multi_wallet_desc,
        "financial_month" to R.string.ach_financial_month_desc,
        "level_10" to R.string.ach_level_10_desc,
        "level_20" to R.string.ach_level_20_desc,
        "fully_dressed" to R.string.ach_fully_dressed_desc,
        "phoenix" to R.string.ach_phoenix_desc,
        "balanced" to R.string.ach_balanced_desc,
        "half_year_hero" to R.string.ach_half_year_hero_desc,
    )
}

/** Rarity colour (always paired with the rarity word, never colour alone). */
fun LrColors.rarity(r: Rarity): Color = when (r) {
    Rarity.COMMON -> textMuted
    Rarity.RARE -> secondary
    Rarity.EPIC -> violet
    Rarity.LEGENDARY -> gold
}

fun rarityWord(r: Rarity): Int = when (r) {
    Rarity.COMMON -> R.string.rarity_common
    Rarity.RARE -> R.string.rarity_rare
    Rarity.EPIC -> R.string.rarity_epic
    Rarity.LEGENDARY -> R.string.rarity_legendary
}
