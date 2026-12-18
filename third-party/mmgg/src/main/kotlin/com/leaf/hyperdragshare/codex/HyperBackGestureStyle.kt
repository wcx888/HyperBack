package com.leaf.hyperdragshare.codex

import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.TextButton

internal val LocalHyperBackGestureStyle = staticCompositionLocalOf { false }
internal val LocalGestureControls = staticCompositionLocalOf<GestureControls?> { null }

interface GestureControls {
    @Composable fun Button(text: String, accent: Boolean, enabled: Boolean, modifier: Modifier, click: () -> Unit)
    @Composable fun Background()
    @Composable fun Slider(title: String, value: Float, unit: String, decimalPlaces: Int,
                           valueRange: ClosedFloatingPointRange<Float>,
                           enabled: Boolean, change: (Float) -> Unit, finish: () -> Unit)
    @Composable fun Switch(title: String, summary: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit)
    fun addActivity(save: (String) -> Unit)
}

@Composable
internal fun GestureButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                           accent: Boolean = false, enabled: Boolean = true) {
    val controls = LocalGestureControls.current
    if (controls == null) TextButton(text = text, onClick = onClick, modifier = modifier,
        enabled = enabled, colors = if (accent) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors())
    else controls.Button(text, accent, enabled, modifier, onClick)
}

@Composable
internal fun GestureSheet(content: @Composable () -> Unit) {
    val controls = LocalGestureControls.current
    if (controls == null) {
        content()
        return
    }
    Box(Modifier.fillMaxSize()) {
        controls.Background()
        content()
    }
}

@Composable
internal fun GestureCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    if (!LocalHyperBackGestureStyle.current) {
        Card(modifier) { content() }
        return
    }
    Card(modifier.drawWithCache {
        val r = minOf(26.dp.toPx(), size.minDimension / 2)
        val body = Brush.verticalGradient(listOf(Color(0x3ef5fcff),Color(0x15e1f5ff),Color(0x24b9dfef)))
        val rim = Brush.linearGradient(listOf(Color(0xcdffffff),Color(0x36ffffff),Color(0x8779e5ff)))
        val bevel = Brush.verticalGradient(listOf(Color(0x24ffffff),Color.Transparent,Color(0x152986b9)))
        val shoulder = minOf(5.dp.toPx(), r / 2)
        val line = 1.dp.toPx()
        onDrawBehind {
            if (r > line) {
                drawRoundRect(body, cornerRadius=CornerRadius(r))
                drawRoundRect(bevel, Offset(shoulder/2,shoulder/2),
                    Size(size.width-shoulder,size.height-shoulder),CornerRadius(r-shoulder/2),style=Stroke(shoulder))
                drawRoundRect(rim,Offset(line/2,line/2),Size(size.width-line,size.height-line),
                    CornerRadius(r-line/2),style=Stroke(line))
            }
        }
    },cornerRadius = 26.dp, colors = CardDefaults.defaultColors(color = Color.Transparent)) { content() }
}


@Composable
internal fun gestureTopBarColor(): Color = if (LocalHyperBackGestureStyle.current) Color.Transparent
    else top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surface
