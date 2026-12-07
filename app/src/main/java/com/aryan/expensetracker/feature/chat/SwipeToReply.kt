package com.aryan.expensetracker.feature.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// swipe right to reply: the content follows the finger (damped), an arrow appears behind it, springs back
@Composable
fun SwipeToReply(isEnabled: Boolean, onReply: () -> Unit, content: @Composable () -> Unit) {
    if (!isEnabled) {
        content()
        return
    }
    val density = LocalDensity.current
    val triggerPx = with(density) { AppConfig.SWIPE_REPLY_TRIGGER_DP.dp.toPx() }
    val maxPx = with(density) { AppConfig.SWIPE_REPLY_MAX_DP.dp.toPx() }
    val offset = remember { Animatable(0f) }
    val dragState = remember { DragState() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val latestOnReply by rememberUpdatedState(onReply)
    val progress = (offset.value / triggerPx).coerceIn(0f, 1f)
    val iconScale = AppConfig.SWIPE_REPLY_ICON_MIN_SCALE + (1f - AppConfig.SWIPE_REPLY_ICON_MIN_SCALE) * progress

    Box(
        modifier = Modifier.pointerInput(triggerPx, maxPx) {
            detectHorizontalDragGestures(
                onDragStart = {
                    dragState.distance = offset.value
                    dragState.hasPassedTrigger = offset.value >= triggerPx
                },
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    dragState.distance = (dragState.distance + dragAmount * AppConfig.SWIPE_REPLY_DRAG_FACTOR).coerceIn(0f, maxPx)
                    val distance = dragState.distance
                    scope.launch { offset.snapTo(distance) }
                    if (distance >= triggerPx && !dragState.hasPassedTrigger) {
                        dragState.hasPassedTrigger = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
                onDragEnd = {
                    if (dragState.distance >= triggerPx) latestOnReply()
                    dragState.distance = 0f
                    scope.launch { offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                },
                onDragCancel = {
                    dragState.distance = 0f
                    scope.launch { offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) }
                },
            )
        },
    ) {
        Icon(
            imageVector = LineIcons.Reply,
            contentDescription = null,
            tint = LocalExtraColors.current.greenText,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(20.dp)
                .graphicsLayer {
                    alpha = progress
                    scaleX = iconScale
                    scaleY = iconScale
                },
        )
        Box(modifier = Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }) { content() }
    }
}

// the finger's damped distance, kept outside Compose state so the drag callbacks read it at once
private class DragState {
    var distance: Float = 0f
    var hasPassedTrigger: Boolean = false
}
