package com.recall.app.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import com.recall.app.BuildConfig
import com.recall.app.ui.theme.RecallAccent
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.updates.GitHubRelease
import com.recall.app.updates.GitHubUpdateManager
import com.recall.app.updates.UpdateCheckResult
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun GitHubUpdateDialog(
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    var checking by remember { mutableStateOf(true) }
    var result by remember { mutableStateOf<UpdateCheckResult?>(null) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }
    var checkJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    fun runCheck() {
        checkJob?.cancel()
        checking = true
        downloadedFile = null
        checkJob = scope.launch {
            val checkResult = GitHubUpdateManager.checkForUpdates(context, includePrerelease = false)
            result = checkResult
            checking = false
        }
    }

    LaunchedEffect(Unit) {
        runCheck()
    }

    Dialog(onDismissRequest = { if (!downloading) onDismiss() }) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(RecallAccent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SystemUpdate,
                            contentDescription = null,
                            tint = RecallAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Recall Updates",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurface
                        )
                        Text(
                            text = "Current: v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    if (!downloading) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close")
                        }
                    }
                }

                HorizontalDivider(color = colors.outlineVariant)

                // Body content
                if (checking) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = colors.primary, modifier = Modifier.size(36.dp))
                        Text(
                            "Checking GitHub for new releases...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                } else if (result?.error != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.errorContainer.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, null, tint = colors.error)
                            Text(
                                text = result?.error ?: "Unknown error",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onErrorContainer
                            )
                        }
                    }
                } else {
                    val r = result
                    val release = r?.latestRelease

                    if (r?.isUpdateAvailable == true && release != null) {
                        // Update available card
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surfaceVariant.copy(alpha = 0.5f),
                            border = BorderStroke(1.dp, RecallAccent.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = release.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.onSurface
                                    )
                                    if (release.isPrerelease) {
                                        Surface(
                                            shape = CircleShape,
                                            color = colors.tertiaryContainer,
                                            contentColor = colors.onTertiaryContainer
                                        ) {
                                            Text(
                                                "Pre-release",
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (release.expectedSha256 != null) {
                                        Surface(
                                            shape = CircleShape,
                                            color = RecallSuccess.copy(alpha = 0.15f),
                                            contentColor = RecallSuccess
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(12.dp))
                                                Text("SHA-256 Verified", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    } else {
                                        Surface(
                                            shape = CircleShape,
                                            color = com.recall.app.ui.theme.RecallWarning.copy(alpha = 0.15f),
                                            contentColor = com.recall.app.ui.theme.RecallWarning
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Outlined.Warning, contentDescription = null, modifier = Modifier.size(12.dp))
                                                Text("No Checksum", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }

                                if (release.expectedSha256 == null) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = com.recall.app.ui.theme.RecallWarning.copy(alpha = 0.12f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(Icons.Outlined.Warning, contentDescription = null, tint = com.recall.app.ui.theme.RecallWarning, modifier = Modifier.size(14.dp))
                                            Text(
                                                "Warning: No published SHA-256 checksum for this release.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = com.recall.app.ui.theme.RecallWarning
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = "Released on ${release.formattedDate}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )

                                if (release.body.isNotBlank()) {
                                    Text(
                                        "Release Notes:",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                    ReleaseNotesView(body = release.body)
                                }

                                if (downloading) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        LinearProgressIndicator(
                                            progress = { downloadProgress / 100f },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = colors.primary,
                                        )
                                        Text(
                                            text = "Downloading APK: $downloadProgress%",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Up to date card
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.CheckCircle,
                                    contentDescription = null,
                                    tint = RecallSuccess,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column {
                                    Text(
                                        "You're up to date!",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.onSurface
                                    )
                                    Text(
                                        "Recall ${BuildConfig.VERSION_NAME} is the latest version available.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val updateAvailable = result?.isUpdateAvailable == true && result?.latestRelease != null
                    val release = result?.latestRelease

                    SecondaryActionButton(
                        text = "View on GitHub",
                        onClick = {
                            val url = release?.htmlUrl ?: "https://github.com/SeNsXD/Recall/releases"
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                            context.startActivity(intent)
                        },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )

                    if (updateAvailable && release?.downloadUrl != null) {
                        PrimaryButton(
                            text = if (downloadedFile != null) "Install" else if (downloading) "Downloading…" else "Download APK",
                            onClick = {
                                if (release.expectedSha256.isNullOrBlank()) {
                                    onMessage("Cannot install update: this release is missing a verified SHA-256 checksum.")
                                    return@PrimaryButton
                                }
                                if (downloadedFile != null) {
                                    val file = downloadedFile!!
                                    val verification = GitHubUpdateManager.verifyPackageArchive(context, file, release.expectedSha256)
                                    if (!verification.isValid) {
                                        onMessage(verification.errorMessage ?: "Update package failed verification.")
                                        return@PrimaryButton
                                    }
                                    if (!GitHubUpdateManager.canInstallPackages(context)) {
                                        onMessage("Please enable 'Install unknown apps' permission to install the update.")
                                        context.startActivity(GitHubUpdateManager.getManageUnknownAppsIntent(context))
                                    } else {
                                        val installIntent = GitHubUpdateManager.createInstallIntent(context, file)
                                        context.startActivity(installIntent)
                                        GitHubUpdateManager.deleteOldApks(context, file)
                                    }
                                } else {
                                    downloading = true
                                    scope.launch {
                                        val file = GitHubUpdateManager.downloadApk(context, release) { pct, _, _ ->
                                            downloadProgress = pct
                                        }
                                        downloading = false
                                        if (file != null) {
                                            downloadedFile = file
                                            onMessage("Update downloaded and verified. Tap Install to proceed.")
                                        } else {
                                            onMessage("Download failed or checksum mismatch. Please try downloading from GitHub directly.")
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1.2f),
                            enabled = !downloading
                        )
                    } else {
                        PrimaryButton(
                            text = "Check Again",
                            onClick = { runCheck() },
                            modifier = Modifier.weight(1f),
                            enabled = !checking
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReleaseNotesView(body: String, maxHeight: androidx.compose.ui.unit.Dp = 240.dp) {
    val imageRegex = remember { Regex("""!\[(.*?)\]\((https?://\S+?)\)|<img[^>]+src=["'](https?://[^"']+)["'][^>]*>""") }

    val images = remember(body) {
        val list = mutableListOf<String>()
        imageRegex.findAll(body).forEach { m ->
            val url = m.groups[2]?.value ?: m.groups[3]?.value
            if (url != null) list.add(url)
        }
        list
    }

    val cleanedText = remember(body) {
        imageRegex.replace(body, "").trim()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxHeight)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (cleanedText.isNotBlank()) {
            Text(
                text = cleanedText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        images.forEach { imgUrl ->
            AsyncImage(
                model = imgUrl,
                contentDescription = "Release preview",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        }
    }
}
