package com.recall.app.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.recall.app.data.SocialLink
import com.recall.app.data.copyTextToClipboard
import com.recall.app.data.openSocialLink
import com.recall.app.data.socialLinksAsText
import com.recall.app.ui.components.ScreenHeader
import com.recall.app.ui.components.SocialBadge
import com.recall.app.ui.components.SocialsHeroCard
import com.recall.app.ui.util.RecallShare

/**
 * The page the Your Socials card on Home opens: the card, then every link. Tap a link to open it, hold a link to
 * copy it, hold the card to copy them all. Sharing the whole card as text lives here, in the top bar, and so does the
 * pencil that turns on edit mode (remove links, add new ones). With no links the editor is shown straight away.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SocialsScreen(
    onBack: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val app = remember { context.applicationContext as com.recall.app.RecallApplication }
    val repo = app.socialLinks
    val links by repo.links.collectAsState()
    var editing by rememberSaveable { mutableStateOf(false) }

    fun copyAll() {
        if (links.isEmpty()) return
        if (copyTextToClipboard(context, "Your Socials", socialLinksAsText(links))) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onMessage(if (links.size == 1) "Link copied" else "All ${links.size} links copied")
        } else onMessage("Couldn't copy")
    }
    fun copyOne(link: SocialLink) {
        if (copyTextToClipboard(context, link.name, link.url)) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onMessage("${link.name} link copied")
        } else onMessage("Couldn't copy")
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenHeader(
            "Your Socials", onBack = onBack,
            inlineWithBackTitle = true,
            trailing = {
                Row {
                    IconButton(onClick = {
                        if (links.isNotEmpty()) RecallShare.text(context, socialLinksAsText(links))
                    }) { Icon(Icons.Outlined.Share, contentDescription = "Share your socials as text", tint = colors.onSurfaceVariant) }
                    IconButton(onClick = { editing = !editing }) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = if (editing) "Done editing links" else "Edit links",
                            tint = if (editing) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                }
            },
        )

        if (links.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainerLow).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("No links yet", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                Text("Add your Instagram, GitHub, portfolio or any link. They show up here and in Quick Access.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                AddLinksForm(onMessage)
            }
            return@Column
        }

        SocialsHeroCard(
            links = links,
            modifier = Modifier.combinedClickable(
                onClick = {},
                onLongClick = { copyAll() },
                onLongClickLabel = "Copy all links",
            ),
        )

        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("All links", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("Tap to open · Hold to copy", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }

        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainerLow),
        ) {
            links.forEachIndexed { index, link ->
                if (index > 0) HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.45f), modifier = Modifier.padding(start = 70.dp))
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .combinedClickable(
                            onClick = { if (!openSocialLink(context, link.url)) onMessage("Couldn't open this link") },
                            onLongClick = { copyOne(link) },
                            onLongClickLabel = "Copy link",
                        )
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    SocialBadge(link, 40.dp, ring = false)
                    Column(Modifier.weight(1f)) {
                        Text(link.name, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text(link.shortUrl, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    if (editing) {
                        IconButton(onClick = { repo.remove(link.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Remove " + link.name, tint = colors.onSurfaceVariant)
                        }
                    } else {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        if (editing) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainerLow).padding(16.dp),
            ) { AddLinksForm(onMessage) }
        }
    }
}

/** The add form: an optional Name and a link field that also takes several pasted lines. Same results and messages as before. */
@Composable
private fun AddLinksForm(onMessage: (String) -> Unit) {
    val context = LocalContext.current
    val repo = remember { (context.applicationContext as com.recall.app.RecallApplication).socialLinks }
    var label by rememberSaveable { mutableStateOf("") }
    var link by rememberSaveable { mutableStateOf("") }
    fun addLink() {
        val result = repo.addFromText(label, link)
        if (result.added > 0) {
            label = ""; link = ""
            val base = if (result.added == 1) "Link added to Your Socials" else "${result.added} links added to Your Socials"
            onMessage(if (result.skipped > 0) "$base. ${result.skipped} skipped." else base)
        } else onMessage(
            when (result.lastProblem) {
                com.recall.app.data.AddLinkResult.Duplicate -> "That link is already there"
                com.recall.app.data.AddLinkResult.Full -> "You can keep up to ${com.recall.app.data.SocialLinksRepository.MAX_LINKS} links"
                else -> "That doesn't look like a web link"
            },
        )
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(
            value = label, onValueChange = { label = it.take(30) },
            label = { Text("Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = link, onValueChange = { link = it },
            label = { Text("Link, or paste several lines") },
            supportingText = { Text("Like: GitHub https://github.com/yourname") },
            minLines = 1, maxLines = 6, modifier = Modifier.fillMaxWidth(),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri),
        )
        Button(
            onClick = { addLink() },
            enabled = link.isNotBlank(),
            shape = androidx.compose.foundation.shape.CircleShape,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        ) {
            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Add link")
        }
    }
}
