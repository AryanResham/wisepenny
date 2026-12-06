package com.aryan.expensetracker.core.nav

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
import com.aryan.expensetracker.feature.chat.ChatScreen
import com.aryan.expensetracker.feature.onboarding.OnboardingScreen
import com.aryan.expensetracker.feature.onboarding.hasRequiredPermissions
import com.aryan.expensetracker.feature.transactions.TransactionDetailScreen
import com.aryan.expensetracker.feature.transactions.TransactionsScreen

object Routes {
    const val TRANSACTIONS: String = "transactions"
    const val CHAT: String = "chat"
    const val ONBOARDING: String = "onboarding"
    const val ARG_TRANSACTION_ID: String = "id"
    const val TRANSACTION_DETAIL: String = "transaction/{$ARG_TRANSACTION_ID}"

    fun transactionDetail(id: Long): String = "transaction/$id"
}

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    // onboarding only opens while a required permission is missing; after that it is never the entry point
    val context = LocalContext.current
    val startRoute = remember { if (hasRequiredPermissions(context)) Routes.TRANSACTIONS else Routes.ONBOARDING }
    // the first frame has no back stack entry yet, so the start route stands in for it
    val currentRoute = backStackEntry?.destination?.route ?: startRoute

    Scaffold(
        bottomBar = {
            // no tabs during onboarding (they would skip the permission grant) or on a transaction, which has its own bar
            if (currentRoute != Routes.ONBOARDING && currentRoute != Routes.TRANSACTION_DETAIL) {
                AppBottomBar(currentRoute) { route -> navigateToTab(navController, route) }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startRoute,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            composable(Routes.TRANSACTIONS) {
                TransactionsScreen(onOpenTransaction = { id -> openTransaction(navController, id) })
            }
            composable(Routes.CHAT) {
                ChatScreen(onOpenTransaction = { id -> openTransaction(navController, id) })
            }
            composable(
                route = Routes.TRANSACTION_DETAIL,
                arguments = listOf(navArgument(Routes.ARG_TRANSACTION_ID) { type = NavType.LongType }),
            ) { entry ->
                val id = entry.arguments?.getLong(Routes.ARG_TRANSACTION_ID) ?: return@composable
                TransactionDetailScreen(id, onBack = { navController.popBackStack() })
            }
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onDone = { finishOnboarding(navController) })
            }
        }
    }
}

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
