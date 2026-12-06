package com.recall.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.BuildConfig
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.updates.GitHubUpdateManager
import com.recall.app.updates.UpdateCheckResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File

/**
 * The update card that lives inside the Settings dropdown. Same logic as [GitHubUpdateDialog]
 * (check, verify SHA-256, download, install) but rendered in place instead of in a popup.
 */
@Composable
fun InlineUpdatePanel(onMessage: (String) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun runCheck() {
        job?.cancel()
        checking = true
        checked = true
        downloadedFile = null
        job = scope.launch {
            result = GitHubUpdateManager.checkForUpdates(context, includePrerelease = false)
            checking = false
        }
    }

    val release = result?.latestRelease
    val updateAvailable = !checking && result?.isUpdateAvailable == true && release != null

    Column(
        modifier.fillMaxWidth().animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(38.dp).background(colors.primary.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.SystemUpdate, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp)) }
            Column {
                Text("Recall updates", style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text("Current: v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }

        if (checked) {
            when {
                checking -> Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(color = colors.primary, strokeWidth = 2.5.dp, modifier = Modifier.size(20.dp))
                    Text("Checking GitHub for new releases…", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                result?.error != null -> Row(
                    Modifier.fillMaxWidth().background(colors.errorContainer.copy(alpha = 0.4f), RoundedCornerShape(14.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.ErrorOutline, null, tint = colors.error, modifier = Modifier.size(20.dp))
                    Text(result?.error ?: "Unknown error", style = MaterialTheme.typography.bodySmall, color = colors.onErrorContainer)
                }
                updateAvailable && release != null -> Column(
                    Modifier.fillMaxWidth().background(colors.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(14.dp)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(release.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onSurface)
                    Text("Released on ${release.formattedDate}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    if (release.expectedSha256 != null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.CheckCircle, null, tint = RecallSuccess, modifier = Modifier.size(14.dp))
                            Text("SHA-256 verified", style = MaterialTheme.typography.labelSmall, color = RecallSuccess)
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.Warning, null, tint = com.recall.app.ui.theme.RecallWarning, modifier = Modifier.size(14.dp))
                            Text("No published checksum, so it can't be installed", style = MaterialTheme.typography.labelSmall, color = com.recall.app.ui.theme.RecallWarning)
                        }
                    }
                    if (release.body.isNotBlank()) ReleaseNotesView(body = release.body, maxHeight = 110.dp)
                    if (downloading) {
                        LinearProgressIndicator(progress = { downloadProgress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp), color = colors.primary)
                        Text("Downloading APK: $downloadProgress%", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
                else -> Row(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Outlined.CheckCircle, null, tint = RecallSuccess, modifier = Modifier.size(24.dp))
                    Column {
                        Text("You're up to date!", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.onSurface)
                        Text("Recall ${BuildConfig.VERSION_NAME} is the latest version.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            UpdateActionButton(
                Icons.Outlined.Code, "View on GitHub", filled = false,
                onClick = {
                    val url = release?.htmlUrl ?: "https://github.com/SeNsXD/Recall/releases"
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                modifier = Modifier.weight(1f),
            )
            if (updateAvailable && release?.downloadUrl != null) {
                UpdateActionButton(
                    if (downloadedFile != null) Icons.Outlined.InstallMobile else Icons.Outlined.Download,
                    if (downloadedFile != null) "Install" else if (downloading) "Downloading…" else "Download APK",
                    filled = true,
                    enabled = !downloading,
                    onClick = {
                        if (release.expectedSha256.isNullOrBlank()) {
                            onMessage("Cannot install update: this release is missing a verified SHA-256 checksum.")
                            return@UpdateActionButton
                        }
                        val file = downloadedFile
                        if (file != null) {
                            val verification = GitHubUpdateManager.verifyPackageArchive(context, file, release.expectedSha256)
                            if (!verification.isValid) {
                                onMessage(verification.errorMessage ?: "Update package failed verification.")
                                return@UpdateActionButton
                            }
                            if (!GitHubUpdateManager.canInstallPackages(context)) {
                                onMessage("Please enable 'Install unknown apps' permission to install the update.")
                                context.startActivity(GitHubUpdateManager.getManageUnknownAppsIntent(context))
                            } else {
                                context.startActivity(GitHubUpdateManager.createInstallIntent(context, file))
                                GitHubUpdateManager.deleteOldApks(context, file)
                            }
                        } else {
                            downloading = true
                            scope.launch {
                                val f = GitHubUpdateManager.downloadApk(context, release) { pct, _, _ -> downloadProgress = pct }
                                downloading = false
                                if (f != null) {
                                    downloadedFile = f
                                    onMessage("Update downloaded and verified. Tap Install to proceed.")
                                } else {
                                    onMessage("Download failed or checksum mismatch. Please try downloading from GitHub directly.")
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            } else {
                UpdateActionButton(
                    Icons.Outlined.Refresh,
                    if (checking) "Checking…" else if (checked) "Check again" else "Check for update",
                    filled = true,
                    enabled = !checking,
                    onClick = { runCheck() },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Compact pill button. Single line, never wraps or clips its label. */
@Composable
fun UpdateActionButton(
    icon: ImageVector,
    text: String,
    filled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(50)
    val content = if (filled) colors.onPrimary else colors.onSurface
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.55f)
            .clip(shape)
            .then(if (filled) Modifier.background(colors.primary, shape) else Modifier.border(1.dp, colors.outline, shape))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(5.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold),
            color = content,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
