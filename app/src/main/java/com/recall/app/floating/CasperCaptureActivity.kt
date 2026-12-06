package com.recall.app.floating

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallTheme
import kotlin.math.max
import kotlin.math.min

/**
 * Invisible activity behind Casper's screenshot button.
 *
 * The selected gesture either captures the full screen or opens an area selector before the prompt.
 *
 * The prompt only offers "Entire screen" (Android 14+), and the approval works for one capture only,
 * so it appears every time. After approval [CasperCaptureService] grabs a single frame (cropped to the
 * selected area if there is one) and the result goes to [CasperShotResultActivity], where you choose
 * Save to Snap Text or Extract text. Casper's own overlay is hidden meanwhile so it isn't in the picture.
 */
class CasperCaptureActivity : ComponentActivity() {

    private var handedOff = false
    private var selecting by mutableStateOf(false)
    private var cropRect: IntArray? = null

    private val projectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode != Activity.RESULT_OK || data == null) {
            Toast.makeText(this, "Screenshot cancelled", Toast.LENGTH_SHORT).show()
            finish()
            return@registerForActivityResult
        }
        CasperCaptureService.listener = { uri -> onCaptureResult(uri) }
        ContextCompat.startForegroundService(
            this,
            Intent(this, CasperCaptureService::class.java)
                .putExtra(CasperCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                .putExtra(CasperCaptureService.EXTRA_RESULT_DATA, data)
                .apply { cropRect?.let { putExtra(CasperCaptureService.EXTRA_CROP, it) } }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            // Recreated (e.g. rotation) while the prompt was up: treat as cancelled.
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
                            onConfirm = { left, top, right, bottom ->
                                cropRect = intArrayOf(left, top, right, bottom)
                                selecting = false
                                // Let the selection UI disappear before the prompt shows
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
            // Entire screen only: no "share one app" choice
            manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            manager.createScreenCaptureIntent()
        }
        projectionLauncher.launch(intent)
    }

    private fun onCaptureResult(uri: Uri?) {
        if (isFinishing || isDestroyed) return
        if (uri == null) {
            Toast.makeText(this, "Couldn't take the screenshot", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        handedOff = true
        // Casper comes back before the result sheet opens
        CasperService.setHiddenForCapture(false)
        startActivity(
            Intent(this, CasperShotResultActivity::class.java).apply {
                data = uri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        )
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        if (CasperCaptureService.listener != null && !handedOff) {
            CasperCaptureService.listener = null
        }
        // Whatever happened (cancel, error, done), Casper's overlay is always shown again
        CasperService.setHiddenForCapture(false)
        sendBroadcast(Intent(ACTION_CAPTURE_FINISHED).setPackage(packageName))
    }

    companion object {
        const val EXTRA_REGION = "casper_capture_region"
        const val ACTION_CAPTURE_FINISHED = "com.recall.app.casper.CAPTURE_FINISHED"
    }
}

/**
 * Dims the live screen; drag to draw the area to keep, then drag any of its four corners to fine-tune it,
 * and tap Capture. Dragging anywhere that is not a corner draws a fresh selection.
 */
@Composable
internal fun RegionSelectOverlay(
    onCancel: () -> Unit,
    confirmLabel: String = "Capture area",
    onConfirm: (left: Int, top: Int, right: Int, bottom: Int) -> Unit
) {
    var rect by remember { mutableStateOf<Rect?>(null) }
    // The corner opposite to the one being dragged (or the first touch of a new selection) stays fixed
    var fixedPoint by remember { mutableStateOf<Offset?>(null) }
    var grabOffset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    var rootPos by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val minPx = with(density) { 56.dp.toPx() }
    val cornerHitPx = with(density) { 48.dp.toPx() }
    val handleSpanPx = with(density) { 16.dp.toPx() }
    val handleStrokePx = with(density) { 3.dp.toPx() }
    val accentColor = RecallAccent // theme colors can only be read here, not inside the Canvas draw block

    val current = rect
    val valid = current != null && current.width >= minPx && current.height >= minPx

    fun clampToScreen(p: Offset): Offset = Offset(
        p.x.coerceIn(0f, boxSize.width.toFloat().coerceAtLeast(0f)),
        p.y.coerceIn(0f, boxSize.height.toFloat().coerceAtLeast(0f))
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { rootPos = it.positionOnScreen() }
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { p ->
                        val r = rect
                        val corners = r?.let { listOf(it.topLeft, it.topRight, it.bottomLeft, it.bottomRight) }
                        val nearest = corners?.minByOrNull { (it - p).getDistance() }
                        if (r != null && nearest != null && (nearest - p).getDistance() <= cornerHitPx) {
                            // Grab a corner: the opposite corner stays where it is
                            fixedPoint = Offset(r.left + r.right - nearest.x, r.top + r.bottom - nearest.y)
                            grabOffset = nearest - p
                        } else {
                            // Start a new selection
                            fixedPoint = p
                            grabOffset = Offset.Zero
                            rect = Rect(p, p)
                        }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val a = fixedPoint ?: return@detectDragGestures
                        val p = clampToScreen(change.position + grabOffset)
                        rect = Rect(
                            left = min(a.x, p.x), top = min(a.y, p.y),
                            right = max(a.x, p.x), bottom = max(a.y, p.y)
                        )
                    },
                    onDragEnd = { fixedPoint = null },
                    onDragCancel = { fixedPoint = null }
                )
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(Color.Black.copy(alpha = 0.55f))
            val r = rect
            if (r != null) {
                drawRect(
                    color = Color.Transparent,
                    topLeft = r.topLeft,
                    size = Size(r.width, r.height),
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = r.topLeft,
                    size = Size(r.width, r.height),
                    cornerRadius = CornerRadius(with(density) { 8.dp.toPx() }),
                    style = Stroke(width = 2.dp.toPx())
                )
                // The arc's open side faces into the selected region instead of curling away from it.
                val brackets = listOf(
                    r.topLeft to (Offset(1f, 0f) to Offset(0f, 1f)),
                    r.topRight to (Offset(-1f, 0f) to Offset(0f, 1f)),
                    r.bottomLeft to (Offset(1f, 0f) to Offset(0f, -1f)),
                    r.bottomRight to (Offset(-1f, 0f) to Offset(0f, -1f)),
                )
                brackets.forEach { (corner, directions) ->
                    val (horizontal, vertical) = directions
                    val start = Offset(
                        corner.x + horizontal.x * handleSpanPx,
                        corner.y + horizontal.y * handleSpanPx,
                    )
                    val end = Offset(
                        corner.x + vertical.x * handleSpanPx,
                        corner.y + vertical.y * handleSpanPx,
                    )
                    val controlDistance = handleSpanPx * 0.55f
                    val firstControl = Offset(
                        start.x - vertical.x * controlDistance,
                        start.y - vertical.y * controlDistance,
                    )
                    val secondControl = Offset(
                        end.x - horizontal.x * controlDistance,
                        end.y - horizontal.y * controlDistance,
                    )
                    val path = Path().apply {
                        moveTo(start.x, start.y)
                        cubicTo(
                            firstControl.x, firstControl.y,
                            secondControl.x, secondControl.y,
                            end.x, end.y,
                        )
                    }
                    drawPath(
                        path = path,
                        color = Color.White.copy(alpha = 0.9f),
                        style = Stroke(width = handleStrokePx + 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                    drawPath(
                        path = path,
                        color = accentColor,
                        style = Stroke(width = handleStrokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = .94f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 10.dp)
        ) {
            Text(
                if (rect == null) "Drag to select the area" else "Drag the corners to adjust",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
            )
        }

        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = .96f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 8.dp,
        ) {
            Row(
                Modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.height(46.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        val r = rect ?: return@Button
                        onConfirm(
                            (r.left + rootPos.x).toInt(), (r.top + rootPos.y).toInt(),
                            (r.right + rootPos.x).toInt(), (r.bottom + rootPos.y).toInt()
                        )
                    },
                    enabled = valid,
                    modifier = Modifier.height(46.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RecallAccent,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) { Text(confirmLabel) }
            }
        }
    }
}

