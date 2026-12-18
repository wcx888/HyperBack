package com.leaf.hyperdragshare.codex

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.leaf.hyperdragshare.gestures.config.AppTarget
import com.leaf.hyperdragshare.gestures.config.ConfigContract
import com.leaf.hyperdragshare.gestures.config.ConfigStore
import com.leaf.hyperdragshare.gestures.config.ShortcutIconLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.AddCircle
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Edit
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.extended.ExpandMore
import top.yukonga.miuix.kmp.icon.extended.MoreCircle
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.basic.TooltipAnchorPosition
import top.yukonga.miuix.kmp.basic.TooltipBox
import top.yukonga.miuix.kmp.basic.TooltipDefaults
import top.yukonga.miuix.kmp.basic.PlainTooltip
import top.yukonga.miuix.kmp.basic.rememberTooltipState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.Collator
import java.util.Locale
import org.json.JSONObject
import kotlin.math.roundToInt

internal data class GestureTargetRow(
    val target: AppTarget,
    val label: String,
    val summary: String,
    val icon: Bitmap?,
    val systemApp: Boolean = false,
)

private data class GestureTargetPageData(
    val rows: List<GestureTargetRow>,
    val maximum: Int,
)

private enum class TargetPickerTab { Apps, Shortcuts, Selected }
private enum class AppCategory { All, User, System, Dual }

private val targetSelectionSaver = listSaver<SnapshotStateList<AppTarget>, String>(
    save = { targets -> targets.map { it.toJson().toString() } },
    restore = { values ->
        mutableStateListOf<AppTarget>().apply {
            addAll(values.mapNotNull { AppTarget.fromJson(JSONObject(it)) })
        }
    },
)

@Composable
fun GestureTargetsContent(
    context: Context,
    group: String,
    onBack: () -> Unit,
    onEditHoneycombLayout: (() -> Unit)? = null,
) {
    val appContext = remember(context) { context.applicationContext }
    val targets = remember(group) { mutableStateListOf<AppTarget>() }
    var pageData by remember(group) { mutableStateOf<GestureTargetPageData?>(null) }
    var store by remember(group) { mutableStateOf<ConfigStore?>(null) }
    var showPicker by rememberSaveable(group) { mutableStateOf(false) }
    var showResetDialog by remember(group) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val validGroup = remember(group) { group in setOf("bottom", "honeycomb") }
    val pageTitle = when (group) {
        "bottom" -> "底部扇形"
        "honeycomb" -> "蜂巢目标"
        else -> "手势目标"
    }
    val moreEntry = remember {
        DropdownEntry(items = listOf(
            DropdownItem(text = "恢复本组预设目标", onClick = { showResetDialog = true }),
        ))
    }

    LaunchedEffect(appContext, group) {
        if (!validGroup) return@LaunchedEffect
        val initial = withContext(Dispatchers.IO) {
            val configStore = ConfigStore(appContext)
            val loadedTargets = readTargets(configStore, group)
            val maximum = maximumFor(configStore, group)
            val rows = loadSavedTargetRows(appContext, configStore, loadedTargets)
            Triple(configStore, loadedTargets, GestureTargetPageData(rows, maximum))
        }
        store = initial.first
        pageData = initial.third
        targets.clear()
        targets.addAll(initial.second)
    }

    Scaffold(
        containerColor = if (LocalHyperBackGestureStyle.current)
            androidx.compose.ui.graphics.Color.Transparent else MiuixTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                color = gestureTopBarColor(),
                title = pageTitle,
                largeTitle = pageTitle,
                navigationIcon = {
                    TargetIconAction("返回", MiuixIcons.Back, onBack)
                },
                actions = {
                    if (group == "honeycomb" && onEditHoneycombLayout != null) {
                        TargetIconAction("编辑蜂巢位置", MiuixIcons.Edit, onEditHoneycombLayout)
                    }
                    if (pageData != null && validGroup) {
                        TooltipBox(
                            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                            tooltip = { PlainTooltip { Text("更多目标选项") } },
                            state = rememberTooltipState(),
                        ) {
                            OverlayIconDropdownMenu(
                                entry = moreEntry,
                                modifier = Modifier.size(48.dp).semantics {
                                    contentDescription = "更多目标选项"
                                },
                                minWidth = 48.dp,
                                minHeight = 48.dp,
                            ) {
                                Icon(MiuixIcons.MoreCircle, "更多目标选项",
                                    tint = MiuixTheme.colorScheme.onBackground, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                    TargetIconAction(
                        description = "添加应用或快捷方式",
                        imageVector = MiuixIcons.AddCircle,
                        enabled = pageData != null && validGroup,
                        onClick = { showPicker = true },
                    )
                },
            )
        },
    ) { paddingValues ->
        Box(Modifier.fillMaxSize()) {
            if (!validGroup) {
                Text(
                    text = "无法识别这组手势目标",
                    modifier = Modifier.padding(paddingValues).padding(24.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else if (pageData == null) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(paddingValues),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator() }
            } else {
                val data = pageData!!
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(paddingValues),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    if (group == "honeycomb" && store != null) {
                        item(key = "honeycomb-preview") {
                            HoneycombInlineEditor(
                                configStore = store!!,
                                revision = targets.toList(),
                                modifier = Modifier.fillMaxWidth().height(400.dp),
                            )
                        }
                    }
                    item(key = "target-count") {
                        SmallTitle(
                            text = if (group == "honeycomb") "应用与快捷方式 · ${targets.size} / ${data.maximum}"
                                else "已选 ${targets.size} / ${data.maximum} · 用“上移/下移”调整顺序",
                        )
                    }
                    if (targets.isEmpty()) {
                        item(key = "target-empty") {
                            Text(
                                text = "还没有手势目标",
                                modifier = Modifier.padding(horizontal = 28.dp, vertical = 24.dp),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    } else {
                        items(targets.toList(), key = { targetKey(it) }) { target ->
                            val row = data.rows.firstOrNull { it.target == target }
                                ?: fallbackRow(target)
                            val index = targets.indexOf(target)
                            GestureCard(modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)) {
                                BasicComponent(
                                    startAction = { TargetIcon(row, Modifier.padding(end = 12.dp)) },
                                    endActions = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (group != "honeycomb") {
                                                TargetIconAction(
                                                    description = "上移 ${row.label}",
                                                    imageVector = MiuixIcons.ExpandLess,
                                                    enabled = index > 0,
                                                    onClick = {
                                                        val moved = targets.removeAt(index)
                                                        targets.add(index - 1, moved)
                                                        saveTargets(appContext, store, group, targets, pageData) { pageData = it }
                                                    },
                                                )
                                                TargetIconAction(
                                                    description = "下移 ${row.label}",
                                                    imageVector = MiuixIcons.ExpandMore,
                                                    enabled = index < targets.lastIndex,
                                                    onClick = {
                                                        val moved = targets.removeAt(index)
                                                        targets.add(index + 1, moved)
                                                        saveTargets(appContext, store, group, targets, pageData) { pageData = it }
                                                    },
                                                )
                                            }
                                            TargetIconAction(
                                                description = "移除 ${row.label}",
                                                imageVector = MiuixIcons.Delete,
                                                enabled = group != "bottom" || targets.size > ConfigContract.MIN_FAN_MAX_TARGETS,
                                                onClick = {
                                                    targets.remove(target)
                                                    saveTargets(appContext, store, group, targets, pageData) { pageData = it }
                                                },
                                            )
                                        }
                                    },
                                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                ) {
                                    Text(row.label, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(row.summary, fontSize = 12.sp,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    item(key = "target-footer") { Spacer(Modifier.height(12.dp)) }
                }
            }

            if (showPicker && validGroup && pageData != null && store != null) {
                TargetPickerDialog(
                    context = appContext,
                    store = store!!,
                    savedTargets = targets.toList(),
                    maximum = pageData!!.maximum,
                    onDismiss = { showPicker = false },
                    onApply = { selectedRows ->
                        targets.clear()
                        val selected = selectedRows.map { it.target }.take(pageData!!.maximum)
                        targets.addAll(selected)
                        saveTargets(appContext, store, group, targets, pageData) { pageData = it }
                        pageData = pageData?.let {
                            it.copy(rows = mergeRows(it.rows + selectedRows, targets))
                        }
                        showPicker = false
                    },
                )
            }

            OverlayDialog(
                show = showResetDialog,
                title = "恢复预设目标",
                summary = "这会用当前设备可用的预设应用替换${when (group) {
                    "bottom" -> "底部扇形"
                    "honeycomb" -> "蜂巢"
                    else -> "当前手势"
                }}清单，当前排序和快捷方式会被覆盖。",
                onDismissRequest = { showResetDialog = false },
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GestureButton(
                        text = "取消",
                        modifier = Modifier.weight(1f),
                        onClick = { showResetDialog = false },
                    )
                    GestureButton(
                        text = "恢复预设",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            showResetDialog = false
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    val configStore = store ?: return@withContext null
                                    when (group) {
                                        "honeycomb" -> configStore.resetHoneycombTargets()
                                        else -> configStore.resetBottomTargets()
                                    }
                                    val newTargets = readTargets(configStore, group)
                                    newTargets to loadSavedTargetRows(appContext, configStore, newTargets)
                                }
                                if (result != null) {
                                    targets.clear()
                                    targets.addAll(result.first)
                                    pageData = GestureTargetPageData(result.second, maximumFor(store!!, group))
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun TargetPickerDialog(
    context: Context,
    store: ConfigStore,
    savedTargets: List<AppTarget>,
    maximum: Int,
    onDismiss: () -> Unit,
    onApply: (List<GestureTargetRow>) -> Unit,
) {
    val controls = LocalGestureControls.current
    var tab by rememberSaveable { mutableStateOf(TargetPickerTab.Apps) }
    var category by rememberSaveable { mutableStateOf(AppCategory.All) }
    var query by rememberSaveable { mutableStateOf("") }
    var loadState by remember { mutableStateOf(TargetPickerLoadState()) }
    val selection = rememberSaveable(saver = targetSelectionSaver) {
        mutableStateListOf<AppTarget>().apply { addAll(savedTargets) }
    }
    val manualTargets = rememberSaveable(saver = targetSelectionSaver) { mutableStateListOf<AppTarget>() }
    var manualRows by remember { mutableStateOf(emptyList<GestureTargetRow>()) }
    var replacementKey by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPosition by rememberSaveable { mutableIntStateOf(0) }
    val catalogChanges = remember(context, store) { Channel<Unit>(Channel.CONFLATED) }

    DisposableEffect(context, catalogChanges) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { catalogChanges.trySend(Unit) }
        }
        context.contentResolver.registerContentObserver(ConfigContract.CATALOG_URI, false, observer)
        onDispose {
            context.contentResolver.unregisterContentObserver(observer)
            catalogChanges.close()
        }
    }
    LaunchedEffect(context, store, catalogChanges) {
        suspend fun reloadCatalog() {
            loadState = loadState.beginRefresh()
            try {
                val loadedRows = withContext(Dispatchers.IO) {
                    (loadPickerRows(context, store) + loadSavedTargetRows(context, store, savedTargets))
                        .distinctBy { it.target }
                }
                loadState = loadState.loaded(loadedRows)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                DragShareLog.w("Gesture/Targets", "Target catalog refresh failed", error)
                loadState = loadState.failed()
            }
        }
        reloadCatalog()
        for (unusedEvent in catalogChanges) reloadCatalog()
    }
    val manualSnapshot = manualTargets.toList()
    LaunchedEffect(context, store, manualSnapshot) {
        manualRows = if (manualSnapshot.isEmpty()) emptyList() else withContext(Dispatchers.IO) {
            loadSavedTargetRows(context, store, manualSnapshot).map { row ->
                row.copy(summary = row.target.component)
            }
        }
    }

    val rowsByTarget = remember(loadState.rows, manualRows) {
        (loadState.rows + manualRows).associateBy { it.target }
    }
    fun rowFor(target: AppTarget) = rowsByTarget[target] ?: fallbackRow(target)
    val selected = selection.toList()
    val filteredRows = remember(rowsByTarget, tab, category, query, selected) {
        val needle = query.trim().lowercase(Locale.ROOT)
        val rows = if (tab == TargetPickerTab.Selected) selected.map(::rowFor) else {
            rowsByTarget.values.filter { row ->
                val target = row.target
                when (tab) {
                    TargetPickerTab.Shortcuts -> target.isShortcut
                    TargetPickerTab.Apps -> !target.isShortcut && when (category) {
                        AppCategory.All -> true
                        AppCategory.User -> target.userId == 0 && !row.systemApp && !target.isBuiltIn
                        AppCategory.System -> target.userId == 0 && row.systemApp
                        AppCategory.Dual -> target.userId != 0
                    }
                    TargetPickerTab.Selected -> false
                }
            }.sortedBy { it.label.lowercase(Locale.ROOT) }
        }
        rows.filter { row ->
            needle.isEmpty() || row.label.lowercase(Locale.ROOT).contains(needle) ||
                row.summary.lowercase(Locale.ROOT).contains(needle) ||
                row.target.component.lowercase(Locale.ROOT).contains(needle)
        }
    }

    fun select(target: AppTarget, showSelected: Boolean = false) {
        if (target !in selection) {
            if (selection.size >= maximum) {
                replacementKey = targetKey(target)
                return
            }
            selection.add(target)
        }
        if (showSelected) {
            selectedPosition = selection.indexOf(target).coerceAtLeast(0)
            tab = TargetPickerTab.Selected
            query = ""
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false,
    )) {
        val scheme = MiuixTheme.colorScheme
        SyncSystemBars(dark = controls == null && scheme.background.luminance() < .5f)
        GestureSheet {
            Box(Modifier.fillMaxSize().background(if (controls != null) Color.Transparent else scheme.background)
                .safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
                val focus = LocalFocusManager.current
                val listState = rememberLazyListState()
                LaunchedEffect(query, tab, category, selectedPosition) {
                    val position = if (tab == TargetPickerTab.Selected && query.isBlank()) selectedPosition else 0
                    listState.scrollToItem(position.coerceIn(0, filteredRows.lastIndex.coerceAtLeast(0)))
                }
                val keyboardVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

                val header: @Composable () -> Unit = {
                    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        TargetIconAction("返回", MiuixIcons.Back, onDismiss)
                        Text("选择目标", modifier = Modifier.weight(1f).padding(start = 3.dp),
                            fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = scheme.onBackground)
                        GestureButton("保存选择", accent = true, enabled = selection.size in 1..maximum,
                            onClick = { onApply(selection.map(::rowFor)) })
                    }
                }
                val tools: @Composable () -> Unit = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickerSegments(
                            listOf("应用", "快捷方式", "已选 ${selection.size}/$maximum"), tab.ordinal,
                        ) { index ->
                            if (index == tab.ordinal) return@PickerSegments
                            selectedPosition = 0
                            tab = TargetPickerTab.entries[index]
                            query = ""
                            focus.clearFocus()
                            if (tab == TargetPickerTab.Shortcuts) store.requestShortcutCatalog()
                        }
                        PickerSearch(query, { query = it }, when (tab) {
                            TargetPickerTab.Apps -> "搜索应用"
                            TargetPickerTab.Shortcuts -> "搜索快捷方式"
                            TargetPickerTab.Selected -> "搜索已选目标"
                        }, onSearch = { focus.clearFocus() })
                        if (selection.size > maximum) {
                            Text("已超过上限，请在「已选」移除 ${selection.size - maximum} 项后保存。",
                                modifier = Modifier.padding(horizontal = 6.dp),
                                fontSize = 13.sp,color = scheme.onSurfaceVariantSummary)
                        }
                        if (!keyboardVisible && tab == TargetPickerTab.Apps) {
                            PickerSegments(listOf("全部", "个人", "系统", "双开"), category.ordinal, compact = true) { index ->
                                category = AppCategory.entries[index]
                                if (category == AppCategory.Dual) store.requestActivityCatalog()
                            }
                        }
                        if (!keyboardVisible && (controls != null || tab == TargetPickerTab.Shortcuts)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                if (controls != null) {
                                    Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) {
                                        focus.clearFocus()
                                        controls.addActivity { component ->
                                            val target = AppTarget(component)
                                            if (target !in manualTargets) manualTargets.add(target)
                                            select(target, showSelected = true)
                                        }
                                    }.padding(start = 8.dp,end = 12.dp,top = 9.dp,bottom = 9.dp),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically) {
                                        Icon(MiuixIcons.AddCircle, null, modifier = Modifier.size(18.dp), tint = scheme.primary)
                                        Text("自定义添加 Activity", color = scheme.primary, fontSize = 14.sp)
                                    }
                                }
                                Spacer(Modifier.weight(1f))
                                if (tab == TargetPickerTab.Shortcuts) {
                                    TargetIconAction("刷新快捷方式", MiuixIcons.Refresh,
                                        onClick = { store.requestShortcutCatalog() })
                                }
                            }
                        }
                    }
                }
                val results: @Composable (Modifier) -> Unit = { modifier ->
                    LazyColumn(state = listState,
                        modifier = modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x42ffffff)),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        if (loadState.refreshing && tab != TargetPickerTab.Selected) item("loading") {
                            Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp))
                                Text("正在读取目标", color = scheme.onSurfaceVariantSummary)
                            }
                        }
                        if (loadState.error != null && tab != TargetPickerTab.Selected) item("error") {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Text(if (rowsByTarget.isEmpty()) "无法读取目标" else "刷新失败，显示上次结果",
                                    modifier = Modifier.weight(1f), color = scheme.onSurfaceVariantSummary)
                                TargetIconAction("重试", MiuixIcons.Refresh, onClick = { catalogChanges.trySend(Unit) })
                            }
                        }
                        if (filteredRows.isEmpty() && !loadState.refreshing) item("empty") {
                            Text(when {
                                query.isNotBlank() -> "没有匹配的目标"
                                tab == TargetPickerTab.Selected -> "还没有选择目标"
                                tab == TargetPickerTab.Shortcuts -> "没有可用的快捷方式"
                                else -> "此分类没有应用"
                            }, modifier = Modifier.padding(16.dp), color = scheme.onSurfaceVariantSummary)
                        }
                        items(filteredRows, key = { targetKey(it.target) }) { row ->
                            val checked = row.target in selection
                            val toggle = {
                                if (checked) selection.remove(row.target) else select(row.target)
                                Unit
                            }
                            PickerTargetRow(row, checked, onClick = toggle,
                                preview = if (controls != null && !row.target.isBuiltIn) {
                                    { previewTarget(context,row.target) }
                                } else null)
                        }
                    }
                }
                if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                    Row(Modifier.widthIn(max = 920.dp).fillMaxSize().padding(horizontal = 16.dp,vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Column(Modifier.weight(.8f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            header()
                            tools()
                        }
                        results(Modifier.weight(1.2f).fillMaxSize())
                    }
                } else {
                    Column(Modifier.widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        header()
                        tools()
                        results(Modifier.fillMaxWidth().weight(1f))
                    }
                }
            }
        }
        replacementKey?.let { key ->
            val replacement = remember(key) { runCatching { AppTarget.fromJson(JSONObject(key)) }.getOrNull() }
            if (replacement != null) {
                ReplaceTargetDialog(rowFor(replacement), selected.map(::rowFor), maximum,
                    onDismiss = { replacementKey = null },
                    onReplace = { old ->
                        val index = selection.indexOf(old)
                        if (index >= 0 && replacement !in selection) {
                            selection[index] = replacement
                            selectedPosition = index
                        }
                        replacementKey = null
                        tab = TargetPickerTab.Selected
                        query = ""
                    },
                )
            }
        }
    }
}

@Composable
private fun PickerSegments(labels: List<String>, selected: Int, compact: Boolean = false, change: (Int) -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(13.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(if (compact) Color.Transparent else Color(0x44ffffff))
        .padding(if (compact) 0.dp else 3.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            Box(Modifier.weight(1f).heightIn(min = if (compact) 32.dp else 38.dp).clip(shape)
                .background(if (active) Color(0xb9eaf7ff) else Color.Transparent)
                .selectable(active, role = Role.Tab) { change(index) }.padding(horizontal = 3.dp),
                contentAlignment = Alignment.Center) {
                Text(label, fontSize = if (compact) 13.sp else 14.sp,
                    color = if (active) scheme.primary else scheme.onSurfaceVariantSummary,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PickerSearch(query: String, change: (String) -> Unit, label: String, onSearch: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    BasicTextField(query, onValueChange = change, singleLine = true,
        textStyle = TextStyle(color = scheme.onBackground,fontSize = 15.sp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSearch() }),
        cursorBrush = SolidColor(scheme.primary),
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { input ->
            Row(Modifier.heightIn(min = 42.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x73ffffff))
                .padding(start = 12.dp,end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(MiuixIcons.Basic.Search, null, modifier = Modifier.size(18.dp), tint = scheme.onSurfaceVariantSummary)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(label, fontSize = 15.sp, color = scheme.onSurfaceVariantSummary)
                    input()
                }
                if (query.isNotEmpty()) TargetIconAction("清除搜索", MiuixIcons.Close, onClick = { change("") })
            }
        },
    )
}

@Composable
private fun PickerTargetRow(row: GestureTargetRow, checked: Boolean, onClick: () -> Unit, preview: (() -> Unit)?) {
    val scheme = MiuixTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).toggleable(checked, role = Role.Checkbox, onValueChange = { onClick() })
        .padding(start = 12.dp,end = 12.dp,top = 4.dp,bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        TargetIcon(row, size = 34.dp)
        Column(Modifier.weight(1f)) {
            Text(row.label, fontSize = 15.sp, color = scheme.onBackground,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(row.summary, fontSize = 11.sp, color = scheme.onSurfaceVariantSummary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (preview != null) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = preview)
                .semantics { contentDescription = "预览打开 ${row.label}" }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.PlayArrow, null, modifier = Modifier.size(20.dp), tint = scheme.primary)
            }
        }
        Box(Modifier.size(22.dp).clip(RoundedCornerShape(7.dp))
            .background(if (checked) scheme.primary else Color.Transparent)
            .border(1.dp, if (checked) scheme.primary else Color(0x70496783),RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center) {
            if (checked) Icon(MiuixIcons.Ok, null, modifier = Modifier.size(15.dp), tint = Color.White)
        }
    }
    Spacer(Modifier.fillMaxWidth().padding(start = 54.dp,end = 12.dp).height(1.dp)
        .background(Color(0x24496783)))
}

@Composable
private fun ReplaceTargetDialog(newRow: GestureTargetRow, selected: List<GestureTargetRow>, maximum: Int,
                                onDismiss: () -> Unit, onReplace: (AppTarget) -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        val scheme = MiuixTheme.colorScheme
        val shape = RoundedCornerShape(24.dp)
        Column(Modifier.fillMaxWidth().clip(shape).background(Color(0xffeaf6fd))
            .border(1.dp, Color.White, shape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("替换一个目标", fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = scheme.onBackground)
            Text("目标上限为 $maximum 项。请选择要替换的目标，以加入「${newRow.label}」。",
                fontSize = 14.sp, color = scheme.onSurfaceVariantSummary)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 270.dp)) {
                items(selected, key = { targetKey(it.target) }) { row ->
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { onReplace(row.target) }
                        .padding(horizontal = 4.dp,vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TargetIcon(row,size = 28.dp)
                        Column(Modifier.weight(1f)) {
                            Text(row.label, fontSize = 14.sp, color = scheme.onBackground,
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(row.summary,fontSize = 11.sp,color = scheme.onSurfaceVariantSummary,
                                maxLines = 1,overflow = TextOverflow.Ellipsis)
                        }
                        Text("替换",fontSize = 13.sp,color = scheme.primary)
                    }
                }
            }
            Box(Modifier.fillMaxWidth(),contentAlignment = Alignment.CenterEnd) {
                GestureButton("取消",onClick = onDismiss)
            }
        }
    }
}

private fun previewTarget(context: Context, target: AppTarget) {
    try {
        val apps = context.getSystemService(LauncherApps::class.java)
        val user = UserHandle.getUserHandleForUid(target.userId * 100000)
        val component = target.componentName()
        when {
            target.isLauncherShortcut && user == android.os.Process.myUserHandle() -> {
                val intent = Intent.parseUri(target.shortcutIntentUri, 0)
                require(intent.selector == null)
                context.startActivity(intent.setPackage(target.packageName()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            target.isShortcut -> apps.startShortcut(target.packageName(), target.shortcutId, null, null, user)
            component != null && user == android.os.Process.myUserHandle() ->
                context.startActivity(Intent().setComponent(component).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            component != null -> apps.startMainActivity(component, user, null, null)
        }
    } catch (_: Exception) {
        Toast.makeText(context, "无法预览此目标，应用可能限制外部打开", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun TargetIconAction(
    description: String,
    imageVector: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(description) } },
        state = rememberTooltipState(),
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(48.dp).semantics { contentDescription = description },
            minWidth = 48.dp,
            minHeight = 48.dp,
        ) {
            Icon(
                imageVector = imageVector,
                contentDescription = null,
                tint = if (enabled) MiuixTheme.colorScheme.onSurface
                    else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

private suspend fun loadPickerRows(context: Context, store: ConfigStore): List<GestureTargetRow> {
    val pm = context.packageManager
    val rows = LinkedHashMap<String, GestureTargetRow>()
    val iconSizePx = (44f * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
    listOf(AppTarget.moreApps(), AppTarget.regionOcr()).forEach { target ->
        rows[targetKey(target)] = builtInRow(context, target, iconSizePx)
    }
    @Suppress("DEPRECATION")
    val launcherActivities = pm.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0,
    )
    launcherActivities.forEach { result ->
        val info = result.activityInfo ?: return@forEach
        if (info.packageName == context.packageName) return@forEach
        val component = ComponentName(info.packageName, info.name)
        val target = AppTarget(component.flattenToString())
        val (label, labelIssue) = try {
            (result.loadLabel(pm)?.toString()?.takeIf(String::isNotBlank) ?: info.packageName) to null
        } catch (_: Resources.NotFoundException) {
            info.packageName to "名称资源不可用"
        }
        val (icon, iconIssue) = try {
            drawableToBitmap(result.loadIcon(pm), iconSizePx) to null
        } catch (_: Resources.NotFoundException) {
            null to "图标资源不可用"
        }
        rows[targetKey(target)] = GestureTargetRow(
            target = target,
            label = label,
            summary = info.packageName + (labelIssue?.let { " · $it" } ?: "") +
                (iconIssue?.let { " · $it" } ?: ""),
            icon = icon,
            systemApp = isSystemApp(info.applicationInfo),
        )
    }
    store.getActivityCatalog().forEach { activity ->
        val component = ComponentName.unflattenFromString(activity.component) ?: return@forEach
        val target = AppTarget(activity.component, activity.userId)
        if (rows.containsKey(targetKey(target))) return@forEach
        val (icon, iconIssue) = try {
            drawableToBitmap(pm.getApplicationIcon(component.packageName), iconSizePx) to null
        } catch (_: PackageManager.NameNotFoundException) {
            null to "双开应用已卸载"
        } catch (_: SecurityException) {
            null to "系统未开放双开应用图标"
        } catch (_: Resources.NotFoundException) {
            null to "图标资源不可用"
        }
        rows[targetKey(target)] = GestureTargetRow(
            target, activity.label,
            "${component.packageName} · 双开" + (iconIssue?.let { " · $it" } ?: ""), icon,
        )
    }
    appendShortcuts(context, store, rows, iconSizePx)
    return rows.values.sortedWith(compareBy(Collator.getInstance(Locale.CHINA)) { it.label })
}

private fun appendShortcuts(
    context: Context,
    store: ConfigStore,
    rows: MutableMap<String, GestureTargetRow>,
    iconSizePx: Int,
) {
    store.getShortcutCatalog().forEach { shortcut ->
        val target = if (shortcut.launcherShortcut) {
            AppTarget.launcherShortcut(shortcut.packageName, shortcut.shortcutId,
                shortcut.label, shortcut.intentUri, shortcut.userId)
        } else AppTarget.shortcut(
            shortcut.packageName, shortcut.shortcutId, shortcut.label, shortcut.userId,
        )
        val (icon, iconIssue) = try {
            drawableToBitmap(ShortcutIconLoader.load(
                context, shortcut.packageName, shortcut.shortcutId, shortcut.userId,
            ), iconSizePx) to null
        } catch (_: PackageManager.NameNotFoundException) {
            null to "快捷方式所属应用已卸载"
        } catch (_: Resources.NotFoundException) {
            null to "快捷方式图标资源不可用"
        }
        rows[targetKey(target)] = GestureTargetRow(
            target,
            shortcut.label,
            shortcut.packageName +
                (if (shortcut.launcherShortcut) " · 桌面快捷方式" else " · 快捷方式") +
                (iconIssue?.let { " · $it" } ?: ""),
            icon,
        )
    }
}

private fun loadSavedTargetRows(
    context: Context,
    store: ConfigStore,
    targets: List<AppTarget>,
): List<GestureTargetRow> {
    val pm = context.packageManager
    val shortcuts = HashMap<String, GestureTargetRow>()
    val iconSizePx = (44f * context.resources.displayMetrics.density).roundToInt().coerceAtLeast(1)
    appendShortcuts(context, store, shortcuts, iconSizePx)
    return targets.map { target ->
        shortcuts[targetKey(target)]?.let { return@map it }
        if (target.isBuiltIn) return@map builtInRow(context, target, iconSizePx)
        val component = target.componentName()
        val packageName = target.packageName()
        val label: String
        val icon: Bitmap?
        var status = targetSummary(target)
        var systemApp = false
        if (component != null) {
            var activityIssue: String? = null
            val resolved = try {
                pm.getActivityInfo(component, 0)
            } catch (_: PackageManager.NameNotFoundException) {
                activityIssue = "应用活动已卸载"
                null
            } catch (_: SecurityException) {
                activityIssue = "系统未开放此应用活动"
                null
            }
            systemApp = isSystemApp(resolved?.applicationInfo)
            if (target.userId == 0 && pm.getLaunchIntentForPackage(packageName)?.component != component) {
                status = target.component
            }
            label = if (resolved == null) packageName else try {
                resolved.loadLabel(pm)?.toString() ?: packageName
            } catch (_: Resources.NotFoundException) {
                status += " · 名称资源不可用"
                packageName
            }
            icon = if (resolved == null) {
                status += " · ${activityIssue ?: "应用活动不可用"}"
                null
            } else try {
                drawableToBitmap(resolved.loadIcon(pm), iconSizePx)
            } catch (_: Resources.NotFoundException) {
                status += " · 图标资源不可用"
                null
            }
        } else {
            label = target.shortcutLabel.ifBlank { packageName }
            icon = null
            status += " · 快捷方式不在当前目录"
        }
        GestureTargetRow(target, label, status, icon, systemApp)
    }
}

private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
    return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).also { bitmap ->
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
    }
}

private fun isSystemApp(info: ApplicationInfo?): Boolean = info != null &&
    (info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0

private fun readTargets(store: ConfigStore, group: String): List<AppTarget> = when (group) {
    "honeycomb" -> store.honeycombTargets
    else -> store.targets
}

private fun maximumFor(store: ConfigStore, group: String): Int {
    val prefs = store.preferences()
    return when (group) {
        "honeycomb" -> prefs.getInt(ConfigContract.KEY_HONEYCOMB_MAX_TARGETS,
            ConfigContract.DEFAULT_HONEYCOMB_MAX_TARGETS)
        else -> prefs.getInt(ConfigContract.KEY_FAN_MAX_TARGETS,
            ConfigContract.DEFAULT_FAN_MAX_TARGETS)
    }
}

private fun saveTargets(
    context: Context,
    store: ConfigStore?,
    group: String,
    targets: List<AppTarget>,
    pageData: GestureTargetPageData?,
    onDataChanged: (GestureTargetPageData?) -> Unit,
) {
    val configStore = store ?: return
    when (group) {
        "honeycomb" -> configStore.setHoneycombTargets(targets)
        else -> configStore.setTargets(targets)
    }
    onDataChanged(pageData?.copy(rows = mergeRows(pageData.rows, targets)))
    showGestureConfigSaved(context)
}

private fun mergeRows(rows: List<GestureTargetRow>, targets: List<AppTarget>): List<GestureTargetRow> {
    val byKey = rows.associateBy { targetKey(it.target) }
    return targets.map { target -> byKey[targetKey(target)] ?: fallbackRow(target) }
}

private fun builtInRow(context: Context, target: AppTarget, iconSizePx: Int): GestureTargetRow {
    val icon = target.builtInIconResource()
    return fallbackRow(target).copy(icon = drawableToBitmap(context.getDrawable(icon)!!, iconSizePx))
}

private fun fallbackRow(target: AppTarget) = GestureTargetRow(
    target,
    target.shortcutLabel.ifBlank { target.packageName() },
    when {
        target.isMoreApps -> "打开可搜索的完整应用目录"
        target.isRegionOcr -> "识别当前屏幕上的文字"
        else -> targetSummary(target)
    },
    null,
)

private fun targetSummary(target: AppTarget): String = when {
    target.isShortcut -> target.packageName() + if (target.isLauncherShortcut) " · 桌面快捷方式" else " · 快捷方式"
    target.userId != 0 -> target.packageName() + " · 双开"
    else -> target.packageName()
}

private fun targetKey(target: AppTarget): String = target.toJson().toString()

@Composable
private fun TargetIcon(row: GestureTargetRow, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val bitmap = row.icon
    if (bitmap != null) {
        Image(bitmap = bitmap.asImageBitmap(), contentDescription = null,
            modifier = modifier.size(size))
    } else {
        Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
            Text(row.label.firstOrNull()?.toString() ?: "?", color = MiuixTheme.colorScheme.primary)
        }
    }
}
