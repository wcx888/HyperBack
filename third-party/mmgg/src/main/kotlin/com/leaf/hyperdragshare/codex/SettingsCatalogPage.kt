package com.leaf.hyperdragshare.codex

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.ExpandLess
import top.yukonga.miuix.kmp.icon.extended.ExpandMore
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SettingsHomePage(
    context: Context,
    directory: List<SettingEntry>,
    query: String,
    onQueryChange: (String) -> Unit,
    homeListState: LazyListState,
    searchListState: LazyListState,
    topAppBarState: TopAppBarState,
    isCurrent: Boolean,
    activation: ActivationMonitorState,
    onOpenDiagnostics: () -> Unit,
    onOpenModule: (SettingModule) -> Unit,
    onOpenResult: (SettingEntry) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior(state = topAppBarState)
    val focus = LocalFocusManager.current
    val searching = query.isNotBlank()
    BackHandler(enabled = isCurrent && searching) {
        focus.clearFocus()
        onQueryChange("")
    }
    val results = if (searching) directory.filter { it.matches(query) } else emptyList()
    Scaffold(topBar = {
        SmallTopAppBar(title = "MMGG", scrollBehavior = scrollBehavior)
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SearchBar(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                inputField = {
                    InputField(query = query, onQueryChange = onQueryChange,
                        onSearch = { focus.clearFocus() }, expanded = false,
                        onExpandedChange = {}, label = "搜索全部设置",
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { onQueryChange("") }) {
                                Icon(MiuixIcons.Close, contentDescription = "清除搜索", modifier = Modifier.size(22.dp))
                            }
                        })
                }, expanded = false, onExpandedChange = {},
            ) {}
            LazyColumn(
                state = if (searching) searchListState else homeListState,
                modifier = Modifier.weight(1f).fillMaxWidth().nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (searching) {
                    item("search-count") {
                        SmallTitle(if (results.isEmpty()) "没有找到相关设置" else "找到 ${results.size} 项设置")
                    }
                    items(results, key = { it.id }) { entry ->
                        Card(Modifier.padding(horizontal = 12.dp)) {
                            SettingsNavigationPreference(entry.title,
                                entry.location,
                                entry.icon,
                                onClick = { focus.clearFocus(); onOpenResult(entry) })
                            if (!entry.enabled && entry.prerequisite != null) Text(entry.prerequisite,
                                modifier = Modifier.padding(start = 54.dp, end = 16.dp, bottom = 12.dp),
                                fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }
                    }
                } else {
                    item("status") {
                        ActivationStatusCard(
                            monitor = activation,
                            onOpenDiagnostics = onOpenDiagnostics,
                        )
                    }
                    item("modules") {
                        SmallTitle("功能")
                        Card(Modifier.padding(horizontal = 12.dp)) {
                            for (module in SettingModule.entries) {
                                if (module == SettingModule.GENERAL) continue
                                SettingsNavigationPreference(
                                    title = module.title,
                                    summary = when (module) {
                                        SettingModule.GESTURES -> "底角斜滑与蜂巢"
                                        SettingModule.COPY_DIRECT -> "复制卡片与浏览器"
                                        else -> null
                                    },
                                    icon = module.icon,
                                    onClick = { focus.clearFocus(); onOpenModule(module) },
                                )
                            }
                        }
                    }
                    item("general") {
                        Card(Modifier.padding(horizontal = 12.dp)) {
                            SettingsNavigationPreference(SettingModule.GENERAL.title,
                                "权限、主题与重启", SettingModule.GENERAL.icon,
                                onClick = { focus.clearFocus(); onOpenModule(SettingModule.GENERAL) })
                        }
                    }
                }
            }
        }
        FirstRunGuide(context, onOpenDiagnostics = onOpenDiagnostics)
    }
}

@Composable
internal fun SettingsModulePage(
    module: SettingModule,
    entries: List<SettingEntry>,
    focusId: String?,
    scrollPositions: SettingsScrollPositionStore,
    gestureCategory: String? = null,
    onGestureOpen: (String) -> Unit = {},
    onBack: () -> Unit,
) {
    if (module == SettingModule.GESTURES) {
        GestureSettingsModulePage(entries, focusId, scrollPositions, gestureCategory,
            onGestureOpen, onBack)
    } else {
        StandardSettingsModulePage(module, entries, focusId, scrollPositions, onBack)
    }
}

@Composable
private fun StandardSettingsModulePage(
    module: SettingModule,
    entries: List<SettingEntry>,
    focusId: String?,
    scrollPositions: SettingsScrollPositionStore,
    onBack: () -> Unit,
) {
    val listState = rememberSettingsListState(scrollPositions, settingsModuleListKey(module))
    val scrollBehavior = MiuixScrollBehavior()
    // Keep inactive parameters out of the normal page; search can still reveal one
    // with its prerequisite instead of enabling the feature on the user's behalf.
    val visibleEntries = entries.filter { it.enabled || it.prerequisite == null || it.id == focusId }
    val groups = visibleEntries.groupBy { it.group }
    var collapsedGroups by rememberSaveable(module) {
        mutableStateOf(defaultCollapsedSettingGroups(module).toList())
    }
    // Headers and rows share the same flattened order used by LazyColumn.
    val rowKeys = settingEntryListKeys(visibleEntries, collapsedGroups.toSet())
    val focusTarget = settingsFocusTarget(rowKeys, focusId)
    var focusHandled by rememberSaveable(module, focusId) { mutableStateOf(false) }
    var highlighted by rememberSaveable(module, focusId) { mutableStateOf(focusId) }
    LaunchedEffect(focusId, collapsedGroups) {
        val focusGroup = visibleEntries.firstOrNull { it.id == focusId }?.group ?: return@LaunchedEffect
        if (focusGroup in collapsedGroups) {
            collapsedGroups = collapsedGroups - focusGroup
            return@LaunchedEffect
        }
        if (focusId != null && !focusHandled) {
            val index = focusTarget.index ?: error("Setting is no longer registered: $focusId")
            listState.scrollToItem(index)
            focusHandled = true
            delay(1800)
            highlighted = null
        }
    }
    Scaffold(topBar = {
        TopAppBar(title = module.title, largeTitle = module.title, scrollBehavior = scrollBehavior,
            navigationIcon = { IconButton(onClick = onBack) {
                Icon(MiuixIcons.Back, contentDescription = "返回", modifier = Modifier.size(24.dp))
            } })
    }) { padding ->
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding() + 20.dp),
        ) {
            groups.forEach { (group, rows) ->
                item("group:$group") {
                    val expanded = group !in collapsedGroups
                    Row(Modifier
                        .fillMaxWidth()
                        .clickable { collapsedGroups = if (expanded) collapsedGroups + group else collapsedGroups - group }
                        .padding(start = 28.dp, end = 20.dp, top = 12.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(settingGroupIcon(module, group), contentDescription = null,
                            tint = MiuixTheme.colorScheme.onBackgroundVariant, modifier = Modifier.size(18.dp))
                        SmallTitle(group, insideMargin = PaddingValues(start = 8.dp))
                        Spacer(Modifier.weight(1f))
                        Icon(
                            if (expanded) MiuixIcons.ExpandLess else MiuixIcons.ExpandMore,
                            contentDescription = if (expanded) "收起" else "展开",
                            tint = MiuixTheme.colorScheme.onBackgroundVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                if (group !in collapsedGroups) {
                    items(rows, key = { it.id }) { entry ->
                        Card(Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                            Column(Modifier.background(if (highlighted == entry.id)
                                MiuixTheme.colorScheme.primary.copy(alpha = .14f)
                                else MiuixTheme.colorScheme.surfaceContainer)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(entry.icon, contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions.copy(alpha = if (entry.enabled) 1f else .4f),
                                        modifier = Modifier.padding(start = 16.dp).size(22.dp))
                                    Box(Modifier.weight(1f)) { entry.content(entry.enabled) }
                                }
                                if (!entry.enabled && entry.prerequisite != null) Text(entry.prerequisite,
                                    modifier = Modifier.padding(start = 54.dp, end = 16.dp, bottom = 12.dp),
                                    fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureSettingsModulePage(
    entries: List<SettingEntry>,
    focusId: String?,
    scrollPositions: SettingsScrollPositionStore,
    categoryId: String?,
    onGestureOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    val categories = GESTURE_SETTING_CATEGORIES
    var focusHandled by rememberSaveable(focusId) { mutableStateOf(false) }
    var highlighted by rememberSaveable(focusId) { mutableStateOf(focusId) }
    val stateHolder = rememberSaveableStateHolder()
    val rootListState = rememberSettingsListState(scrollPositions, GESTURE_CATEGORIES_LIST_KEY)
    val embedded = LocalHyperBackGestureStyle.current

    val category = categories.firstOrNull { it.id == categoryId }
    val scrollBehavior = MiuixScrollBehavior()
    GestureSheet {
        Scaffold(containerColor = if (embedded) Color.Transparent else MiuixTheme.colorScheme.background,
            topBar = {
            if (embedded) {
                Text(category?.title ?: SettingModule.GESTURES.title,
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(start=20.dp, end=20.dp, top=20.dp, bottom=12.dp),
                    fontSize=30.sp, lineHeight=38.sp, color=Color(0xff161619),
                    fontWeight=androidx.compose.ui.text.font.FontWeight.Medium)
            } else TopAppBar(title = if (category == null) SettingModule.GESTURES.title else category.title,
                        color = gestureTopBarColor(),
                largeTitle = if (category == null) SettingModule.GESTURES.title else category.title,
                scrollBehavior = scrollBehavior,
                navigationIcon = { IconButton(onClick = onBack) {
                    Icon(MiuixIcons.Back, contentDescription = "返回", modifier = Modifier.size(24.dp))
                } })
        }) { padding ->
            if (category == null) {
                LazyColumn(state = rootListState, modifier = Modifier.fillMaxSize()
                    .padding(top = padding.calculateTopPadding()).clipToBounds()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (embedded) {
                        val groups = listOf("基础设置" to categories.take(1), "手势操作" to categories.drop(1).take(2),
                            "启动与显示" to categories.drop(3))
                        groups.forEach { (heading, links) ->
                            if (links.isNotEmpty()) item(key=heading) {
                                Column(Modifier.fillMaxWidth().padding(horizontal=20.dp)) {
                                    Text(heading, Modifier.padding(start=12.dp, top=12.dp, bottom=8.dp),
                                        fontSize=14.sp, color=Color(0xff717179))
                                    GestureCard(Modifier.fillMaxWidth().padding(vertical=1.dp)) {
                                        Column(Modifier.padding(4.dp)) {
                                            links.forEach { link ->
                                                Row(Modifier.fillMaxWidth().clickable { onGestureOpen(link.id) }
                                                    .heightIn(min=62.dp).padding(horizontal=16.dp, vertical=8.dp),
                                                    verticalAlignment=Alignment.CenterVertically) {
                                                    Column(Modifier.weight(1f)) {
                                                        Text(link.title, fontSize=16.sp, color=Color(0xff161619),
                                                            fontWeight=androidx.compose.ui.text.font.FontWeight.Medium)
                                                        Text(link.summary, Modifier.padding(top=2.dp), fontSize=14.sp,
                                                            lineHeight=20.sp, color=Color(0xff787880))
                                                    }
                                                    androidx.compose.foundation.Canvas(Modifier.size(18.dp)) {
                                                        val path=androidx.compose.ui.graphics.Path().apply {
                                                            moveTo(size.width*.36f,size.height*.22f)
                                                            lineTo(size.width*.64f,size.height*.5f)
                                                            lineTo(size.width*.36f,size.height*.78f)
                                                        }
                                                        drawPath(path,Color(0xffa2a2aa),style=androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx()))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else items(categories, key = { it.id }) { item ->
                        GestureCard(Modifier.padding(horizontal = 12.dp)) {
                            SettingsNavigationPreference(
                                item.title,
                                item.summary,
                                settingGroupIcon(SettingModule.GESTURES, item.title),
                                onClick = { onGestureOpen(item.id) },
                            )
                        }
                    }
                }
            } else {
                val categoryEntries = entriesForGestureCategory(entries, category)
                    .filter { it.enabled || it.prerequisite == null || it.id == focusId }
                var collapsedGroups by rememberSaveable(category.id) {
                    mutableStateOf(emptyList<String>())
                }
                stateHolder.SaveableStateProvider(category.id) {
                    val listState = rememberSettingsListState(scrollPositions, gestureCategoryListKey(category.id))
                    LaunchedEffect(focusId, category.id, collapsedGroups) {
                        val focusGroup = categoryEntries.firstOrNull { it.id == focusId }?.group ?: return@LaunchedEffect
                        if (focusGroup in collapsedGroups) {
                            collapsedGroups = collapsedGroups - focusGroup
                            return@LaunchedEffect
                        }
                        if (!focusHandled && focusId != null) {
                            val index = settingEntryListIndex(categoryEntries, focusId, collapsedGroups.toSet())
                            if (index != null) listState.scrollToItem(index)
                            focusHandled = true
                            delay(1800)
                            highlighted = null
                        }
                    }
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()
                        .padding(top = padding.calculateTopPadding()).clipToBounds()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 20.dp),
                    ) {
                        categoryEntries.groupBy { it.group }.forEach { (group, rows) ->
                            item("group:$group") {
                                val expanded = group !in collapsedGroups
                                Row(Modifier
                                    .fillMaxWidth()
                                    .clickable { collapsedGroups = if (expanded) collapsedGroups + group else collapsedGroups - group }
                                    .padding(start = 28.dp, end = 20.dp, top = 12.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Icon(settingGroupIcon(SettingModule.GESTURES, group), contentDescription = null,
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant, modifier = Modifier.size(18.dp))
                                    SmallTitle(group, insideMargin = PaddingValues(start = 8.dp))
                                    Spacer(Modifier.weight(1f))
                                    Icon(
                                        if (expanded) MiuixIcons.ExpandLess else MiuixIcons.ExpandMore,
                                        contentDescription = if (expanded) "收起" else "展开",
                                        tint = MiuixTheme.colorScheme.onBackgroundVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            if (group !in collapsedGroups) {
                                items(rows, key = { it.id }) { entry ->
                                    GestureCard(Modifier.padding(horizontal = if (embedded) 20.dp else 12.dp, vertical = if (embedded) 5.dp else 2.dp)) {
                                        Column(Modifier.background(if (highlighted == entry.id)
                                            MiuixTheme.colorScheme.primary.copy(alpha = .14f)
                                            else if (embedded) Color.Transparent else MiuixTheme.colorScheme.surfaceContainer)) {
                                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                                if (!embedded) Icon(entry.icon, contentDescription = null,
                                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions.copy(alpha = if (entry.enabled) 1f else .4f),
                                                    modifier = Modifier.padding(start = 16.dp).size(22.dp))
                                                Box(Modifier.weight(1f)) { entry.content(entry.enabled) }
                                            }
                                            if (!entry.enabled && entry.prerequisite != null) Text(entry.prerequisite,
                                                modifier = Modifier.padding(start = if (embedded) 16.dp else 54.dp, end = 16.dp, bottom = 12.dp),
                                                fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberSettingsListState(
    positions: SettingsScrollPositionStore,
    key: String,
): LazyListState {
    val state = remember(positions, key) { positions.createListState(key) }
    DisposableEffect(positions, key, state) {
        onDispose { positions.save(key, state) }
    }
    LaunchedEffect(positions, key, state) {
        snapshotFlow { state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset }
            .distinctUntilChanged()
            .collect { (index, offset) -> positions.save(key, index, offset) }
    }
    return state
}
