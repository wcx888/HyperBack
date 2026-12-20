package com.leaf.hyperdragshare.codex

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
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
    Card(modifier, cornerRadius = 21.dp, colors = CardDefaults.defaultColors(color = Color.White)) { content() }
}

@Composable
internal fun gestureTopBarColor(): Color = if (LocalHyperBackGestureStyle.current) Color.Transparent
    else top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme.surface
