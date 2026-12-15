package app.liferpg.core.design.icon

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.liferpg.core.design.R
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrModule
import app.liferpg.core.design.theme.LrStat

/**
 * Line icons (Lucide, ISC) converted to vector drawables: 24 dp grid, 1.75 dp stroke, round
 * joins. Module icons carry a 20 % duotone fill that takes the tint colour.
 * Regenerate with the converter noted in DECISIONS.md when adding icons.
 */
enum class LrIcon(@param:DrawableRes val res: Int) {
    Notes(R.drawable.ic_lr_notes),
    Tasks(R.drawable.ic_lr_tasks),
    Habits(R.drawable.ic_lr_habits),
    Finance(R.drawable.ic_lr_finance),
    Crypto(R.drawable.ic_lr_crypto),
    Stats(R.drawable.ic_lr_stats),
    Settings(R.drawable.ic_lr_settings),
    Hp(R.drawable.ic_lr_hp),
    Xp(R.drawable.ic_lr_xp),
    StatStr(R.drawable.ic_lr_stat_str),
    StatInt(R.drawable.ic_lr_stat_int),
    StatDis(R.drawable.ic_lr_stat_dis),
    StatWlt(R.drawable.ic_lr_stat_wlt),
    StatWil(R.drawable.ic_lr_stat_wil),
    Lock(R.drawable.ic_lr_lock),
    Check(R.drawable.ic_lr_check),
    Back(R.drawable.ic_lr_back),
    Chevron(R.drawable.ic_lr_chevron),
    Plus(R.drawable.ic_lr_plus),
    Search(R.drawable.ic_lr_search),
    Star(R.drawable.ic_lr_star),
    Close(R.drawable.ic_lr_close),
    Language(R.drawable.ic_lr_language),
    Theme(R.drawable.ic_lr_theme),
    Backup(R.drawable.ic_lr_backup),
    Info(R.drawable.ic_lr_info),
    Calendar(R.drawable.ic_lr_calendar),
    Clock(R.drawable.ic_lr_clock),
    Delete(R.drawable.ic_lr_delete),
    Edit(R.drawable.ic_lr_edit),
    Archive(R.drawable.ic_lr_archive),
    Tag(R.drawable.ic_lr_tag),
    Undo(R.drawable.ic_lr_undo),
    Sort(R.drawable.ic_lr_sort),
    Expand(R.drawable.ic_lr_expand),
    Flag(R.drawable.ic_lr_flag),
    ListIcon(R.drawable.ic_lr_list),
    Skip(R.drawable.ic_lr_skip),
    Fail(R.drawable.ic_lr_fail),
    More(R.drawable.ic_lr_more),
    HBook(R.drawable.ic_lr_h_book),
    HMoon(R.drawable.ic_lr_h_moon),
    HWater(R.drawable.ic_lr_h_water),
    HCigarette(R.drawable.ic_lr_h_cigarette),
    HWine(R.drawable.ic_lr_h_wine),
    HCoffee(R.drawable.ic_lr_h_coffee),
    HPhone(R.drawable.ic_lr_h_phone),
    HWalk(R.drawable.ic_lr_h_walk),
    HApple(R.drawable.ic_lr_h_apple),
    HBed(R.drawable.ic_lr_h_bed),
    HMusic(R.drawable.ic_lr_h_music),
    HWrite(R.drawable.ic_lr_h_write),
    HSun(R.drawable.ic_lr_h_sun),
    HGame(R.drawable.ic_lr_h_game),
    FCart(R.drawable.ic_lr_f_cart),
    FFood(R.drawable.ic_lr_f_food),
    FBus(R.drawable.ic_lr_f_bus),
    FCar(R.drawable.ic_lr_f_car),
    FHome(R.drawable.ic_lr_f_home),
    FBulb(R.drawable.ic_lr_f_bulb),
    FHealth(R.drawable.ic_lr_f_health),
    FShirt(R.drawable.ic_lr_f_shirt),
    FGift(R.drawable.ic_lr_f_gift),
    FPlane(R.drawable.ic_lr_f_plane),
    FStudy(R.drawable.ic_lr_f_study),
    FMovie(R.drawable.ic_lr_f_movie),
    FWifi(R.drawable.ic_lr_f_wifi),
    FPet(R.drawable.ic_lr_f_pet),
    FBaby(R.drawable.ic_lr_f_baby),
    FPiggy(R.drawable.ic_lr_f_piggy),
    FCard(R.drawable.ic_lr_f_card),
    FCash(R.drawable.ic_lr_f_cash),
    FBank(R.drawable.ic_lr_f_bank),
    FWork(R.drawable.ic_lr_f_work),
    FGrowth(R.drawable.ic_lr_f_growth),
    FReceipt(R.drawable.ic_lr_f_receipt),
    FTransfer(R.drawable.ic_lr_f_transfer),
    FFuel(R.drawable.ic_lr_f_fuel),
    FPill(R.drawable.ic_lr_f_pill),
    FBeauty(R.drawable.ic_lr_f_beauty),
    FFun(R.drawable.ic_lr_f_fun),
    FBag(R.drawable.ic_lr_f_bag),
    FCoinsHand(R.drawable.ic_lr_f_coins_hand),
    FPercent(R.drawable.ic_lr_f_percent),
    Backspace(R.drawable.ic_lr_backspace),
    Goal(R.drawable.ic_lr_goal),
    Split(R.drawable.ic_lr_split),
    MdHeading(R.drawable.ic_lr_md_heading),
    MdBold(R.drawable.ic_lr_md_bold),
    MdItalic(R.drawable.ic_lr_md_italic),
    MdStrike(R.drawable.ic_lr_md_strike),
    MdNumbered(R.drawable.ic_lr_md_numbered),
    MdChecklist(R.drawable.ic_lr_md_checklist),
    MdQuote(R.drawable.ic_lr_md_quote),
    MdCode(R.drawable.ic_lr_md_code),
    MdDivider(R.drawable.ic_lr_md_divider),
    MdLink(R.drawable.ic_lr_md_link),
    MdTag(R.drawable.ic_lr_md_tag),
    Preview(R.drawable.ic_lr_preview),
    Pin(R.drawable.ic_lr_pin),
    Unpin(R.drawable.ic_lr_unpin),
    Folder(R.drawable.ic_lr_folder),
    FolderNew(R.drawable.ic_lr_folder_new),
    NoteNew(R.drawable.ic_lr_note_new),
    Note(R.drawable.ic_lr_note),
    Move(R.drawable.ic_lr_move),
    Daily(R.drawable.ic_lr_daily),
    Refresh(R.drawable.ic_lr_refresh),
    ;

    /** Stable storage key (snake_case of the name), e.g. "stat_wil", "h_book". */
    val key: String = name.replace(Regex("([a-z])([A-Z])"), "$1_$2").lowercase()

    companion object {
        /** Icons a user can pick for a habit, in picker order. */
        val HabitChoices: List<LrIcon> = listOf(
            Habits, StatStr, StatInt, StatDis, StatWlt, StatWil, Hp, Xp, Star, HBook, HWrite, HWalk, HWater,
            HApple, HMoon, HBed, HSun, HMusic, HGame, HPhone, HCoffee, HWine, HCigarette, Notes, Tasks, Finance,
        )

        /** Icons for finance accounts, income sources and categories, in picker order. */
        val FinanceChoices: List<LrIcon> = listOf(
            FCart, FFood, FBag, FBus, FCar, FFuel, FHome, FBulb, FWifi, HPhone, FHealth, FPill, FBeauty, FShirt,
            FGift, FFun, FMovie, HGame, FPlane, FStudy, FPet, FBaby, HCoffee, HWine, FReceipt, FPercent,
            FWork, FGrowth, FCoinsHand, FPiggy, FCard, FCash, FBank, Finance, StatWlt, FTransfer, Star,
        )

        fun byKey(key: String?, fallback: LrIcon = Habits): LrIcon = entries.firstOrNull { it.key == key } ?: fallback

        fun forModule(m: LrModule): LrIcon = when (m) {
            LrModule.NOTES -> Notes
            LrModule.TASKS -> Tasks
            LrModule.HABITS -> Habits
            LrModule.FINANCE -> Finance
            LrModule.CRYPTO -> Crypto
            LrModule.STATS -> Stats
        }

        fun forStat(s: LrStat): LrIcon = when (s) {
            LrStat.STR -> StatStr
            LrStat.INT -> StatInt
            LrStat.DIS -> StatDis
            LrStat.WLT -> StatWlt
            LrStat.WIL -> StatWil
        }
    }
}

/** Every icon-only control must pass a [contentDescription]; decorative icons pass null. */
@Composable
fun LrIcon(
    icon: LrIcon,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LifeRpgTheme.colors.text,
    size: Dp = 24.dp,
) {
    Icon(painterResource(icon.res), contentDescription, modifier.size(size), tint = tint)
}
