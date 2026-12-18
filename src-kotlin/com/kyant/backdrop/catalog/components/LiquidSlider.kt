package com.kyant.backdrop.catalog.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule

@Composable
fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: () -> Unit = {},
) {
    val readValue by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    val finish by rememberUpdatedState(onValueChangeFinished)
    val thumbWidth = 40.dp
    val thumbPx = with(LocalDensity.current) { thumbWidth.toPx() }
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val span = valueRange.endInclusive - valueRange.start
    val fraction = if (span > 0) ((value - valueRange.start) / span).coerceIn(0f, 1f) else 0f
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(if (pressed) 1f else 0f, label = "slider press")

    BoxWithConstraints(
        modifier.fillMaxWidth().height(44.dp).pointerInput(enabled, valueRange, thumbPx, ltr) {
            if (!enabled || span <= 0f) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(pass = PointerEventPass.Initial)
                val initial = readValue
                val inset = (thumbPx / 2f).coerceAtMost(size.width / 2f)
                val travel = (size.width - 2f * inset).coerceAtLeast(1f)
                fun moveTo(x: Float) {
                    val progress = (((if (ltr) x else size.width - x) - inset) / travel).coerceIn(0f, 1f)
                    change(valueRange.start + progress * span)
                }
                // Own the touch from down to up so the vertical list cannot claim a diagonal drag.
                down.consume()
                pressed = true
                val center = inset + ((initial - valueRange.start) / span).coerceIn(0f, 1f) * travel
                val downFromStart = if (ltr) down.position.x else size.width - down.position.x
                val onThumb = kotlin.math.abs(downFromStart - center) <= inset
                val grabOffset = if (onThumb) downFromStart - center else 0f
                if (!onThumb) moveTo(down.position.x)
                var committed = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (pointer.isConsumed) break
                        if (pointer.position.x != pointer.previousPosition.x) {
                            moveTo(pointer.position.x - if (ltr) grabOffset else -grabOffset)
                        }
                        pointer.consume()
                        if (!pointer.pressed) {
                            committed = true
                            finish()
                            break
                        }
                    }
                } finally {
                    pressed = false
                    if (!committed) change(initial)
                }
            }
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        val availableThumb = thumbWidth.coerceAtMost(maxWidth)
        Box(Modifier.fillMaxWidth().height(6.dp).background(Color(0x33787878), Capsule())) {
            Box(Modifier.fillMaxWidth(fraction).height(6.dp).background(Color(0xff0088ff), Capsule()))
        }
        Box(
            Modifier.graphicsLayer {
                translationX = (constraints.maxWidth - size.width).coerceAtLeast(0f) * fraction *
                    if (ltr) 1f else -1f
            }.drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                shadow = null,
                effects = {
                    blur(lerp(8f, 2f, press).dp.toPx())
                    lens(8.dp.toPx() * press, 12.dp.toPx() * press)
                },
                highlight = { Highlight.Ambient.copy(alpha = press) },
                layerBlock = { scaleX = 1f + .20f * press; scaleY = 1f + .20f * press },
                onDrawSurface = { drawRect(Color.White.copy(alpha = lerp(1f, .46f, press))) }
            ).size(availableThumb, 24.dp),
        )
    }
}
