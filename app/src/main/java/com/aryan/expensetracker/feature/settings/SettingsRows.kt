package com.aryan.expensetracker.feature.settings

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

// a row's text: the title, an optional sub-line, and a title colour other than the default (the red delete row)
data class RowLabel(val title: String, val subtitle: String? = null, val titleColor: Color? = null)

// the knob's slide: track 56 minus 2 x 3 padding minus the 26 knob
private val THEME_KNOB_TRAVEL = 24.dp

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
    val tappable = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    RowShell(label, tappable, trailing)
}

// the shared layout; action carries the row's click or toggle semantics
@Composable
private fun RowShell(label: RowLabel, action: Modifier, trailing: @Composable RowScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).then(action).padding(horizontal = 16.dp, vertical = 8.dp),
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

// a day/night switch: knob left with a sun is Light, knob right with a moon is Dark; the whole row toggles
@Composable
fun ThemeRow(isDark: Boolean, onToggle: (Boolean) -> Unit) {
    val action = Modifier
        .toggleable(value = isDark, role = Role.Switch, onValueChange = onToggle)
        .semantics { contentDescription = "Dark mode" }
    RowShell(RowLabel("Theme", if (isDark) "Dark" else "Light"), action) { ThemeSwitch(isDark) }
}

// the track takes the text colour and the knob the surface, so the pair inverts with the theme it picks
@Composable
private fun ThemeSwitch(isDark: Boolean) {
    val colors = MaterialTheme.colorScheme
    val knobOffset by animateDpAsState(
        targetValue = if (isDark) THEME_KNOB_TRAVEL else 0.dp,
        animationSpec = tween(AppConfig.THEME_TOGGLE_ANIM_MILLIS),
        label = "themeKnob",
    )
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 32.dp)
            .clip(CircleShape)
            .background(colors.onSurface)
            .padding(3.dp),
    ) {
        Box(
            modifier = Modifier.offset(x = knobOffset).size(26.dp).clip(CircleShape).background(colors.surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isDark) LineIcons.Moon else LineIcons.Sun,
                contentDescription = null,
                tint = LocalExtraColors.current.greenText,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
