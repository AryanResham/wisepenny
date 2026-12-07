package com.aryan.expensetracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.nav.AppNavHost
import com.aryan.expensetracker.core.prefs.isDarkMode
import com.aryan.expensetracker.core.ui.theme.DesignTokens
import com.aryan.expensetracker.core.ui.theme.ExpenseTrackerTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as ExpenseTrackerApp).container
        // edge-to-edge before the first frame, or the insets jump once compose applies it
        applySystemBars(isDarkMode(container.themeSetting.mode.value))

        // the theme follows the stored mode; bar icons re-apply on every flip, as auto() would follow the phone instead
        setContent {
            val mode by container.themeSetting.mode.collectAsState()
            val isDark = isDarkMode(mode)
            DisposableEffect(isDark) {
                applySystemBars(isDark)
                onDispose {}
            }
            ExpenseTrackerTheme(isDark) { AppNavHost() }
        }
    }

    private fun applySystemBars(isDark: Boolean) {
        val scrim = DesignTokens.SYSTEM_BAR_SCRIM
        val style = if (isDark) SystemBarStyle.dark(scrim) else SystemBarStyle.light(scrim, scrim)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
    }
}
