package com.recall.app.ui.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.util.UUID
import java.util.WeakHashMap

/**
 * Reference-counted coordinator for [WindowManager.LayoutParams.FLAG_SECURE].
 * Multiple screens and the App Lock overlay can independently request screenshot/Recents
 * privacy without clobbering each other when one releases.
 */
object WindowSecureCoordinator {
    private val locks = WeakHashMap<Window, MutableSet<String>>()

    @Synchronized
    fun acquire(window: Window?, token: String) {
        if (window == null) return
        val tokens = locks.getOrPut(window) { mutableSetOf() }
        val wasEmpty = tokens.isEmpty()
        tokens.add(token)
        if (wasEmpty) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    @Synchronized
    fun release(window: Window?, token: String) {
        if (window == null) return
        val tokens = locks[window] ?: return
        tokens.remove(token)
        if (tokens.isEmpty()) {
            locks.remove(window)
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}

private tailrec fun Context.findSecureHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findSecureHostActivity()
    else -> null
}

/**
 * Dynamically applies [WindowManager.LayoutParams.FLAG_SECURE] to the host [Activity] window
 * while [isSecure] is true, and releases this caller's hold when [isSecure] becomes false
 * or when the composable leaves the composition.
 *
 * Keeps previews private in Android Recent Apps for sensitive screens (Passwords, Your Cards,
 * locked collections, and App Lock) without forcing a re-unlock on Recents.
 */
@Composable
fun SecureFlagEffect(isSecure: Boolean) {
    val context = LocalContext.current
    val token = remember { "secure-effect-${UUID.randomUUID()}" }
    DisposableEffect(context, isSecure, token) {
        val window = context.findSecureHostActivity()?.window
        if (isSecure) {
            WindowSecureCoordinator.acquire(window, token)
        } else {
            WindowSecureCoordinator.release(window, token)
        }
        onDispose {
            WindowSecureCoordinator.release(window, token)
        }
    }
}
