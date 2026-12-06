package com.recall.app.ui.screens

import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import com.recall.app.ui.theme.RecallError
import com.recall.app.ui.theme.RecallOutline
import com.recall.app.ui.theme.RecallSuccess
import com.recall.app.ui.theme.RecallSurface
import com.recall.app.ui.theme.RecallSurfaceHigh
import com.recall.app.ui.theme.RecallTextPrimary
import com.recall.app.ui.theme.RecallTextSecondary
import com.recall.app.ui.theme.RecallWarning

/*
 * Echo UI phase 1: the small kit every new Echo card is built from, so padding, radius and header look the same
 * everywhere (see docs/echo-mockup-v2.html). Colours come from the app theme tokens, not hard-coded values.
 */

internal val EchoCardRadius = 22.dp
internal val EchoCardPadding = 16.dp

/** True inside [EchoAssistantBlock], so a reply inside it does not draw a second accent line. */
internal val LocalEchoRail = compositionLocalOf { false }

/** The system "remove animations" setting. Same check the voice button already uses. */
@Composable
internal fun rememberEchoReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        runCatching { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

/** A thin accent line down the left side and a 16 dp gap: how Echo's replies are marked now that they have no bubble. */
internal fun Modifier.echoRail(color: Color): Modifier = this
    .drawBehind {
        drawRoundRect(color = color, size = Size(2.dp.toPx(), size.height), cornerRadius = CornerRadius(1.dp.toPx()))
    }
    .padding(start = 16.dp)

/** One Echo reply: a short line of text with its cards underneath, all sharing one accent line. */
@Composable
internal fun EchoAssistantBlock(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalEchoRail provides true) {
        Column(
            modifier.fillMaxWidth().echoRail(MaterialTheme.colorScheme.primary),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
internal fun EchoIconTile(icon: ImageVector, size: Dp = 36.dp, tint: Color = RecallTextSecondary) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(RecallSurfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** The shared card: 22 dp corners, 16 dp padding, a header with an icon tile, a title and a small note on the right. */
@Composable
internal fun EchoCard(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    meta: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = RecallSurface,
        shape = RoundedCornerShape(EchoCardRadius),
        border = BorderStroke(1.dp, RecallOutline),
    ) {
        Column(Modifier.padding(EchoCardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EchoIconTile(icon, 32.dp)
                Text(
                    title,
                    Modifier.weight(1f).semantics { heading() },
                    color = RecallTextPrimary,
                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta != null) {
                    Text(
                        meta,
                        color = RecallTextSecondary,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                    )
                }
            }
            content()
        }
    }
}

internal enum class EchoTagTone { Neutral, Warning, Success, Error }

/** Small status pill. Warning, success and error colours are only for status, never for decoration. */
@Composable
internal fun EchoStatusTag(text: String, tone: EchoTagTone = EchoTagTone.Neutral, modifier: Modifier = Modifier) {
    val fg = when (tone) {
        EchoTagTone.Neutral -> RecallTextPrimary
        EchoTagTone.Warning -> RecallWarning
        EchoTagTone.Success -> RecallSuccess
        EchoTagTone.Error -> RecallError
    }
    val bg = if (tone == EchoTagTone.Neutral) RecallSurfaceHigh else fg.copy(alpha = .18f).compositeOver(RecallSurface)
    Surface(modifier, color = bg, shape = RoundedCornerShape(11.dp)) {
        Text(
            text,
            color = fg,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

internal enum class EchoButtonStyle { Primary, Tonal, Ghost }

/** Pill button, at least 44 dp tall. */
@Composable
internal fun EchoPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: EchoButtonStyle = EchoButtonStyle.Primary,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val container = when (style) {
        EchoButtonStyle.Primary -> MaterialTheme.colorScheme.primary
        EchoButtonStyle.Tonal -> RecallSurfaceHigh
        EchoButtonStyle.Ghost -> Color.Transparent
    }
    val content = if (style == EchoButtonStyle.Primary) MaterialTheme.colorScheme.onPrimary else RecallTextPrimary
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 44.dp).alpha(if (enabled) 1f else .4f),
        shape = CircleShape,
        color = container,
        contentColor = content,
        border = if (style == EchoButtonStyle.Ghost) BorderStroke(1.dp, RecallTextSecondary.copy(alpha = .3f)) else null,
    ) {
        Row(
            Modifier.defaultMinSize(minHeight = 44.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            leading?.invoke()
            Text(
                label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** "Why this result?" text link that opens one plain sentence. The tap area is at least 44 dp tall. */
@Composable
internal fun EchoWhyLink(text: String, modifier: Modifier = Modifier, resetKey: Any? = null) {
    var open by rememberSaveable(resetKey) { mutableStateOf(false) }
    Column(modifier) {
        Box(
            Modifier
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button, onClickLabel = if (open) "Hide the reason" else "Show the reason") { open = !open },
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                "Why this result?",
                color = RecallTextSecondary,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, textDecoration = TextDecoration.Underline),
            )
        }
        if (open) {
            Text(
                text,
                color = RecallTextSecondary,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
    }
}

/**
 * One row of a checklist. When [selectable] is false the row is a plain bullet (used when the person can only accept
 * or reject the whole action).
 */
@Composable
internal fun EchoCheckRow(
    label: String,
    detail: String?,
    amount: String?,
    checked: Boolean,
    selectable: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val rowModifier = Modifier.fillMaxWidth().heightIn(min = if (selectable) 52.dp else 40.dp)
    Row(
        if (selectable) rowModifier.toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange) else rowModifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selectable) {
            Checkbox(
                checked = checked,
                onCheckedChange = null,
                enabled = enabled,
                colors = CheckboxDefaults.colors(
                    checkedColor = MaterialTheme.colorScheme.primary,
                    checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                    uncheckedColor = RecallTextSecondary,
                ),
            )
        } else {
            Box(Modifier.padding(horizontal = 11.dp).size(6.dp).clip(CircleShape).background(RecallTextSecondary))
        }
        Column(Modifier.weight(1f)) {
            Text(
                label,
                color = RecallTextPrimary,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!detail.isNullOrBlank()) {
                Text(detail, color = RecallTextSecondary, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), maxLines = 1)
            }
        }
        if (!amount.isNullOrBlank()) {
            Text(
                amount,
                color = RecallTextPrimary,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
    }
}

/** A hairline between rows inside a card. */
@Composable
internal fun EchoCardDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(RecallOutline))
}
