package com.example.ui.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.WeakHashMap

/**
 * Pure reference-counted registry so multiple video players inside a VerticalPager
 * never overwrite each other's FLAG_KEEP_SCREEN_ON state.
 */
class KeepScreenOnRegistry {
    private val holdersByScope = WeakHashMap<Any, MutableSet<Any>>()

    @Synchronized
    fun update(scope: Any, holder: Any, keepOn: Boolean): Boolean {
        val holders = holdersByScope.getOrPut(scope) { mutableSetOf() }
        if (keepOn) {
            holders.add(holder)
        } else {
            holders.remove(holder)
        }
        val shouldKeepOn = holders.isNotEmpty()
        if (!shouldKeepOn) {
            holdersByScope.remove(scope)
        }
        return shouldKeepOn
    }

    @Synchronized
    fun isKeepOn(scope: Any): Boolean = holdersByScope[scope]?.isNotEmpty() == true
}

private val appKeepScreenOnRegistry = KeepScreenOnRegistry()

private fun Context.findHostActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

/**
 * Keeps the screen awake with [WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON]
 * while [enabled] is true, and clears it immediately when paused or disposed.
 * Uses zero extra permissions (no WAKE_LOCK needed).
 */
@Composable
fun KeepScreenOnEffect(enabled: Boolean) {
    val context = LocalContext.current
    val window: Window? = remember(context) { context.findHostActivity()?.window }
    val holder = remember { Any() }

    DisposableEffect(window, holder, enabled) {
        if (window != null) {
            val shouldKeepOn = appKeepScreenOnRegistry.update(window, holder, enabled)
            runCatching {
                if (shouldKeepOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
        onDispose {
            if (window != null) {
                val shouldKeepOn = appKeepScreenOnRegistry.update(window, holder, false)
                if (!shouldKeepOn) {
                    runCatching {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }
        }
    }
}
