package com.leaf.hyperdragshare.codex

import android.content.Context
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay

/** Hosts HyperBack's existing View pages in MMGG's Navigation 3 display. */
class StockSettingsNavigation(context: Context, onBack: Runnable) {
    companion object {
        @JvmStatic
        fun gesturePage(context: Context, controls: GestureControls, close: Runnable): View = ComposeView(context).apply {
            setContent {
                CompositionLocalProvider(LocalHyperBackGestureStyle provides true, LocalGestureControls provides controls) {
                    DragShareSettingsApp(context.applicationContext, openGestures = true,
                        closeEmbedded = close::run)
                }
            }
        }
    }

    private class Sheet(view: View) : NavKey {
        var content by mutableStateOf(view)
    }

    private val sheets = mutableStateListOf<Sheet>()

    val view = ComposeView(context).apply {
        setContent {
            if (sheets.isNotEmpty()) {
                val provider = remember {
                    entryProvider<NavKey> {
                        entry<Sheet> { sheet ->
                            val page = sheet.content
                            key(page) {
                                AndroidView(
                                    factory = {
                                        (page.parent as? ViewGroup)?.removeView(page)
                                        page
                                    },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
                val entries = rememberDecoratedNavEntries(
                    backStack = sheets,
                    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                    entryProvider = provider,
                )
                NavDisplay(entries = entries, modifier = Modifier.fillMaxSize(), onBack = onBack::run)
            }
        }
    }

    val depth: Int get() = sheets.size

    fun show(page: View, direction: Int) {
        when {
            sheets.isEmpty() || direction > 0 -> sheets.add(Sheet(page))
            direction < 0 && sheets.size > 1 -> {
                sheets[sheets.lastIndex - 1].content = page
                sheets.removeAt(sheets.lastIndex)
            }
            else -> sheets.last().content = page
        }
    }
}
