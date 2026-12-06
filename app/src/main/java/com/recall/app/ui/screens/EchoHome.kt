package com.recall.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AlarmAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.CropFree
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.recall.app.data.SocialLink
import com.recall.app.data.copyTextToClipboard
import com.recall.app.data.openSocialLink
import com.recall.app.ui.navigation.excludeFromPageSwipe
import com.recall.app.ui.theme.RecallMotion

/*
 * The Quick Access / Echo start screen and the shortcut dock above the message box during a chat.
 * Shared by the in-app Quick Access tab, home-screen widget, and Echo Edge overlay.
 */

/** What the Echo shortcuts ask. The dock compares the last question against these to highlight the active one. */
internal object EchoShortcutAsk {
    const val COMING_UP = "What's coming up"
    const val RECENT = "What did I add this week"

    private fun norm(s: String) = s.trim().trimEnd('?', '.', '!').replace('’', '\'').lowercase()

    /** The shortcut ask that [question] is, or null when it was typed freely. */
    fun match(question: String?): String? {
        if (question.isNullOrBlank()) return null
        val q = norm(question)
        return listOf(COMING_UP, RECENT).firstOrNull { norm(it) == q }
    }
}

private data class EchoTileTone(
    val iconContainer: Color,
    val iconTint: Color,
)

/**
 * Material 3 Expressive Quick Access hub: expressive greeting, full-pill instant search,
 * embedded Your Socials card, and tonal one-tap Essentials tiles.
 */
@Composable
internal fun EchoHomeLanding(
    greeting: String,
    viewportPx: Int,
    onScanDocs: () -> Unit,
    onExtractText: () -> Unit,
    onScanReceipt: () -> Unit,
    onStartStickyNote: () -> Unit,
    onTempClick: () -> Unit,
    onTempRecording: () -> Unit,
    socialLinks: List<SocialLink> = emptyList(),
    onOpenSocials: () -> Unit = {},
    onNewReminder: () -> Unit = {},
    onOpenPasswords: () -> Unit = {},
    onOpenYourCards: () -> Unit = {},
    onOpenDocuments: () -> Unit = {},
    onToast: (String) -> Unit = {},
    enabled: Boolean = true,
    /** True while the keyboard is open: the greeting and headline hide so the tiles keep their size. */
    compact: Boolean = false,
    searchBar: (@Composable () -> Unit)? = null,
    searchResults: (@Composable () -> Unit)? = null,
) {
    val headline = remember { echoHeadlineForToday() }
    val minHeight = with(LocalDensity.current) { viewportPx.toDp() }
    val cs = MaterialTheme.colorScheme

    val tonePrimary = EchoTileTone(cs.primaryContainer, cs.onPrimaryContainer)
    val toneSecondary = EchoTileTone(cs.secondaryContainer, cs.onSecondaryContainer)
    val toneTertiary = EchoTileTone(cs.tertiaryContainer, cs.onTertiaryContainer)

    Box(Modifier.fillMaxWidth().heightIn(min = minHeight), contentAlignment = Alignment.BottomStart) {
        Column(Modifier.fillMaxWidth()) {
            AnimatedVisibility(
                visible = !compact,
                enter = fadeIn(RecallMotion.effects()) + expandVertically(RecallMotion.spatialDefault()),
                exit = fadeOut(RecallMotion.effects()) + shrinkVertically(RecallMotion.effects()),
            ) {
                Column {
                    Text(
                        greeting,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.1.sp,
                        ),
                        color = cs.primary,
                        maxLines = 1,
                        modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
                    )
                    Text(
                        headline,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 27.sp,
                            lineHeight = 32.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.4).sp,
                        ),
                        color = cs.onSurface,
                        modifier = Modifier.fillMaxWidth(0.95f).padding(bottom = 16.dp),
                    )
                }
            }
            if (searchBar != null) {
                searchBar()
                Spacer(Modifier.height(14.dp))
            }
            if (searchResults != null) {
                searchResults()
            } else {
                QuickAccessSocialsSection(
                    links = socialLinks,
                    onManage = onOpenSocials,
                    onToast = onToast,
                )
                Spacer(Modifier.height(16.dp))

                Text(
                    text = "ESSENTIALS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.1.sp,
                        fontSize = 11.sp,
                    ),
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeTile("Scan Doc", "PDF to Documents", Icons.Outlined.DocumentScanner, tonePrimary, enabled, compact, Modifier.weight(1f), onScanDocs)
                    HomeTile("Extract Text", "OCR from image", Icons.Outlined.CropFree, toneTertiary, enabled, compact, Modifier.weight(1f), onExtractText)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeTile("Receipt", "Capture or log", Icons.AutoMirrored.Outlined.ReceiptLong, toneSecondary, enabled, compact, Modifier.weight(1f), onScanReceipt)
                    HomeTile("Sticky Note", "Write fast note", Icons.Outlined.EditNote, tonePrimary, enabled, compact, Modifier.weight(1f), onStartStickyNote)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeTile("Passwords", "Saved logins", Icons.Outlined.Key, toneTertiary, enabled, compact, Modifier.weight(1f), onOpenPasswords)
                    HomeTile("Your Cards", "IDs & cards", Icons.Outlined.CreditCard, toneSecondary, enabled, compact, Modifier.weight(1f), onOpenYourCards)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeTile("Documents", "Files & scans", Icons.Outlined.FolderOpen, tonePrimary, enabled, compact, Modifier.weight(1f), onOpenDocuments)
                    HomeTile("Reminders", "Set alert or alarm", Icons.Outlined.AlarmAdd, toneTertiary, enabled, compact, Modifier.weight(1f), onNewReminder)
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeTile("Temp Photo", "Auto-deletes", Icons.Outlined.PhotoCamera, toneSecondary, enabled, compact, Modifier.weight(1f), onTempClick)
                    HomeTile("Temp Video", "Auto-deletes", Icons.Outlined.Videocam, tonePrimary, enabled, compact, Modifier.weight(1f), onTempRecording)
                }
            }
            Spacer(
                Modifier.height(
                    animateDpAsState(
                        if (compact) 2.dp else 14.dp,
                        spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium,
                        ),
                        label = "echoBottomGap",
                    ).value,
                ),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickAccessSocialsSection(
    links: List<SocialLink>,
    onManage: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = cs.surfaceContainerHigh,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Link,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Your Socials",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = cs.onSurface,
                        )
                        if (links.isNotEmpty()) {
                            Text(
                                text = "Tap to open · Hold to copy",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
                Surface(
                    onClick = onManage,
                    shape = CircleShape,
                    color = cs.primaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            tint = cs.onPrimaryContainer,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (links.isEmpty()) "Add" else "Manage",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = cs.onPrimaryContainer,
                        )
                    }
                }
            }

            if (links.isEmpty()) {
                Surface(
                    onClick = onManage,
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Public,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Save your Instagram, LinkedIn, GitHub or portfolio links for 1-tap sharing",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .excludeFromPageSwipe()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    links.forEach { link ->
                        val platform = link.platform
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(cs.surfaceContainerLow)
                                .combinedClickable(
                                    onClick = {
                                        if (!openSocialLink(context, link.url)) {
                                            onToast("Couldn't open ${link.name}")
                                        }
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (copyTextToClipboard(context, link.name, link.url)) {
                                            onToast("Copied ${link.name} link")
                                        }
                                    },
                                )
                                .padding(start = 7.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(Color(platform.color)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val iconRes = platform.iconRes
                                    if (iconRes != null) {
                                        Image(
                                            painter = painterResource(iconRes),
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    } else if (platform.badge.isNotBlank()) {
                                        Text(
                                            text = platform.badge,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp),
                                            color = Color.White,
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Public,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = link.name.ifBlank { platform.label },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(
                                    imageVector = Icons.Outlined.ContentCopy,
                                    contentDescription = "Hold to copy",
                                    tint = cs.onSurfaceVariant.copy(alpha = 0.7f),
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTile(
    title: String,
    hint: String,
    icon: ImageVector,
    tone: EchoTileTone,
    enabled: Boolean,
    compact: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tileShape = RoundedCornerShape(if (compact) 20.dp else 24.dp)
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.excludeFromPageSwipe(),
        shape = tileShape,
        color = cs.surfaceContainerLow,
    ) {
        if (compact) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tone.iconContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = tone.iconTint, modifier = Modifier.size(18.dp))
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Row(
                Modifier.padding(horizontal = 13.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tone.iconContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = tone.iconTint, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 14.sp),
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Expressive Material 3 shortcut dock above the message box once a chat has started:
 * Scan docs, Extract text, Scan receipt, Sticky note, Temp photo, and Temp video.
 */
@Composable
internal fun EchoShortcutDock(
    active: String?,
    enabled: Boolean,
    onScanDocs: () -> Unit,
    onExtractText: () -> Unit,
    onScanReceipt: () -> Unit = {},
    onStartStickyNote: () -> Unit = {},
    onTempClick: () -> Unit,
    onTempRecording: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(28.dp),
        color = cs.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth()) {
                DockItem("Scan docs", Icons.Outlined.DocumentScanner, cs.primary, false, enabled, Modifier.weight(1f), onScanDocs)
                DockItem("Extract text", Icons.Outlined.CropFree, cs.tertiary, false, enabled, Modifier.weight(1f), onExtractText)
            }
            Row(Modifier.fillMaxWidth()) {
                DockItem("Scan receipt", Icons.AutoMirrored.Outlined.ReceiptLong, cs.secondary, false, enabled, Modifier.weight(1f), onScanReceipt)
                DockItem("Sticky note", Icons.Outlined.EditNote, cs.primary, false, enabled, Modifier.weight(1f), onStartStickyNote)
            }
            Row(Modifier.fillMaxWidth()) {
                DockItem("Temp photo", Icons.Outlined.PhotoCamera, cs.tertiary, false, enabled, Modifier.weight(1f), onTempClick)
                DockItem("Temp video", Icons.Outlined.Videocam, cs.secondary, false, enabled, Modifier.weight(1f), onTempRecording)
            }
        }
    }
}

@Composable
private fun DockItem(
    label: String,
    icon: ImageVector,
    tint: Color,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp).excludeFromPageSwipe(),
        shape = CircleShape,
        color = if (selected) cs.primaryContainer else Color.Transparent,
    ) {
        Row(
            Modifier.padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) cs.onPrimaryContainer else tint, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold),
                color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant.copy(alpha = if (enabled) 1f else .5f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}
