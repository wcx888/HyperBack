package dev.hyperback.gestures

import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import androidx.activity.ComponentDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.catalog.components.LiquidSlider
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.RoundedRectangle
import java.util.function.IntConsumer
import java.math.BigDecimal
import kotlin.math.roundToInt

internal object GlassDialogs {
    private val heading = TextStyle(Color(0xFF19191C), 22.sp, fontWeight = FontWeight.SemiBold)
    private val body = TextStyle(color = Color(0xFF54545B), fontSize = 16.sp, lineHeight = 24.sp)
    private val accent = Color(0xFF176AF5)
    private val sliderNumber = Regex("""-?(?:\d+(?:\.\d*)?|\.\d+)""")

    @JvmStatic fun addTiles(activity: SettingsActivity, names: Array<String>, icons: IntArray, selected: IntConsumer) =
        show(activity, "添加到控制中心", bottom = true) { dialog, backdrop ->
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = (LocalConfiguration.current.screenHeightDp * .52f).dp)
                .clip(RoundedCornerShape(16.dp)).background(Color(0x58FFFFFF))) {
                itemsIndexed(names.toList()) { index, name ->
                    if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).padding(horizontal = 10.dp)
                        .background(Color(0x22345873)))
                    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 11.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painterResource(icons[index]),null,Modifier.size(24.dp),colorFilter = ColorFilter.tint(accent))
                        BasicText(name,Modifier.weight(1f),style = body)
                        CatalogGlass.GlassButton("添加磁贴",false,backdrop) {
                            dialog.dismiss()
                            activity.window.decorView.post { selected.accept(index) }
                        }
                    }
                }
            }
        }

    @JvmStatic fun choose(
        activity: SettingsActivity, title: String, items: Array<String>,
        selectedIndex: Int, selected: IntConsumer
    ) = show(activity,title) { dialog, backdrop ->
        if (items.isEmpty()) {
            BasicText("没有可选应用", style = body)
        } else {
            val availableHeight = (LocalConfiguration.current.screenHeightDp * .48f).dp
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = availableHeight)) {
                itemsIndexed(items) { index, label ->
                    val chosen = index == selectedIndex
                    val shape = RoundedCornerShape(15.dp)
                    Row(
                        Modifier.fillMaxWidth().clip(shape)
                            .background(if (chosen) Color(0x1A2386CE) else Color.Transparent)
                            .semantics { this.selected = chosen }
                            .clickable(role = Role.RadioButton) {
                                dialog.dismiss()
                                selected.accept(index)
                            }
                            .heightIn(min = 48.dp)
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicText(label, Modifier.weight(1f), style = body)
                        if (chosen) BasicText("✓", style = body.copy(color = accent))
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            CatalogGlass.GlassButton("取消", false, backdrop, clicked = dialog::dismiss)
        }
    }

    @JvmStatic fun adjustSize(
        activity: SettingsActivity, initial: Int, minimum: Int, maximum: Int, saved: IntConsumer
    ) = adjustValue(activity,"调整小屏尺寸","左右小屏共用此尺寸，下次进入小屏时生效。",
        "%",initial,minimum,maximum,saved)

    @JvmStatic fun adjustValue(
        activity: SettingsActivity, title: String, hint: String, unit: String,
        initial: Int, minimum: Int, maximum: Int, saved: IntConsumer
    ) = show(activity,title) { dialog, backdrop ->
        val range = minimum.toFloat()..maximum.toFloat()
        val value = remember { mutableFloatStateOf(initial.toFloat()) }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
            SliderValue(activity,title,value.floatValue,unit,0,range,true) { value.floatValue = it }
        }
        LiquidSlider(
            value = value.floatValue,
            onValueChange = { value.floatValue = it.roundToInt().toFloat().coerceIn(range) },
            valueRange = range,
            backdrop = backdrop,
            modifier = Modifier.padding(horizontal = 12.dp).semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value.floatValue,range)
                setProgress { next ->
                    value.floatValue = next.roundToInt().toFloat().coerceIn(range)
                    true
                }
            }
        )
        Spacer(Modifier.height(8.dp))
        BasicText(hint, style = body)
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
            CatalogGlass.GlassButton("取消", false, backdrop, clicked = dialog::dismiss)
            CatalogGlass.GlassButton("保存", true, backdrop) {
                dialog.dismiss()
                saved.accept(value.floatValue.roundToInt())
            }
        }
    }

    @Composable fun SliderValue(activity: SettingsActivity, title: String, value: Float, unit: String,
                                decimalPlaces: Int, range: ClosedFloatingPointRange<Float>,
                                enabled: Boolean, changed: (Float) -> Unit) {
        val shape = RoundedCornerShape(16.dp)
        BasicText(
            formatSliderValue(value, decimalPlaces) + unit,
            Modifier.clip(shape).background(Color(0x26ffffff))
                .clickable(enabled = enabled, role = Role.Button, onClickLabel = "输入$title") {
                    enterSliderValue(activity,title,value,unit,decimalPlaces,range,changed)
                }.padding(horizontal = 10.dp, vertical = 10.dp),
            style = body.copy(color = accent, fontSize = 14.sp),
        )
    }

    private fun formatSliderValue(value: Float, decimalPlaces: Int): String =
        BigDecimal.valueOf(value.roundToInt().toLong(),decimalPlaces).stripTrailingZeros().toPlainString()

    private fun enterSliderValue(activity: SettingsActivity, title: String, current: Float, unit: String,
                                 decimalPlaces: Int, range: ClosedFloatingPointRange<Float>,
                                 changed: (Float) -> Unit) {
        show(activity,title) { dialog, backdrop ->
            val original = remember { formatSliderValue(current,decimalPlaces) }
            var input by remember { mutableStateOf(TextFieldValue(original, TextRange(0,original.length))) }
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            val text = input.text.trim().replace(',','.')
            val parsed = text.takeIf(sliderNumber::matches)?.toBigDecimalOrNull()?.movePointRight(decimalPlaces)
                ?.takeIf { it.stripTrailingZeros().scale() <= 0 }?.toFloat()
                ?.takeIf { it in range }
            val confirm = {
                if (parsed != null) {
                    dialog.dismiss()
                    changed(parsed)
                }
            }
            LaunchedEffect(Unit) {
                focus.requestFocus()
                keyboard?.show()
            }
            BasicTextField(
                value = input,
                onValueChange = { if (it.text.length <= 16) input = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focus)
                    .background(Color(0x66ffffff),RoundedCornerShape(14.dp)).padding(12.dp),
                singleLine = true,
                textStyle = body,
                cursorBrush = SolidColor(accent),
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (decimalPlaces == 0 && range.start >= 0) KeyboardType.Number else KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { confirm() }),
            )
            Spacer(Modifier.height(8.dp))
            val first = formatSliderValue(range.start,decimalPlaces)
            val last = formatSliderValue(range.endInclusive,decimalPlaces)
            BasicText("可输入 $first–$last$unit",style = body.copy(fontSize = 13.sp))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                CatalogGlass.GlassButton("取消",false,backdrop,clicked = dialog::dismiss)
                CatalogGlass.GlassButton("确定",true,backdrop,enabled = parsed != null,clicked = confirm)
            }
        }
    }

    @JvmStatic fun screenHoldRecovery(activity: SettingsActivity, initial: Int, saved: IntConsumer) =
        show(activity, "装睡模式 · 定时恢复") { dialog, backdrop ->
            val enabled = remember { mutableStateOf(initial > 0) }
            val draft = if (initial > 0) initial else 30
            val hours = remember { androidx.compose.runtime.mutableIntStateOf(draft / 60) }
            val minutes = remember { androidx.compose.runtime.mutableIntStateOf(draft % 60) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(false to "不自动恢复", true to "定时恢复").forEach { (timed, label) ->
                    val chosen = enabled.value == timed
                    val shape = RoundedCornerShape(16.dp)
                    Box(
                        Modifier.weight(1f).clip(shape)
                            .background(if (chosen) Color(0x252386CE) else Color(0x21FFFFFF))
                            .semantics { selected = chosen }
                            .clickable(role = Role.RadioButton) { enabled.value = timed }
                            .heightIn(min = 48.dp).padding(horizontal = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BasicText(label, style = body.copy(color = if (chosen) accent else body.color))
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (enabled.value) {
                BasicText("从按电源键熄屏时开始计时。", style = body)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        BasicText("小时", style = body)
                        androidx.compose.ui.viewinterop.AndroidView(factory = { context ->
                            android.widget.NumberPicker(context).apply {
                                maxValue = 99
                                value = hours.intValue
                                descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                setOnValueChangedListener { _, _, next -> hours.intValue = next }
                            }
                        })
                    }
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
                        BasicText("分钟", style = body)
                        androidx.compose.ui.viewinterop.AndroidView(factory = { context ->
                            android.widget.NumberPicker(context).apply {
                                maxValue = 59
                                value = minutes.intValue
                                descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                setOnValueChangedListener { _, _, next -> minutes.intValue = next }
                            }
                        })
                    }
                }
            } else {
                BasicText("按电源键即可亮回屏幕。", style = body)
            }
            val duration = hours.intValue * 60 + minutes.intValue
            val needsDuration = enabled.value && duration == 0
            if (needsDuration) BasicText("请设置至少 1 分钟。", style = body.copy(color = accent))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                CatalogGlass.GlassButton("取消", false, backdrop, clicked = dialog::dismiss)
                if (!needsDuration) CatalogGlass.GlassButton("保存", true, backdrop) {
                    dialog.dismiss()
                    saved.accept(if (enabled.value) duration else 0)
                }
            }
        }

    @JvmStatic fun rearTime(activity: SettingsActivity, title: String, initial: Int, other: Int, saved: IntConsumer) =
        show(activity,title) { dialog, backdrop ->
            val hours = remember { androidx.compose.runtime.mutableIntStateOf(initial / 60) }
            val minutes = remember { androidx.compose.runtime.mutableIntStateOf(initial % 60) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(Triple("小时",23,hours), Triple("分钟",59,minutes)).forEach { (label,max,state) ->
                    Column(Modifier.weight(1f)) {
                        BasicText(label, style = body)
                        androidx.compose.ui.viewinterop.AndroidView(factory = { context ->
                            android.widget.NumberPicker(context).apply {
                                maxValue = max
                                setFormatter { String.format(java.util.Locale.ROOT,"%02d",it) }
                                value = state.intValue
                                descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
                                setOnValueChangedListener { _, _, next -> state.intValue = next }
                            }
                        })
                    }
                }
            }
            val time = hours.intValue * 60 + minutes.intValue
            if (time == other) BasicText("开始和结束时间需不同。", style = body.copy(color = accent))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                CatalogGlass.GlassButton("取消", false, backdrop, clicked = dialog::dismiss)
                if (time != other) CatalogGlass.GlassButton("保存", true, backdrop) {
                    dialog.dismiss()
                    saved.accept(time)
                }
            }
        }

    @JvmStatic fun gameRatio(activity: SettingsActivity, width: String, height: String,
                             saved: java.util.function.BiConsumer<String, String>) =
        show(activity,"自定义画面比例") { dialog, backdrop ->
            val wide = remember { mutableStateOf(width) }
            val high = remember { mutableStateOf(height) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("宽" to wide,"高" to high).forEach { (label,state) ->
                    Column(Modifier.weight(1f)) {
                        BasicText(label,style = body)
                        androidx.compose.ui.viewinterop.AndroidView(factory = { context ->
                            android.widget.EditText(context).apply {
                                inputType = android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                                setSingleLine(true)
                                setText(state.value)
                                addTextChangedListener(object : android.text.TextWatcher {
                                    override fun beforeTextChanged(s: CharSequence?,start: Int,count: Int,after: Int) {}
                                    override fun onTextChanged(s: CharSequence?,start: Int,before: Int,count: Int) {
                                        state.value = s?.toString().orEmpty()
                                    }
                                    override fun afterTextChanged(s: android.text.Editable?) {}
                                })
                            }
                        },modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            BasicText("输入正数，宽高比可在 1:1 至 4:1 之间。",style = body)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                CatalogGlass.GlassButton("取消", false, backdrop, clicked = dialog::dismiss)
                if (GameRatio.validated(wide.value,high.value) > 0f) CatalogGlass.GlassButton("保存", true, backdrop) {
                    dialog.dismiss()
                    saved.accept(wide.value,high.value)
                }
            }
        }

    @JvmStatic fun confirm(activity: SettingsActivity, title: String, message: String, confirm: Runnable) =
        show(activity,title) { dialog, backdrop ->
            BasicText(message, style = body)
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End)) {
                CatalogGlass.GlassButton("取消", false, backdrop, clicked = dialog::dismiss)
                CatalogGlass.GlassButton("继续", true, backdrop) {
                    dialog.dismiss()
                    confirm.run()
                }
            }
        }

    fun addActivity(activity: SettingsActivity, saved: (String) -> Unit) =
        show(activity,"自定义添加 Activity") { dialog, backdrop ->
            var input by remember { mutableStateOf("") }
            var error by remember { mutableStateOf<String?>(null) }
            val keyboard = LocalSoftwareKeyboardController.current
            BasicText("粘贴从 MT 管理器复制的组件名。", style = body.copy(fontSize = 14.sp))
            Spacer(Modifier.height(8.dp))
            BasicTextField(
                value = input,
                onValueChange = {
                    if (it.length <= 512) {
                        input = it
                        error = null
                    }
                },
                modifier = Modifier.fillMaxWidth().background(Color(0x80ffffff),RoundedCornerShape(14.dp))
                    .padding(12.dp),
                textStyle = body.copy(fontSize = 14.sp),
                cursorBrush = SolidColor(accent),
                minLines = 2,
                maxLines = 3,
                decorationBox = { field ->
                    Box {
                        if (input.isEmpty()) BasicText("包名/.Activity 或 包名/完整类名",
                            style = body.copy(color = Color(0xff526679),fontSize = 14.sp))
                        field()
                    }
                },
            )
            if (error != null) BasicText(error.orEmpty(), Modifier.padding(top = 8.dp),
                style = body.copy(color = Color(0xffa13839),fontSize = 13.sp))
            Spacer(Modifier.height(14.dp))
            val submit: (Boolean) -> Unit = submit@{ preview ->
                val component = ActivityPicker.parseComponent(input,"")
                if (component == null) {
                    error = "请填写包名和 Activity，用 / 分隔。"
                    return@submit
                }
                error = ActivityPicker.componentIssue(activity,component)
                if (error != null) return@submit
                val target = component.flattenToShortString()
                keyboard?.hide()
                if (preview) {
                    if (!ShortcutActions.launch(activity,Bindings.APP_PAGE,target)) {
                        error = "无法打开页面，请检查组件名和应用权限。"
                    }
                } else {
                    dialog.dismiss()
                    saved(target)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp,Alignment.End)) {
                CatalogGlass.GlassButton("取消",false,backdrop,clicked = dialog::dismiss)
                CatalogGlass.GlassButton("预览打开",false,backdrop,enabled = input.isNotBlank()) { submit(true) }
                CatalogGlass.GlassButton("添加",true,backdrop,enabled = input.isNotBlank()) { submit(false) }
            }
        }

    private fun show(
        activity: SettingsActivity, title: String, bottom: Boolean = false,
        content: @Composable (ComponentDialog, Backdrop) -> Unit
    ) {
        val dialog = ComponentDialog(activity)
        dialog.setTitle(title)
        dialog.setCanceledOnTouchOutside(true)
        val window = requireNotNull(dialog.window)
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(.23f)
        if (bottom) window.setGravity(android.view.Gravity.BOTTOM)
        dialog.setContentView(ComposeView(activity).apply {
            setContent {
                val backdrop = remember { CatalogGlass.SettingsBackdrop(activity, true) }
                Column(
                    Modifier.fillMaxWidth().drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedRectangle(29.dp) },
                        highlight = { Highlight.Plain },
                        shadow = null,
                        effects = {
                            vibrancy()
                            blur(18.dp.toPx())
                            lens(19.dp.toPx(), 28.dp.toPx(), depthEffect = true, chromaticAberration = true)
                        },
                        onDrawSurface = { drawRect(Color(0xADF4FAFF)) }
                    ).padding(18.dp)
                ) {
                    BasicText(title, Modifier.semantics { heading() }, style = heading)
                    Spacer(Modifier.height(12.dp))
                    content(dialog, backdrop)
                }
            }
        })
        dialog.show()
        val metrics = activity.resources.displayMetrics
        val sideInset = if (bottom) 0 else (36 * metrics.density).roundToInt()
        val width = minOf(metrics.widthPixels - sideInset,
            (440 * metrics.density).roundToInt())
        window.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
    }
}
