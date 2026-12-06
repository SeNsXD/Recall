package com.recall.app.floating

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.recall.app.ui.theme.RecallTheme

/**
 * Transparent activity behind Casper's screen recording button.
 *
 * It either records full screen or shows an area selector overlay before requesting
 * Android's screen capture permission. Once approved, the actual recording and corner
 * floating timer overlay run in [CasperRecordService].
 */
class CasperRecordActivity : ComponentActivity() {

    private var handedOff = false
    private var selecting by mutableStateOf(false)
    private var cropRect: IntArray? = null

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) {
            Toast.makeText(this, "Screen recording cancelled", Toast.LENGTH_SHORT).show()
            finish()
            return@registerForActivityResult
        }
        handedOff = true
        ContextCompat.startForegroundService(
            this,
            Intent(this, CasperRecordService::class.java)
                .setAction(CasperRecordService.ACTION_START)
                .putExtra(CasperRecordService.EXTRA_RESULT_CODE, result.resultCode)
                .putExtra(CasperRecordService.EXTRA_RESULT_DATA, data)
                .apply { cropRect?.let { putExtra(CasperRecordService.EXTRA_CROP, it) } }
        )
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            finish()
            return
        }
        if (intent.getBooleanExtra(EXTRA_REGION, false)) {
            selecting = true
            setContent {
                RecallTheme {
                    if (selecting) {
                        RegionSelectOverlay(
                            onCancel = { finish() },
                            confirmLabel = "Record area",
                            onConfirm = { left, top, right, bottom ->
                                cropRect = intArrayOf(left, top, right, bottom)
                                selecting = false
                                window.decorView.postDelayed({ requestProjection() }, 120)
                            }
                        )
                    }
                }
            }
        } else {
            requestProjection()
        }
    }

    private fun requestProjection() {
        if (isFinishing || isDestroyed) return
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val intent = if (Build.VERSION.SDK_INT >= 34) {
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        projectionLauncher.launch(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!handedOff) {
            CasperService.setHiddenForCapture(false)
            sendBroadcast(Intent(CasperCaptureActivity.ACTION_CAPTURE_FINISHED).setPackage(packageName))
        }
    }

    companion object {
        const val EXTRA_REGION = "casper_record_region"
    }
}
