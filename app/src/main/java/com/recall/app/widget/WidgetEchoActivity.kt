package com.recall.app.widget

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.recall.app.MainActivity
import com.recall.app.RecallApplication
import com.recall.app.ui.screens.AskRecallScreen
import com.recall.app.ui.screens.AskRecallViewModel
import com.recall.app.ui.theme.RecallTheme

/**
 * Echo opened from the widget or edge tab. It is the exact same Echo chat screen as in the
 * app (same history, memory, tools and theme), without opening the full Recall navigation hierarchy. Honours App Lock.
 */
class WidgetEchoActivity : FragmentActivity() {
    private var unlocked by mutableStateOf(false)
    private val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as RecallApplication
        val lockOn = app.appLockPreferences.enabled.value
        if (lockOn) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        if (!lockOn) unlocked = true
        else authenticate()

        setContent {
            val currentTheme by app.appThemePreferences.theme.collectAsState(initial = app.appThemePreferences.currentTheme.value)
            RecallTheme(theme = currentTheme) {
                val ready by app.backupReady.collectAsState()
                val recoveryFailed by app.backupRecoveryFailed.collectAsState()
                LaunchedEffect(recoveryFailed) {
                    if (recoveryFailed) {
                        Toast.makeText(this@WidgetEchoActivity, "Open Recall to recover an interrupted restore first.", Toast.LENGTH_LONG).show()
                        finish()
                    }
                }
                BackHandler { finish() }
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = com.recall.app.ui.theme.RecallBackground,
                    contentWindowInsets = WindowInsets.systemBars
                ) { innerPadding ->
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .consumeWindowInsets(innerPadding)
                            .imePadding()
                    ) {
                        if (ready && unlocked) {
                            val vm: AskRecallViewModel = viewModel()
                            AskRecallScreen(
                                onBack = { finish() },
                                onOpen = { route -> openRecall(route) },
                                vm = vm,
                            )
                        }
                    }
                }
            }
        }
    }

    private fun openRecall(route: String? = null) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            if (!route.isNullOrBlank()) {
                action = QuickActionsWidget.ACTION_OPEN
                putExtra(QuickActionsWidget.EXTRA_DESTINATION, route)
            }
        }
        startActivity(intent)
        finish()
    }

    private fun authenticate() {
        if (BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, "Open Recall to unlock first.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { unlocked = true }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { finish() }
        })
        try {
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Recall").setSubtitle("Confirm your identity to continue")
                    .setAllowedAuthenticators(authenticators).build()
            )
        } catch (_: Exception) { finish() }
    }
}
