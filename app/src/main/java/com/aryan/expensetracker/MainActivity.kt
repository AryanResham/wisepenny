package com.aryan.expensetracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.aryan.expensetracker.core.nav.AppNavHost
import com.aryan.expensetracker.core.ui.theme.DesignTokens
import com.aryan.expensetracker.core.ui.theme.ExpenseTrackerTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // the palette is light-only, so the bar icons are forced dark instead of following the system setting
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(DesignTokens.SYSTEM_BAR_SCRIM, DesignTokens.SYSTEM_BAR_SCRIM),
            navigationBarStyle = SystemBarStyle.light(DesignTokens.SYSTEM_BAR_SCRIM, DesignTokens.SYSTEM_BAR_SCRIM),
        )
        setContent {
            ExpenseTrackerTheme {
                AppNavHost()
            }
        }
    }
}
