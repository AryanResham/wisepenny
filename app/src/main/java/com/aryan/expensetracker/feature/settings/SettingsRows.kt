package com.aryan.expensetracker.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

// a row's text: the title, an optional sub-line, and a title colour other than the default (the red delete row)
data class RowLabel(val title: String, val subtitle: String? = null, val titleColor: Color? = null)

private data class ThemeOption(val mode: String, val label: String)

private val THEME_OPTIONS = listOf(
    ThemeOption(AppConfig.THEME_SYSTEM, "System"),
    ThemeOption(AppConfig.THEME_LIGHT, "Light"),
    ThemeOption(AppConfig.THEME_DARK, "Dark"),
)

@Composable
fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 8.dp),
    )
}

// a surface card with a hairline border; rows inside are separated by SettingsDivider
@Composable
fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, shape),
        content = content,
    )
}

@Composable
fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 1.dp,
        color = LocalExtraColors.current.divider,
    )
}

// one 56dp row: title and sub-line on the left, whatever the caller puts on the right; tappable only with onClick
@Composable
fun SettingsRow(label: RowLabel, onClick: (() -> Unit)?, trailing: @Composable RowScope.() -> Unit = {}) {
    val colors = MaterialTheme.colorScheme
    val tappable = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).then(tappable).padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label.title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = label.titleColor ?: colors.onSurface,
            )
            val subtitle = label.subtitle
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
        }
        trailing()
    }
}

@Composable
fun ChevronRow(label: RowLabel, onClick: () -> Unit) {
    SettingsRow(label, onClick) {
        Icon(
            LineIcons.ChevronRight,
            contentDescription = null,
            tint = LocalExtraColors.current.accentLine,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
fun SwitchRow(label: RowLabel, isOn: Boolean, onToggle: (Boolean) -> Unit) {
    SettingsRow(label, onClick = { onToggle(!isOn) }) { SettingsSwitch(isOn, onToggle) }
}

// the same colours as the balances reminder switch
@Composable
private fun SettingsSwitch(isOn: Boolean, onToggle: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val extra = LocalExtraColors.current
    Switch(
        checked = isOn,
        onCheckedChange = onToggle,
        colors = SwitchDefaults.colors(
            checkedTrackColor = colors.primary,
            checkedThumbColor = extra.toggleKnob,
            checkedBorderColor = colors.primary,
            uncheckedTrackColor = extra.trackOff,
            uncheckedThumbColor = extra.toggleKnob,
            uncheckedBorderColor = extra.trackOff,
        ),
    )
}

// "Theme" with System / Light / Dark; the track and the picked segment copy the tag summary's mode toggle
@Composable
fun ThemeRow(mode: String, onPick: (String) -> Unit) {
    SettingsRow(RowLabel("Theme"), onClick = null) {
        Row(
            modifier = Modifier
                .weight(1.6f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (option in THEME_OPTIONS) ThemeSegment(option, option.mode == mode, onPick)
        }
    }
}

@Composable
private fun RowScope.ThemeSegment(option: ThemeOption, isSelected: Boolean, onPick: (String) -> Unit) {
    val extra = LocalExtraColors.current
    val shape = RoundedCornerShape(10.dp)
    val base = Modifier.weight(1f).heightIn(min = 36.dp)
    val surfaced = if (isSelected) base.shadow(1.dp, shape).background(extra.selectedSegment, shape) else base
    Box(
        modifier = surfaced.clip(shape).selectable(selected = isSelected, role = Role.Tab) { onPick(option.mode) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = option.label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isSelected) MaterialTheme.colorScheme.onSurface else extra.greenText,
        )
    }
}
