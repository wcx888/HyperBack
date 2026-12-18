package dev.hyperback.gestures

import android.view.View
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kyant.backdrop.catalog.components.LiquidSlider
import com.leaf.hyperdragshare.codex.GestureControls
import kotlin.math.roundToInt

internal class GestureGlassControls(private val activity: SettingsActivity) : GestureControls {
    private val ink = Color(0xff183c59)
    private val secondary = Color(0xff496783)
    private val backdrop = CatalogGlass.SettingsBackdrop(activity, false)

    @Composable
    override fun Button(text: String, accent: Boolean, enabled: Boolean, modifier: Modifier, click: () -> Unit) {
        CatalogGlass.GlassButton(text, accent, backdrop, modifier, enabled, click)
    }

    @Composable
    override fun Background() {
        AndroidView(factory = { context ->
            View(context).apply { background = GlassSurface(this,0f,true) }
        }, modifier = Modifier.fillMaxSize())
    }

    @Composable
    override fun Slider(title: String, value: Float, unit: String, decimalPlaces: Int,
                        valueRange: ClosedFloatingPointRange<Float>, enabled: Boolean,
                        change: (Float) -> Unit, finish: () -> Unit) {
        val update: (Float) -> Unit = { change(it.roundToInt().toFloat().coerceIn(valueRange)) }
        Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 10.dp)
            .alpha(if (enabled) 1f else 0.42f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BasicText(title, Modifier.weight(1f), style = TextStyle(color = ink, fontSize = 16.sp))
                GlassDialogs.SliderValue(activity,title,value,unit,decimalPlaces,valueRange,enabled) {
                    update(it)
                    finish()
                }
            }
            LiquidSlider(value, update, valueRange, backdrop,
                Modifier.padding(horizontal = 7.dp).semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(value, valueRange)
                    if (enabled) setProgress { next ->
                        update(next)
                        finish()
                        true
                    } else disabled()
                }, enabled = enabled, onValueChangeFinished = finish)
        }
    }

    @Composable
    override fun Switch(title: String, summary: String, checked: Boolean, enabled: Boolean, change: (Boolean) -> Unit) {
        val current = rememberUpdatedState(checked)
        val read = remember { { current.value } }
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 12.dp).alpha(if (enabled) 1f else 0.42f),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).toggleable(checked, enabled = enabled, role = Role.Switch,
                onValueChange = change).padding(top = 12.dp, end = 8.dp, bottom = 12.dp)) {
                BasicText(title, style = TextStyle(color = ink, fontSize = 16.sp))
                if (summary.isNotBlank()) BasicText(summary, Modifier.padding(top = 3.dp),
                    style = TextStyle(color = secondary, fontSize = 13.sp))
            }
            CatalogGlass.GlassToggle(read, enabled, backdrop, change)
        }
    }

    override fun addActivity(save: (String) -> Unit) {
        GlassDialogs.addActivity(activity, save)
    }
}
