package app.liferpg.feature.finance

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object FinanceRoute

/** Transaction history, optionally pre-filtered. */
@Serializable
data class FinanceHistoryRoute(val accountId: String? = null, val categoryId: String? = null)

@Serializable
data class FinanceAccountRoute(val id: String)

/** id == null → new account. */
@Serializable
data class FinanceAccountEditRoute(val id: String? = null)

@Serializable
data class FinanceCategoryRoute(val id: String)

/** id == null → new category of [kind] ("EXPENSE" | "INCOME"), optionally under [parentId]. */
@Serializable
data class FinanceCategoryEditRoute(val id: String? = null, val kind: String = "EXPENSE", val parentId: String? = null)

/** [month] = `yyyy-MM`, null = current month. */
@Serializable
data class FinanceOverviewRoute(val month: String? = null)

fun NavGraphBuilder.financeScreens(onBack: () -> Unit, navigate: (Any) -> Unit) {
    composable<FinanceRoute> { FinanceBoardScreen(onBack = onBack, navigate = navigate) }
    composable<FinanceHistoryRoute> { HistoryScreen(onBack = onBack, navigate = navigate) }
    composable<FinanceAccountRoute> { AccountDetailScreen(onBack = onBack, navigate = navigate) }
    composable<FinanceAccountEditRoute> { AccountEditScreen(onDone = onBack) }
    composable<FinanceCategoryRoute> { CategoryDetailScreen(onBack = onBack, navigate = navigate) }
    composable<FinanceCategoryEditRoute> { CategoryEditScreen(onDone = onBack) }
    composable<FinanceOverviewRoute> { OverviewScreen(onBack = onBack, navigate = navigate) }
}
