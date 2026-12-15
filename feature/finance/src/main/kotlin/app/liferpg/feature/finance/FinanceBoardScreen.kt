package app.liferpg.feature.finance

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.liferpg.core.data.finance.AccountDraft
import app.liferpg.core.data.finance.AccountType
import app.liferpg.core.data.finance.BudgetStatus
import app.liferpg.core.data.finance.CategoryDraft
import app.liferpg.core.data.finance.CategoryKind
import app.liferpg.core.data.finance.FinPeriod
import app.liferpg.core.design.component.LrCardColumn
import app.liferpg.core.design.component.LrFinanceAddToken
import app.liferpg.core.design.component.LrFinanceCircle
import app.liferpg.core.design.component.LrFinanceTokenWidth
import app.liferpg.core.design.component.LrIconButton
import app.liferpg.core.design.component.LrScaffold
import app.liferpg.core.design.component.LrSectionLabel
import app.liferpg.core.design.component.LrSecondaryButton
import app.liferpg.core.design.component.LrSegmentedControl
import app.liferpg.core.design.component.LrTertiaryButton
import app.liferpg.core.design.component.LrToast
import app.liferpg.core.design.component.LrToastKind
import app.liferpg.core.design.component.LrTokenState
import app.liferpg.core.design.icon.LrIcon
import app.liferpg.core.design.theme.LifeRpgTheme
import app.liferpg.core.design.theme.LrSpacing
import app.liferpg.core.design.theme.named
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Drag-and-drop state of the board (HANDOFF §8.12). Positions are in root coordinates.
 * The same holder drives the tap path: [select] a source, then tap a target.
 */
@Stable
class BoardDrag {
    var source by mutableStateOf<TokenRef?>(null)
        private set
    var dragging by mutableStateOf(false)
        private set
    var pointer by mutableStateOf(Offset.Zero)
        private set
    var hovered by mutableStateOf<TokenRef?>(null)
        private set
    val bounds = HashMap<TokenRef, Rect>()

    fun valid(src: TokenRef?, dst: TokenRef): Boolean = when (src?.kind) {
        TokenKind.ACCOUNT -> dst.kind == TokenKind.EXPENSE || (dst.kind == TokenKind.ACCOUNT && dst.id != src.id)
        TokenKind.INCOME -> dst.kind == TokenKind.ACCOUNT
        else -> false
    }

    fun canStart(ref: TokenRef): Boolean = ref.kind != TokenKind.EXPENSE

    fun stateOf(ref: TokenRef): LrTokenState {
        val s = source ?: return LrTokenState.Idle
        return when {
            ref == s -> LrTokenState.Source
            !valid(s, ref) -> LrTokenState.Dimmed
            ref == hovered -> LrTokenState.Hovered
            else -> LrTokenState.Target
        }
    }

    fun start(ref: TokenRef, at: Offset) { source = ref; dragging = true; pointer = at; hovered = null }
    fun move(delta: Offset) { pointer += delta; rehit() }
    fun rehit() { hovered = hit() }
    fun select(ref: TokenRef) { source = ref; dragging = false; hovered = null }
    fun clear() { source = null; dragging = false; hovered = null }

    private fun hit(): TokenRef? {
        val s = source ?: return null
        return bounds.entries.firstOrNull { (ref, r) -> valid(s, ref) && r.inflate(10f).contains(pointer) }?.key
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FinanceBoardScreen(onBack: () -> Unit, navigate: (Any) -> Unit, viewModel: FinanceBoardViewModel = hiltViewModel()) {
    val state by viewModel.board.collectAsStateWithLifecycle()
    val sheet by viewModel.sheet.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val defaults = defaultDrafts()
    LaunchedEffect(Unit) { viewModel.seed(defaults.first, defaults.second) }

    val drag = remember { BoardDrag() }
    val scroll = rememberScrollState()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val motion = LifeRpgTheme.motion
    var origin by remember { mutableStateOf(Offset.Zero) }
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val ghost = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var settling by remember { mutableStateOf(false) }

    fun finishDrop() {
        val src = drag.source
        val dst = drag.hovered
        if (src == null || dst == null) { drag.clear(); return }
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        val target = drag.bounds[dst]?.center ?: drag.pointer
        scope.launch {
            ghost.snapTo(drag.pointer)
            settling = true
            ghost.animateTo(target, tween(if (motion.reduced) 0 else motion.durEmphasis, easing = motion.emphasized))
            settling = false
            drag.clear()
            viewModel.open(src, dst)
        }
    }

    // Auto-scroll while a token is dragged near the top or bottom edge.
    LaunchedEffect(drag.dragging) {
        if (!drag.dragging) return@LaunchedEffect
        val edge = with(density) { 72.dp.toPx() }
        val step = with(density) { 10.dp.toPx() }
        while (drag.dragging) {
            val y = drag.pointer.y
            val delta = when {
                y > viewport.bottom - edge -> step
                y < viewport.top + edge -> -step
                else -> 0f
            }
            if (delta != 0f && scroll.dispatchRawDelta(delta) != 0f) drag.rehit()
            withFrameNanos { }
        }
    }

    LrScaffold(
        title = stringResource(R.string.fin_title),
        onBack = onBack,
        actions = {
            LrIconButton(LrIcon.Stats, stringResource(R.string.fin_overview), { navigate(FinanceOverviewRoute()) })
            LrIconButton(LrIcon.ListIcon, stringResource(R.string.fin_history), { navigate(FinanceHistoryRoute()) })
        },
    ) { pad ->
        val s = state ?: return@LrScaffold
        Box(
            Modifier.fillMaxSize().padding(pad)
                .onGloballyPositioned { origin = it.positionInRoot(); viewport = it.boundsInRoot() },
        ) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll, enabled = !drag.dragging).padding(bottom = 120.dp),
                verticalArrangement = Arrangement.spacedBy(LrSpacing.s16),
            ) {
                Summary(s, viewModel::setPeriod)
                Text(
                    stringResource(if (drag.source != null && !drag.dragging) R.string.fin_hint_pick_target else R.string.fin_hint_drag),
                    style = LifeRpgTheme.type.bodySmall, color = LifeRpgTheme.colors.textMuted,
                )
                TokenGroup(stringResource(R.string.fin_accounts), s.accounts, drag, viewModel, navigate, scroll, haptic,
                    add = stringResource(R.string.fin_add_account) to { navigate(FinanceAccountEditRoute()) }, onDrop = ::finishDrop)
                TokenGroup(stringResource(R.string.fin_incomes), s.incomes, drag, viewModel, navigate, scroll, haptic,
                    add = stringResource(R.string.fin_add_income) to { navigate(FinanceCategoryEditRoute(kind = CategoryKind.INCOME.name)) }, onDrop = ::finishDrop)
                TokenGroup(stringResource(R.string.fin_expenses), s.expenses, drag, viewModel, navigate, scroll, haptic,
                    add = stringResource(R.string.fin_add_category) to { navigate(FinanceCategoryEditRoute(kind = CategoryKind.EXPENSE.name)) }, onDrop = ::finishDrop)
            }

            // Drag ghost (lift + glow), follows the finger, settles onto the target on drop.
            val src = drag.source
            if (src != null && (drag.dragging || settling)) {
                val token = (s.accounts + s.incomes + s.expenses).firstOrNull { it.ref == src }
                if (token != null) {
                    val half = with(density) { Offset(LrFinanceTokenWidth.toPx() / 2f, 38.dp.toPx()) }
                    val p = (if (settling) ghost.value else drag.pointer) - origin - half
                    TokenView(token, LrTokenState.Source, Modifier.offset { IntOffset(p.x.roundToInt(), p.y.roundToInt()) })
                }
            }

            // Tap path banner.
            if (src != null && !drag.dragging && !settling) {
                val name = (s.accounts + s.incomes).firstOrNull { it.ref == src }?.name.orEmpty()
                LrCardColumn(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = LrSpacing.s16), spacing = LrSpacing.s8) {
                    Text(
                        stringResource(if (src.kind == TokenKind.ACCOUNT) R.string.fin_pick_from_account else R.string.fin_pick_from_income, name),
                        style = LifeRpgTheme.type.body, color = LifeRpgTheme.colors.text,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
                        LrSecondaryButton(stringResource(R.string.fin_details), {
                            drag.clear()
                            navigate(if (src.kind == TokenKind.ACCOUNT) FinanceAccountRoute(src.id) else FinanceCategoryRoute(src.id))
                        })
                        LrTertiaryButton(stringResource(app.liferpg.core.design.R.string.common_cancel), { drag.clear() })
                    }
                }
            }

            deleted?.let {
                LaunchedEffect(it) { delay(UNDO_WINDOW_MS); viewModel.clearDeleted() }
                LrToast(
                    stringResource(R.string.fin_deleted), LrToastKind.Info,
                    Modifier.align(Alignment.BottomCenter).padding(bottom = LrSpacing.s16),
                    actionLabel = stringResource(R.string.fin_undo), onAction = viewModel::undoDelete,
                )
            }
        }
    }
    sheet?.let { req -> TransactionSheet(req, onDismiss = viewModel::closeSheet, onDeleted = viewModel::onDeleted) }
}

@Composable
private fun Summary(s: BoardState, onPeriod: (FinPeriod) -> Unit) {
    val c = LifeRpgTheme.colors
    val t = LifeRpgTheme.type
    val money = rememberMoney()
    LrCardColumn(spacing = LrSpacing.s8) {
        Text(stringResource(R.string.fin_total), style = t.label, color = c.textMuted)
        Text(money.of(s.totalMinor, s.base), style = t.counterXl.copy(fontSize = t.counter.fontSize * 1.4f), color = c.text, maxLines = 1)
        LrSegmentedControl(
            listOf(FinPeriod.DAY to stringResource(R.string.fin_period_day), FinPeriod.WEEK to stringResource(R.string.fin_period_week), FinPeriod.MONTH to stringResource(R.string.fin_period_month)),
            s.period, onPeriod,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(stringResource(R.string.fin_earned), style = t.bodySmall, color = c.textMuted)
                Text(money.signed(s.periodIncomeMinor, s.base), style = t.counterSmall, color = c.success)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.fin_spent), style = t.bodySmall, color = c.textMuted)
                Text(money.signed(-s.periodExpenseMinor, s.base), style = t.counterSmall, color = c.text)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TokenGroup(
    title: String,
    tokens: List<BoardToken>,
    drag: BoardDrag,
    vm: FinanceBoardViewModel,
    navigate: (Any) -> Unit,
    scroll: ScrollState,
    haptic: androidx.compose.ui.hapticfeedback.HapticFeedback,
    add: Pair<String, () -> Unit>,
    onDrop: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(LrSpacing.s8)) {
        LrSectionLabel(title)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(LrSpacing.s8),
            verticalArrangement = Arrangement.spacedBy(LrSpacing.s12),
        ) {
            tokens.forEach { token ->
                val ref = token.ref
                val gestures = Modifier
                    .onGloballyPositioned { drag.bounds[ref] = it.boundsInRoot() }
                    .then(
                        if (drag.canStart(ref)) Modifier.pointerInput(ref) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { off ->
                                    val r = drag.bounds[ref] ?: return@detectDragGesturesAfterLongPress
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    drag.start(ref, r.topLeft + off)
                                },
                                onDrag = { change, amount -> change.consume(); drag.move(amount) },
                                onDragEnd = onDrop,
                                onDragCancel = { drag.clear() },
                            )
                        } else Modifier,
                    )
                TokenView(
                    token, drag.stateOf(ref), circleModifier = gestures,
                    onClick = {
                        val src = drag.source
                        when {
                            src != null && drag.valid(src, ref) -> { haptic.performHapticFeedback(HapticFeedbackType.Confirm); drag.clear(); vm.open(src, ref) }
                            src == ref -> drag.clear()
                            src == null && drag.canStart(ref) -> { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); drag.select(ref) }
                            src == null -> navigate(FinanceCategoryRoute(ref.id))
                            else -> drag.clear()
                        }
                    },
                )
            }
            if (drag.source == null) LrFinanceAddToken(add.first, add.second)
        }
    }
}

@Composable
private fun TokenView(
    token: BoardToken,
    state: LrTokenState,
    modifier: Modifier = Modifier,
    circleModifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val c = LifeRpgTheme.colors
    val money = rememberMoney()
    val b = token.budget
    val amountText = when (token.ref.kind) {
        TokenKind.ACCOUNT -> money.of(token.amountMinor, token.currency)
        TokenKind.INCOME -> if (token.amountMinor == 0L) money.of(0, token.currency) else money.signed(token.amountMinor, token.currency)
        TokenKind.EXPENSE -> money.of(token.amountMinor, token.currency)
    }
    val amountColor = when (token.ref.kind) {
        TokenKind.ACCOUNT -> c.text
        TokenKind.INCOME -> c.success
        TokenKind.EXPENSE -> c.text
    }
    val ring = when (token.ref.kind) {
        TokenKind.ACCOUNT -> 1f to c.named(token.color)
        TokenKind.INCOME -> 1f to c.success
        TokenKind.EXPENSE -> (b?.fraction ?: 0f) to c.forBudget(b)
    }
    val desc = buildString {
        append(token.name).append(", ").append(amountText)
        if (b != null) {
            append(", ")
            append(stringResource(if (b.status == BudgetStatus.OVER) R.string.fin_budget_over_a11y else R.string.fin_budget_a11y, b.percent))
        }
    }
    LrFinanceCircle(
        icon = LrIcon.byKey(token.icon, LrIcon.Finance),
        iconTint = c.named(token.color),
        name = token.name,
        amount = amountText,
        amountColor = amountColor,
        ringProgress = ring.first,
        ringColor = ring.second,
        state = state,
        contentDescription = desc,
        modifier = modifier,
        circleModifier = circleModifier,
        onClick = onClick,
        onClickLabel = stringResource(
            when {
                token.ref.kind == TokenKind.EXPENSE && state == LrTokenState.Idle -> R.string.fin_open
                state == LrTokenState.Target || state == LrTokenState.Hovered -> R.string.fin_choose_target
                else -> R.string.fin_choose_source
            },
        ),
    )
}

/** Localised starter set (created once, then fully editable). */
@Composable
private fun defaultDrafts(): Pair<List<AccountDraft>, List<CategoryDraft>> {
    val base = "UAH"
    val accounts = listOf(
        AccountDraft(null, stringResource(R.string.fin_def_cash), AccountType.CASH, base, 0, LrIcon.FCash.key, "gold"),
        AccountDraft(null, stringResource(R.string.fin_def_card), AccountType.CARD, base, 0, LrIcon.FCard.key, "secondary"),
    )
    fun inc(name: String, icon: LrIcon, color: String) = CategoryDraft(null, name, CategoryKind.INCOME, null, icon.key, color)
    fun exp(name: String, icon: LrIcon, color: String) = CategoryDraft(null, name, CategoryKind.EXPENSE, null, icon.key, color)
    val cats = listOf(
        inc(stringResource(R.string.fin_def_salary), LrIcon.FWork, "success"),
        inc(stringResource(R.string.fin_def_side), LrIcon.FCoinsHand, "gold"),
        inc(stringResource(R.string.fin_def_gifts_in), LrIcon.FGift, "accent"),
        exp(stringResource(R.string.fin_def_groceries), LrIcon.FCart, "primary"),
        exp(stringResource(R.string.fin_def_cafe), LrIcon.FFood, "accent"),
        exp(stringResource(R.string.fin_def_transport), LrIcon.FBus, "secondary"),
        exp(stringResource(R.string.fin_def_home), LrIcon.FHome, "violet"),
        exp(stringResource(R.string.fin_def_utilities), LrIcon.FBulb, "gold"),
        exp(stringResource(R.string.fin_def_health), LrIcon.FHealth, "success"),
        exp(stringResource(R.string.fin_def_clothes), LrIcon.FShirt, "violet"),
        exp(stringResource(R.string.fin_def_fun), LrIcon.FFun, "accent"),
        exp(stringResource(R.string.fin_def_subscriptions), LrIcon.FWifi, "secondary"),
        exp(stringResource(R.string.fin_def_gifts_out), LrIcon.FGift, "primary"),
        exp(stringResource(R.string.fin_def_education), LrIcon.FStudy, "gold"),
        exp(stringResource(R.string.fin_def_other), LrIcon.FReceipt, "secondary"),
    )
    return accounts to cats
}
