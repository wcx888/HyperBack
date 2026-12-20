package dev.hyperback.gestures

import android.content.Context
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidBottomTab
import com.kyant.backdrop.catalog.components.LiquidBottomTabs
import com.kyant.backdrop.catalog.components.LiquidButton
import com.kyant.backdrop.catalog.components.LiquidToggle
import java.util.function.Consumer
import java.util.function.IntConsumer

internal object CatalogGlass {
    private val ink = Color(0xFF232327)

    class Tabs(context: Context, private val floating: Boolean) : android.widget.FrameLayout(context) {
        internal val selection = mutableIntStateOf(0)
        fun select(index: Int) { selection.intValue = index }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (floating && event.actionMasked == MotionEvent.ACTION_DOWN) {
                val unit = resources.displayMetrics.density
                val inset = maxOf(20f * unit,(width - 520f * unit) / 2f)
                val radius = minOf(32f * unit, width / 2f - inset)
                if (radius <= 0f) return false
                val dx = event.x - event.x.coerceIn(inset + radius, width - inset - radius)
                val dy = event.y - height / 2f
                if (dx * dx + dy * dy > radius * radius) return false
            }
            return super.dispatchTouchEvent(event)
        }
    }

    class SwitchRow(context: Context) : android.widget.FrameLayout(context) {
        internal val available = mutableStateOf(true)
        internal val checked = mutableStateOf(false)
        fun setChecked(value: Boolean) { checked.value = value }
        override fun setEnabled(enabled: Boolean) {
            super.setEnabled(enabled)
            available.value = enabled
        }
    }

    @JvmStatic fun tabs(activity: SettingsActivity, index: Int, tabsChanged: IntConsumer): Tabs =
        tabs(activity, index, listOf("主页", "设置", "关于"), true, tabsChanged)

    @JvmStatic fun logTabs(activity: SettingsActivity, index: Int, tabsChanged: IntConsumer): View =
        tabs(activity, index, listOf("应用日志", "Xposed 日志"), false, tabsChanged)

    private fun tabs(
        activity: SettingsActivity, index: Int, labels: List<String>, navigation: Boolean,
        tabsChanged: IntConsumer
    ): Tabs {
        val host = Tabs(activity,navigation)
        host.select(index)
        host.addView(ComposeView(activity).apply {
            setContent {
                val backdrop = remember { SettingsBackdrop(activity, false) }
                val selection = remember { { host.selection.intValue } }
                Box(Modifier.fillMaxSize().padding(horizontal = if (navigation) 20.dp else 12.dp), contentAlignment = Alignment.Center) {
                    LiquidBottomTabs(
                        selectedTabIndex = selection,
                        onTabSelected = { item ->
                            if (host.selection.intValue != item) {
                                host.select(item)
                                tabsChanged.accept(item)
                            }
                        },
                        backdrop = backdrop,
                        tabsCount = labels.size,
                        modifier = if (navigation) Modifier.widthIn(max = 520.dp) else Modifier,
                        stableContent = navigation
                    ) {
                        labels.forEachIndexed { index, label ->
                            LiquidBottomTab(
                                onClick = {
                                    if (host.selection.intValue != index) {
                                        host.select(index)
                                        tabsChanged.accept(index)
                                    }
                                },
                                modifier = Modifier.semantics { selected = selection() == index }
                            ) {
                                val foreground = if (navigation && selection() == index) Color(0xFF176AF5) else ink
                                if (navigation) TabIcon(index, foreground)
                                BasicText(label, style = TextStyle(
                                    color = foreground, fontSize = if (navigation) 12.sp else 15.sp
                                ))
                            }
                        }
                    }
                }
            }
        }, android.widget.FrameLayout.LayoutParams(-1, -1))
        return host
    }

    @JvmStatic fun button(activity: SettingsActivity, title: String, accent: Boolean): View =
        ComposeView(activity).apply {
            setContent {
                val backdrop = remember { SettingsBackdrop(activity, false) }
                Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    GlassButton(title, accent, backdrop) { performClick() }
                }
            }
        }

    @Composable fun GlassButton(title: String, accent: Boolean, backdrop: Backdrop,
                                modifier: Modifier = Modifier, enabled: Boolean = true, clicked: () -> Unit) {
        LiquidButton(
            onClick = clicked,
            backdrop = backdrop,
            modifier = modifier.alpha(if (enabled) 1f else 0.42f),
            enabled = enabled,
            tint = if (accent) Color(0xFF067FDB) else Color.Unspecified,
            surfaceColor = if (accent) Color.Unspecified else Color.White.copy(alpha = 0.16f)
        ) {
            BasicText(title, style = TextStyle(color = if (accent) Color.White else ink, fontSize = 16.sp),
                maxLines = 1)
        }
    }

    @JvmStatic fun toggle(activity: SettingsActivity, title: String, checked: Boolean, changed: Consumer<Boolean>): SwitchRow {
        val row = SwitchRow(activity)
        row.setChecked(checked)
        row.addView(ComposeView(activity).apply {
            setContent {
                val value = row.checked
                val selection = remember { { value.value } }
                val enabled = row.available.value
                val update: (Boolean) -> Unit = { next ->
                    if (enabled && value.value != next) {
                        value.value = next
                        changed.accept(next)
                    }
                }
                val backdrop = remember { SettingsBackdrop(activity, false) }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 14.dp)
                        .alpha(if (enabled) 1f else 0.42f)
                        .semantics(mergeDescendants = true) {
                            role = Role.Switch
                            toggleableState = ToggleableState(value.value)
                            if (enabled) onClick { update(!value.value); true }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicText(
                        title,
                        Modifier.weight(1f).clickable(enabled = enabled) { update(!value.value) }
                            .padding(vertical = 10.dp),
                        style = TextStyle(color = ink, fontSize = 16.sp)
                    )
                    Spacer(Modifier.width(8.dp))
                    GlassToggle(selection, enabled, backdrop, update)
                }
            }
        }, android.widget.FrameLayout.LayoutParams(-1, -2))
        return row
    }

    @Composable fun GlassToggle(selection: () -> Boolean, enabled: Boolean, backdrop: Backdrop,
                                update: (Boolean) -> Unit) {
        if (enabled) {
            LiquidToggle(selected = selection, onSelect = update, backdrop = backdrop)
        } else {
            Box(Modifier.size(64.dp, 34.dp), contentAlignment = Alignment.Center) {
                LiquidToggle(selected = selection, onSelect = {}, backdrop = backdrop)
                Box(Modifier.matchParentSize().clickable(indication = null, interactionSource = null) {})
            }
        }
    }

    internal class SettingsBackdrop(
        private val activity: SettingsActivity,
        private val includeContent: Boolean
    ) : Backdrop {
        override val isCoordinatesDependent = true

        override fun DrawScope.drawBackdrop(
            density: Density,
            coordinates: LayoutCoordinates?,
            layerBlock: (GraphicsLayerScope.() -> Unit)?
        ) {
            if (coordinates?.isAttached != true) return
            val origin = coordinates.localToScreen(Offset.Zero)
            if (!origin.x.isFinite() || !origin.y.isFinite()) return
            drawIntoCanvas { canvas ->
                activity.drawSettingsBackdrop(canvas.nativeCanvas, origin.x, origin.y, includeContent)
            }
        }
    }

    @Composable private fun TabIcon(index: Int, color: Color) {
        Canvas(Modifier.size(21.dp)) {
            val unit = size.width / 24f
            val outline = Path()
            fun move(x: Float, y: Float) = outline.moveTo(x * unit, y * unit)
            fun line(x: Float, y: Float) = outline.lineTo(x * unit, y * unit)
            val stroke = Stroke(width = 1.8f * unit)
            when (index) {
                0 -> {
                    move(3f, 11f); line(12f, 3.5f); line(21f, 11f)
                    move(5.5f, 9f); line(5.5f, 20f); line(18.5f, 20f); line(18.5f, 9f)
                    move(10f, 20f); line(10f, 14f); line(14f, 14f); line(14f, 20f)
                }
                1 -> {
                    repeat(3) {
                        val y = 5f + it * 7f
                        val x = if (it == 1) 15f else 8f
                        move(3f, y); line(x - 2f, y)
                        move(x + 2f, y); line(21f, y)
                        drawCircle(color, 2f * unit, Offset(x * unit, y * unit), style = stroke)
                    }
                }
                else -> {
                    drawCircle(color, 8.75f * unit, center, style = stroke)
                    drawCircle(color, 1f * unit, Offset(12f * unit, 8f * unit))
                    move(12f, 11f); line(12f, 16.6f)
                }
            }
            drawPath(outline, color, style = stroke)
        }
    }
}
