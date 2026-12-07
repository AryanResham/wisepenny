package com.aryan.expensetracker.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.HeaderText
import com.aryan.expensetracker.feature.common.PageHeader
import com.aryan.expensetracker.feature.common.TopFade
import com.aryan.expensetracker.feature.onboarding.hasRequiredPermissions

private const val TAG = "SettingsScreen"
private const val REREAD_SUBTITLE = "Picks up messages missed earlier. Nothing is duplicated."

private enum class SettingsDialog { NAME, KEY, REREAD, DELETE }

@Composable
fun SettingsScreen(onOpenBanks: () -> Unit) {
    val context = LocalContext.current
    val container = (context.applicationContext as ExpenseTrackerApp).container
    val viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(container, context.applicationContext))
    val state by viewModel.state.collectAsState()
    var openDialog by remember { mutableStateOf<SettingsDialog?>(null) }

    // permission can be revoked in system settings while we are away, so it is re-checked on every resume
    LifecycleResumeEffect(Unit) {
        viewModel.refresh(hasRequiredPermissions(context))
        onPauseOrDispose {}
    }

    // the header stays put; the cards scroll under its fade
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PageHeader(HeaderText("Settings", "Preferences and data"))
        Box(modifier = Modifier.weight(1f)) {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 12.dp, bottom = 20.dp)) {
                ProfileCard(state.name) { openDialog = SettingsDialog.NAME }
                SectionLabel("Appearance")
                SettingsCard { ThemeRow(state.isDarkMode, viewModel::setDarkMode) }
                CaptureSection(state, viewModel::setCaptureOn, onOpenBanks)
                AiSection(state, onEditKey = { openDialog = SettingsDialog.KEY }, onToggleShown = viewModel::toggleKeyShown)
                DataSection(state, onReRead = { openDialog = SettingsDialog.REREAD }, onDelete = { openDialog = SettingsDialog.DELETE })
                val notice = state.notice
                if (notice != null) Footnote(notice, MaterialTheme.typography.bodySmall)
            }
            TopFade()
        }
    }

    SettingsDialogs(openDialog, viewModel) { openDialog = null }
}

@Composable
private fun CaptureSection(state: SettingsUiState, onCaptureChange: (Boolean) -> Unit, onOpenBanks: () -> Unit) {
    val context = LocalContext.current
    val line = CaptureLine(state.hasSmsPermission, state.isCaptureOn, detectedBanksOf(state.bankCounts))
    val captureLabel = RowLabel("Read bank SMS", captureSubtitleOf(line))
    val enabledIds = AppConfig.BANKS.map { it.id }.filter { it !in state.disabledBankIds }
    SectionLabel("Capture")
    SettingsCard {
        // without permission a switch would lie; the row sends the user to the app's system page instead
        if (state.hasSmsPermission) {
            SwitchRow(captureLabel, state.isCaptureOn, onCaptureChange)
        } else {
            ChevronRow(captureLabel) { openAppSettings(context) }
        }
        SettingsDivider()
        ChevronRow(RowLabel("Banks tracked", bankNamesOf(enabledIds)), onOpenBanks)
    }
}

@Composable
private fun AiSection(state: SettingsUiState, onEditKey: () -> Unit, onToggleShown: () -> Unit) {
    SectionLabel("AI")
    SettingsCard {
        SettingsRow(RowLabel("API key", keySubtitleOf(state)), onEditKey) {
            if (state.savedKey.isNotBlank()) {
                TextButton(onClick = onToggleShown) {
                    Text(if (state.isKeyShown) "Hide" else "Show", color = LocalExtraColors.current.greenText)
                }
            }
        }
    }
    Footnote("Used to read your chat notes. Stored on this device only.")
}

@Composable
private fun DataSection(state: SettingsUiState, onReRead: () -> Unit, onDelete: () -> Unit) {
    // hidden, not stubbed: with capture off or no permission the re-read worker would do nothing
    val canReRead = state.isCaptureOn && state.hasSmsPermission
    SectionLabel("Data")
    SettingsCard {
        if (canReRead) {
            SettingsRow(RowLabel("Re-read SMS inbox", REREAD_SUBTITLE), onReRead)
            SettingsDivider()
        }
        SettingsRow(RowLabel("Delete all data", titleColor = LocalExtraColors.current.danger), onDelete)
    }
}

@Composable
private fun SettingsDialogs(open: SettingsDialog?, viewModel: SettingsViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsState()
    when (open) {
        SettingsDialog.NAME -> NameDialog(state.name, onSave = { viewModel.rename(it); onClose() }, onCancel = onClose)
        SettingsDialog.KEY -> {
            val onRemove = if (state.savedKey.isBlank()) null else ({ viewModel.saveKey(""); onClose() })
            ApiKeyDialog(KeyDialogActions(onSave = { viewModel.saveKey(it); onClose() }, onRemove, onCancel = onClose))
        }
        SettingsDialog.REREAD -> ReReadDialog(onConfirm = { viewModel.reReadInbox(); onClose() }, onCancel = onClose)
        SettingsDialog.DELETE -> DeleteAllDialog(onConfirm = { viewModel.deleteAll(); onClose() }, onCancel = onClose)
        null -> Unit
    }
}

// a saved key wins and is masked unless shown; without one, say whether the build carries a key
private fun keySubtitleOf(state: SettingsUiState): String {
    if (state.savedKey.isNotBlank()) return if (state.isKeyShown) state.savedKey else maskedKeyOf(state.savedKey)
    return if (state.hasBuiltInKey) "Built-in key" else "Not set"
}

// a small grey line under a card; the notice uses bodySmall, the hints labelSmall
@Composable
private fun Footnote(text: String, style: TextStyle = MaterialTheme.typography.labelSmall) {
    Spacer(Modifier.height(8.dp))
    Text(
        text,
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}

// the app's own page in system settings, where SMS can be allowed again
private fun openAppSettings(context: Context) {
    try {
        val packageUri = Uri.fromParts("package", context.packageName, null)
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri)
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (error: Exception) {
        Log.e(TAG, "could not open app settings: ${error.javaClass.simpleName}")
    }
}
