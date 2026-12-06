package com.recall.app.floating

import android.content.Context
import android.content.Intent
import android.os.IBinder

/**
 * Backward compatibility stub for FloatingBubbleService delegating to [CasperService].
 */
class FloatingBubbleService : android.app.Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        CasperService.start(this)
        stopSelf()
        return START_NOT_STICKY
    }

    companion object {
        const val CHANNEL_ID = CasperService.CHANNEL_ID
        const val NOTIFICATION_ID = CasperService.NOTIFICATION_ID
        const val ACTION_STOP = CasperService.ACTION_STOP
        const val ACTION_TURN_OFF = CasperService.ACTION_TURN_OFF
        const val ACTION_EXPAND = CasperService.ACTION_EXPAND

        fun start(context: Context) {
            CasperService.start(context)
        }

        fun stop(context: Context) {
            CasperService.stop(context)
        }
    }
}
