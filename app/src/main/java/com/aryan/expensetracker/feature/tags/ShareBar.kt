package com.aryan.expensetracker.feature.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.aryan.expensetracker.core.config.AppConfig

// a bar's height and its two colours; the overview and the tag rows use different ones
data class BarStyle(val height: Dp, val track: Color, val fill: Color)

// a rounded track with a fill of percent width; a percent outside 0..100 is clamped, never a crash
@Composable
fun ShareBar(percent: Int, style: BarStyle, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(style.height / 2)
    val fraction = percent.coerceIn(0, 100) / AppConfig.PERCENT_SCALE.toFloat()
    Box(modifier = modifier.fillMaxWidth().height(style.height).clip(shape).background(style.track)) {
        Box(modifier = Modifier.fillMaxWidth(fraction).height(style.height).clip(shape).background(style.fill))
    }
}
