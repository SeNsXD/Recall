package com.recall.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.recall.app.ui.screens.WidgetManagerDialog
import com.recall.app.ui.theme.RecallTheme

/**
 * Opened by the launcher when the widget is long-pressed and "Widget settings" is chosen (and, on older
 * Android versions, when the widget is first added). Shows the same Manage widget card as Settings.
 * It holds no Recall data, so it needs no unlock; the widget it changes only contains button shortcuts.
 */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Any way out keeps the widget on the home screen.
        setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        setContent {
            RecallTheme {
                WidgetManagerDialog(
                    onDismiss = { QuickActionsWidget.refresh(this); finish() },
                    onMessage = { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() },
                )
            }
        }
    }
}
