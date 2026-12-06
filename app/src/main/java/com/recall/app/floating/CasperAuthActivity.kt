package com.recall.app.floating

import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import com.recall.app.ui.components.AuthHelper

/**
 * Invisible activity that shows the fingerprint / device-lock prompt when someone opens a locked
 * Library card from Casper. Casper itself is an overlay service, so it can't show the system
 * prompt on its own. The result goes back to Casper through [pending].
 */
class CasperAuthActivity : FragmentActivity() {

    private var finished = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            // Recreated (e.g. rotation) while the prompt was up: treat as cancelled.
            complete(false)
            return
        }
        AuthHelper.authenticate(
            activity = this,
            title = "Open locked card",
            subtitle = "Scan your fingerprint to continue"
        ) { ok -> complete(ok) }
    }

    private fun complete(granted: Boolean) {
        if (finished) return
        finished = true
        val callback = pending
        pending = null
        callback?.invoke(granted)
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        super.onDestroy()
        // Closed some other way (e.g. system dismissed it): report as not unlocked.
        if (!finished) complete(false)
    }

    companion object {
        /** Set by [CasperService] right before launching; called once on the main thread. */
        @Volatile
        var pending: ((Boolean) -> Unit)? = null
    }
}
