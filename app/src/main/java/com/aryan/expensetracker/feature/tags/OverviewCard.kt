package com.aryan.expensetracker.feature.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.tabularStyle

// markup lines 43-60: the green card; the untagged line is hidden when there is nothing untagged
@Composable
fun OverviewCard(summary: TagSummary, mode: TagMode, onTagThem: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val percent = taggedSharePercent(summary)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LocalExtraColors.current.heroFill)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(overviewLabel(mode), style = typography.bodySmall, color = LocalExtraColors.current.onHeroSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = formatModeAmount(summary.taggedPaise, mode),
                style = tabularStyle(typography.displaySmall.copy(fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-0.64).sp)),
                color = LocalExtraColors.current.onHero,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = entryCountLabel(summary.taggedCount),
                style = typography.bodySmall,
                color = LocalExtraColors.current.onHeroSecondary,
                modifier = Modifier.alignByBaseline(),
            )
        }
        val track = LocalExtraColors.current.overlay.copy(alpha = AppConfig.OVERVIEW_BAR_TRACK_ALPHA)
        ShareBar(
            percent = percent,
            style = BarStyle(8.dp, track, LocalExtraColors.current.onHeroSecondary),
            modifier = Modifier.semantics { contentDescription = taggedBarDescription(percent, mode) },
        )
        if (summary.untaggedCount > 0) UntaggedLink(summary, onTagThem)
    }
}

@Composable
private fun UntaggedLink(summary: TagSummary, onTagThem: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onTagThem),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(untaggedLine(summary), style = MaterialTheme.typography.bodySmall, color = LocalExtraColors.current.onHero, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tag them", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = LocalExtraColors.current.onHero)
            Icon(LineIcons.ChevronRight, contentDescription = null, tint = LocalExtraColors.current.onHero, modifier = Modifier.size(14.dp))
        }
    }
}
