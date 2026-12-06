package com.recall.app.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

private fun dialogWindow(view: View) =
    ((view as? DialogWindowProvider) ?: (view.parent as? DialogWindowProvider))?.window

/**
 * Call once inside a full-screen Dialog. Lets the window use the whole screen, including the notch / status bar
 * area. Without this the window can start below the status bar and its bottom runs past the screen edge,
 * which pushed bottom buttons out of view.
 */
@Composable
internal fun FullScreenDialogWindow() {
    val view = LocalView.current
    SideEffect {
        val window = dialogWindow(view) ?: return@SideEffect
        val lp = window.attributes
        if (lp.layoutInDisplayCutoutMode != WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            window.attributes = lp
        }
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
    }
}

/** Where the dialog window really sits, plus the real bar sizes, all in pixels. */
private data class Frame(val top: Int, val bottom: Int, val statusH: Int, val navH: Int, val screenTop: Int, val screenBottom: Int)

private fun measure(view: View, context: Context): Frame {
    val loc = IntArray(2)
    view.getLocationOnScreen(loc)
    var c: Context = context
    while (c is ContextWrapper && c !is Activity) c = c.baseContext
    val activity = c as? Activity
    val types = WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
    val bars = activity?.let { ViewCompat.getRootWindowInsets(it.window.decorView)?.getInsets(types) }
    val bounds = activity?.windowManager?.currentWindowMetrics?.bounds
    return Frame(
        top = loc[1], bottom = loc[1] + view.height,
        statusH = bars?.top ?: 0, navH = bars?.bottom ?: 0,
        screenTop = bounds?.top ?: 0, screenBottom = bounds?.bottom ?: (loc[1] + view.height),
    )
}

/** Top and bottom padding that keeps content on screen, whatever the dialog window's size or position. */
internal class DialogBars(val top: Dp, val bottom: Dp, val ime: Dp)

@Composable
internal fun rememberDialogBars(): DialogBars {
    val view = LocalView.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val imePx = WindowInsets.ime.getBottom(density)
    var frame by remember { mutableStateOf(measure(view, context)) }
    DisposableEffect(view) {
        val update = { val next = measure(view, context); if (next != frame) frame = next }
        val listener = ViewTreeObserver.OnGlobalLayoutListener { update() }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        update()
        onDispose { if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    val f = frame
    // How far the window's top edge sits inside the status bar / notch, and how far its bottom reaches into the nav bar or off screen.
    val topPx = maxOf(0, f.screenTop + f.statusH - f.top)
    val navPx = maxOf(0, f.bottom - (f.screenBottom - f.navH))
    val overflowPx = maxOf(0, f.bottom - f.screenBottom)
    val bottomPx = maxOf(navPx, imePx + overflowPx)
    return with(density) { DialogBars(topPx.toDp(), bottomPx.toDp(), imePx.toDp()) }
}

/** Keeps content below the status bar inside a full-screen dialog. */
@Composable
internal fun Modifier.dialogStatusBarsPadding(): Modifier = padding(top = rememberDialogBars().top)

/** Keeps content above the navigation bar inside a full-screen dialog. */
@Composable
internal fun Modifier.dialogNavigationBarsPadding(): Modifier = padding(bottom = rememberDialogBars().bottom)

/** Both bars at once. */
@Composable
internal fun Modifier.dialogSystemBarsPadding(): Modifier {
    val bars = rememberDialogBars()
    return padding(top = bars.top, bottom = bars.bottom)
}

/** Status bar on top; at the bottom the navigation bar, or the keyboard while it is open (whichever is taller). */
@Composable
internal fun Modifier.dialogBarsAndImePadding(): Modifier {
    val bars = rememberDialogBars()
    return padding(top = bars.top, bottom = bars.bottom)
}
