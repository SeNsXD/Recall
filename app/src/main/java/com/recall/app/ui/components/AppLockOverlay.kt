package com.recall.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Mandatory App Lock gate in Recall's deeper-dark Material You Expressive aesthetic (zero white glare).
 * When no device screen lock is configured, blocks entry and guides the user directly to Android Security Settings.
 */
@Composable
fun AppLockOverlay(
    onUnlock: () -> Unit,
    deviceLockAvailable: Boolean = true,
    onOpenSecuritySettings: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Surface(Modifier.fillMaxSize(), color = colors.background) {
        Box(Modifier.fillMaxSize()) {
            // Subtle deeper-dark organic tonal ambient blooms (zero white glare)
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            (if (deviceLockAvailable) Color(0xFF28489C) else Color(0xFF8C3544)).copy(alpha = 0.28f),
                            Color.Transparent,
                        ),
                        center = Offset(w * 0.5f, h * 0.34f),
                        radius = w * 0.72f,
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.5f, h * 0.34f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF5D266B).copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.72f),
                        radius = w * 0.55f,
                    ),
                    radius = w * 0.55f,
                    center = Offset(w * 0.85f, h * 0.72f),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp, vertical = 36.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(92.dp)
                        .clip(RoundedCornerShape(30.dp))
                        .background(if (deviceLockAvailable) Color(0xFF1A2F66) else Color(0xFF541C24)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (deviceLockAvailable) Icons.Outlined.Fingerprint else Icons.Outlined.GppMaybe,
                        contentDescription = null,
                        tint = if (deviceLockAvailable) Color(0xFF9AC0FF) else Color(0xFFFF9AA4),
                        modifier = Modifier.size(46.dp),
                    )
                }

                Spacer(Modifier.height(26.dp))

                Text(
                    text = if (deviceLockAvailable) "Recall is locked" else "Screen lock required",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                    ),
                    color = colors.onBackground,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = if (deviceLockAvailable) {
                        "Confirm your identity with biometrics or your device screen lock to open your vault."
                    } else {
                        "Recall requires a device screen lock (PIN, pattern, password, or biometric) to protect your private data. Set one up in Android Settings to continue."
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(34.dp))

                if (deviceLockAvailable) {
                    Button(
                        onClick = onUnlock,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 28.dp, vertical = 15.dp),
                        modifier = Modifier.fillMaxWidth(0.84f),
                    ) {
                        Icon(Icons.Outlined.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Unlock Recall",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                } else {
                    Button(
                        onClick = onOpenSecuritySettings,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFF8F9B),
                            contentColor = Color(0xFF4A0A12),
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 15.dp),
                        modifier = Modifier.fillMaxWidth(0.88f),
                    ) {
                        Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "Open Security Settings",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onUnlock,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.surfaceContainerHigh,
                            contentColor = colors.onSurface,
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 13.dp),
                        modifier = Modifier.fillMaxWidth(0.88f),
                    ) {
                        Text(
                            "I've set it up — Verify",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                    }
                }
            }
        }
    }
}
