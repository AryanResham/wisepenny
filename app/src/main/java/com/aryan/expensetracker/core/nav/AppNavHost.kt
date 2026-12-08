package com.aryan.expensetracker.core.nav

import android.os.SystemClock
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.aryan.expensetracker.feature.balances.BalancesScreen
import com.aryan.expensetracker.feature.balances.monthFromArg
import com.aryan.expensetracker.feature.chat.ChatMenuItem
import com.aryan.expensetracker.feature.chat.ChatScreen
import com.aryan.expensetracker.feature.onboarding.OnboardingScreen
import com.aryan.expensetracker.feature.onboarding.hasRequiredPermissions
import com.aryan.expensetracker.feature.recurring.RecurringScreen
import com.aryan.expensetracker.feature.settings.BanksScreen
import com.aryan.expensetracker.feature.settings.SettingsScreen
import com.aryan.expensetracker.feature.tags.TagSummaryScreen
import com.aryan.expensetracker.feature.transactions.TransactionDetailScreen
import com.aryan.expensetracker.feature.transactions.TransactionsScreen
import java.time.YearMonth

object Routes {
    const val TRANSACTIONS: String = "transactions"
    const val CHAT: String = "chat"
    const val ONBOARDING: String = "onboarding"
    const val ARG_TRANSACTION_ID: String = "id"
    const val TRANSACTION_DETAIL: String = "transaction/{$ARG_TRANSACTION_ID}"

    const val TAG_SUMMARY: String = "tag-summary"
    const val RECURRING: String = "recurring"

    const val SETTINGS: String = "settings"
    const val BANKS: String = "settings/banks"

    const val ARG_MONTH: String = "month"
    const val BALANCES: String = "balances/{$ARG_MONTH}"

    fun transactionDetail(id: Long): String = "transaction/$id"

    fun balances(month: YearMonth): String = "balances/$month"
}

private const val TAG_SUMMARY_LABEL: String = "Tag summary"
private const val RECURRING_LABEL: String = "Recurring charges"

private const val SCREEN_FADE_MS: Int = 180
// a little past the fade, so a tab switch never starts while the last one is still fading
private const val TAB_TAP_GAP_MS: Long = SCREEN_FADE_MS + 70L

// drops tab taps that land mid-fade; switching again mid-fade crashed on a destroyed screen's view model
private class TabTapGate {
    private var lastAt: Long = 0L

    fun allow(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastAt < TAB_TAP_GAP_MS) return false
        lastAt = now
        return true
    }
}

// screens pushed over a tab carry their own back arrow, so no tabs show under them
private val ROUTES_WITHOUT_TABS: Set<String> = setOf(
    Routes.ONBOARDING, Routes.TRANSACTION_DETAIL, Routes.TAG_SUMMARY, Routes.RECURRING, Routes.BALANCES, Routes.BANKS,
)

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    // onboarding only opens while a required permission is missing; after that it is never the entry point
    val context = LocalContext.current
    val startRoute = remember { if (hasRequiredPermissions(context)) Routes.TRANSACTIONS else Routes.ONBOARDING }
    // the first frame has no back stack entry yet, so the start route stands in for it
    val currentRoute = backStackEntry?.destination?.route ?: startRoute
    val tabGate = remember { TabTapGate() }

    Scaffold(
        bottomBar = {
            // no tabs during onboarding (they would skip the permission grant) or on a transaction, which has its own bar
            if (currentRoute !in ROUTES_WITHOUT_TABS) {
                AppBottomBar(currentRoute) { route -> if (tabGate.allow()) navigateToTab(navController, route) }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startRoute,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            // short crossfade; tab taps during it are dropped by tabGate below
            enterTransition = { fadeIn(tween(SCREEN_FADE_MS)) },
            exitTransition = { fadeOut(tween(SCREEN_FADE_MS)) },
            popEnterTransition = { fadeIn(tween(SCREEN_FADE_MS)) },
            popExitTransition = { fadeOut(tween(SCREEN_FADE_MS)) },
        ) {
            composable(Routes.TRANSACTIONS) {
                TransactionsScreen(
                    onOpenTransaction = { id -> openTransaction(navController, id) },
                    onOpenBalances = { month -> navController.navigate(Routes.balances(month)) { launchSingleTop = true } },
                )
            }
            composable(Routes.CHAT) {
                val menuItems = remember(navController) { chatMenuItems(navController) }
                ChatScreen(onOpenTransaction = { id -> openTransaction(navController, id) }, menuItems = menuItems)
            }
            composable(Routes.TAG_SUMMARY) {
                TagSummaryScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTransaction = { id -> openTransaction(navController, id) },
                    onOpenLog = { navigateToTab(navController, Routes.TRANSACTIONS) },
                )
            }
            composable(Routes.RECURRING) { RecurringScreen(onBack = { navController.popBackStack() }) }
            composable(Routes.SETTINGS) {
                SettingsScreen(onOpenBanks = { navController.navigate(Routes.BANKS) { launchSingleTop = true } })
            }
            composable(Routes.BANKS) { BanksScreen(onBack = { navController.popBackStack() }) }
            composable(
                route = Routes.TRANSACTION_DETAIL,
                arguments = listOf(navArgument(Routes.ARG_TRANSACTION_ID) { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong(Routes.ARG_TRANSACTION_ID) ?: return@composable
                TransactionDetailScreen(id, onBack = { navController.popBackStack() })
            }
            composable(
                route = Routes.BALANCES,
                arguments = listOf(navArgument(Routes.ARG_MONTH) { type = NavType.StringType }),
            ) { entry ->
                val month = monthFromArg(entry.arguments?.getString(Routes.ARG_MONTH), YearMonth.now())
                BalancesScreen(month, onBack = { navController.popBackStack() })
            }
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onDone = { finishOnboarding(navController) })
            }
        }
    }
}

// the chat header's three-dots items; a screen reachable from chat is one line here
private fun chatMenuItems(navController: NavController): List<ChatMenuItem> = listOf(
    ChatMenuItem(TAG_SUMMARY_LABEL) { navController.navigate(Routes.TAG_SUMMARY) { launchSingleTop = true } },
    ChatMenuItem(RECURRING_LABEL) { navController.navigate(Routes.RECURRING) { launchSingleTop = true } },
)

// drops onboarding off the stack, so back from Transactions leaves the app instead of reopening it
private fun finishOnboarding(navController: NavController) {
    navController.navigate(Routes.TRANSACTIONS) {
        popUpTo(Routes.ONBOARDING) { inclusive = true }
    }
}

// single top, so a double tap on one row cannot stack two detail screens
private fun openTransaction(navController: NavController, id: Long) {
    navController.navigate(Routes.transactionDetail(id)) { launchSingleTop = true }
}

// tabs swap rather than stack, so the back stack never grows while tapping around
private fun navigateToTab(navController: NavController, route: String) {
    if (navController.currentDestination?.route == route) return
    navController.navigate(route) {
        popUpTo(Routes.TRANSACTIONS) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
