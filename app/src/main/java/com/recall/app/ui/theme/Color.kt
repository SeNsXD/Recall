package com.recall.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp

/** Material You Expressive deeper obsidian dark fallback tokens (zero white glare). */
val RecallBackground = Color(0xFF07090E)
val RecallSurface = Color(0xFF151B2A)
val RecallSurfaceHigh = Color(0xFF1D2437)
val RecallOutline = Color(0xFF2C354E)

val RecallGlass = RecallSurface
val RecallGlassEdge = Color.Transparent
val RecallTextPrimary = Color(0xFFF2F5FF)
val RecallTextSecondary = Color(0xFFBDC6DF)

val RecallDefaultAccent = Color(0xFF2563EB)
val RecallDefaultOnAccent = Color(0xFFFFFFFF)
val RecallArtworkAccent = Color(0xFF6DA8FF)
val RecallSharedVaultTint = Color(0xFF5CB6FF)

/** Legacy tonal surface aliases kept for non-composable callers and tests. */
val RecallNavBlueSurfaceTop = Color(0xFF1B2742)
val RecallNavBlueSurfaceMid = Color(0xFF162036)
val RecallNavBlueSurfaceBottom = Color(0xFF11192B)
val RecallNavBlueButtonSurface = Color(0xFF26375E)
val RecallNavBlueAccent = Color(0xFF6DA8FF)
val RecallNavBlueBorderTop = Color.Transparent
val RecallNavBlueBorderBottom = Color.Transparent

/** Semantic Reminder type accents. */
val RecallReminderNormalAccent = Color(0xFF6DA8FF)
val RecallReminderHighPriorityAccent = Color(0xFFFF6B7A)
val RecallReminderAlarmAccent = Color(0xFFFFBE55)
val RecallReminderLocationAccent = Color(0xFF4DE2B8)

/** Vibrant Material You Expressive per-section fallback tokens. */
val RecallCardDocumentsBg = Color(0xFF142747)
val RecallCardDocumentsBgBottom = Color(0xFF10203B)
val RecallCardDocumentsColor = Color(0xFF6BC2FF)

val RecallCardVaultBg = RecallCardDocumentsBg
val RecallCardVaultBgBottom = RecallCardDocumentsBgBottom
val RecallCardVaultColor = RecallCardDocumentsColor

val RecallCardReceiptsBg = Color(0xFF1E2049)
val RecallCardReceiptsBgBottom = Color(0xFF17193B)
val RecallCardReceiptsColor = Color(0xFF9EA8FF)

val RecallCardSecurityBg = Color(0xFF152D54)
val RecallCardSecurityBgBottom = Color(0xFF112445)
val RecallCardSecurityColor = Color(0xFF8EB8FF)

val RecallCardStickyNotesBg = Color(0xFF332518)
val RecallCardStickyNotesBgBottom = Color(0xFF291D12)
val RecallCardStickyNotesColor = Color(0xFFFFC46B)

val RecallCardCapturesBg = Color(0xFF0E2E30)
val RecallCardCapturesBgBottom = Color(0xFF0A2426)
val RecallCardCapturesColor = Color(0xFF5CE8C4)

val RecallCardCommitmentsBg = Color(0xFF331840)
val RecallCardCommitmentsBgBottom = Color(0xFF281233)
val RecallCardCommitmentsColor = Color(0xFFF59AE6)

val RecallCardYourCardsBg = Color(0xFF112B40)
val RecallCardYourCardsBgBottom = Color(0xFF0C2233)
val RecallCardYourCardsColor = Color(0xFF64DCFA)

val RecallCardSocialsBg = RecallCardDocumentsBg
val RecallCardSocialsBgBottom = RecallCardDocumentsBgBottom
val RecallCardSocialsColor = RecallCardDocumentsColor

/** Legacy aliases retained for secondary screens and tests. */
val RecallCardScreenSnapColor = RecallCardCapturesColor
val RecallCardYourCardsColorLegacy = RecallCardYourCardsColor
val RecallCardPasswordsColor = RecallCardSecurityColor
val RecallCardSharedVaultColor = RecallCardDocumentsColor
val RecallCardFilesColor = RecallCardDocumentsColor
val RecallCardWarrantiesColor = RecallCardCommitmentsColor
val RecallCardSubscriptionsColor = RecallCardCommitmentsColor
val RecallCardTemporaryClickColor = RecallCardCapturesColor

val LocalAppTheme = staticCompositionLocalOf { AppTheme.Blue }
val LocalRecallAccent = staticCompositionLocalOf { RecallDefaultAccent }
val LocalRecallOnAccent = staticCompositionLocalOf { RecallDefaultOnAccent }
val LocalRecallDarkTheme = staticCompositionLocalOf { true }

val RecallAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.primary

val RecallAccentLight: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)

val RecallOnAccent: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.onPrimary

val RecallSuccess = Color(0xFF4DE2B8)
val RecallWarning = Color(0xFFFFBE55)
val RecallError = Color(0xFFFF7A85)

/** Dark-mode semantic colors with high WCAG AA contrast on deeper dark surfaces. */
@Composable
@ReadOnlyComposable
fun recallSuccessColor(): Color = Color(0xFF5CE8C4)

@Composable
@ReadOnlyComposable
fun recallWarningColor(): Color = Color(0xFFFFC861)

@Composable
@ReadOnlyComposable
fun recallErrorColor(): Color = MaterialTheme.colorScheme.error

/**
 * Bright, colorful Material You Expressive tonal surface palette for each Recall section.
 * Produces rich, distinct dark tonal containers, vivid icon badges, and crisp high-contrast ink.
 */
@Immutable
data class ExpressiveCardColors(
    val container: Color,
    val onContainer: Color,
    val onContainerMuted: Color,
    val iconContainer: Color,
    val onIconContainer: Color,
    val pillContainer: Color,
    val onPillContainer: Color,
    val previewSurface: Color,
)

/** Resolves a bright, distinct Material You Expressive dark tonal identity for every Recall section. */
@Composable
@ReadOnlyComposable
fun expressiveCardColorsFor(cardKey: String, isYourCards: Boolean = false): ExpressiveCardColors {
    val cs: ColorScheme = MaterialTheme.colorScheme
    return when {
        // 1. Receipts — Vibrant Indigo-Lavender tonal container
        cardKey == "category-Receipts" -> {
            val container = lerp(cs.surfaceContainer, Color(0xFF4F5BFF), 0.28f)
            ExpressiveCardColors(
                container = container,
                onContainer = Color(0xFFEEF0FF),
                onContainerMuted = Color(0xFFC3C9F5),
                iconContainer = Color(0xFF8B96FF),
                onIconContainer = Color(0xFF0E1454),
                pillContainer = Color(0xFF343B7D),
                onPillContainer = Color(0xFFE4E7FF),
                previewSurface = Color(0xFF141833),
            )
        }

        // 2. Documents — Luminous Electric Sky tonal container
        cardKey == "category-Documents" || cardKey == "category-Vault" || cardKey == "category-Files" -> {
            val container = lerp(cs.surfaceContainer, Color(0xFF2E9BFF), 0.26f)
            ExpressiveCardColors(
                container = container,
                onContainer = Color(0xFFEAF6FF),
                onContainerMuted = Color(0xFFBAD8F5),
                iconContainer = Color(0xFF6BC2FF),
                onIconContainer = Color(0xFF002A4A),
                pillContainer = Color(0xFF194875),
                onPillContainer = Color(0xFFD8EFFF),
                previewSurface = Color(0xFF0F2138),
            )
        }

        // 3. Commitments — Vivid Orchid-Magenta tonal container
        cardKey == "category-Commitments" || cardKey == "category-Subscriptions" || cardKey == "category-Warranties" -> {
            val container = lerp(cs.surfaceContainer, Color(0xFFE46AD6), 0.26f)
            ExpressiveCardColors(
                container = container,
                onContainer = Color(0xFFFFECFC),
                onContainerMuted = Color(0xFFEBC0E6),
                iconContainer = Color(0xFFF59AE6),
                onIconContainer = Color(0xFF4A0A44),
                pillContainer = Color(0xFF662260),
                onPillContainer = Color(0xFFFFD8F7),
                previewSurface = Color(0xFF26122E),
            )
        }

        // 4. Captures — Fresh Emerald-Mint tonal container
        cardKey == "category-Captures" || cardKey == "category-Screenshots" || cardKey == "category-TemporaryClick" -> {
            val container = lerp(cs.surfaceContainer, Color(0xFF22D3A6), 0.24f)
            ExpressiveCardColors(
                container = container,
                onContainer = Color(0xFFE6FFF7),
                onContainerMuted = Color(0xFFB3E6D8),
                iconContainer = Color(0xFF5CE8C4),
                onIconContainer = Color(0xFF00382B),
                pillContainer = Color(0xFF115244),
                onPillContainer = Color(0xFFC8FFF0),
                previewSurface = Color(0xFF0C2627),
            )
        }

        // 5. Sticky Notes — Warm Golden-Amber tonal container
        cardKey == "category-StickyNotes" || cardKey == "category-SaveSomething" -> {
            val container = lerp(cs.surfaceContainer, Color(0xFFFFB240), 0.24f)
            ExpressiveCardColors(
                container = container,
                onContainer = Color(0xFFFFF5E6),
                onContainerMuted = Color(0xFFECD2B0),
                iconContainer = Color(0xFFFFC46B),
                onIconContainer = Color(0xFF472900),
                pillContainer = Color(0xFF633E10),
                onPillContainer = Color(0xFFFFE6C2),
                previewSurface = Color(0xFF261D15),
            )
        }

        // 6. Passwords — Vivid Royal Sapphire container
        cardKey == "category-Passwords" || cardKey == "category-Security" -> {
            ExpressiveCardColors(
                container = cs.primaryContainer,
                onContainer = cs.onPrimaryContainer,
                onContainerMuted = cs.onPrimaryContainer.copy(alpha = 0.80f),
                iconContainer = cs.primary,
                onIconContainer = cs.onPrimary,
                pillContainer = lerp(cs.primaryContainer, cs.primary, 0.25f),
                onPillContainer = cs.onPrimaryContainer,
                previewSurface = cs.surfaceContainerLow,
            )
        }

        // 7. Your Cards — Bright Aqua-Cyan tonal container
        cardKey == "category-YourCards" || isYourCards -> {
            val container = lerp(cs.surfaceContainer, Color(0xFF28C8F2), 0.24f)
            ExpressiveCardColors(
                container = container,
                onContainer = Color(0xFFE6FAFF),
                onContainerMuted = Color(0xFFB3DFEE),
                iconContainer = Color(0xFF64DCFA),
                onIconContainer = Color(0xFF003546),
                pillContainer = Color(0xFF104B63),
                onPillContainer = Color(0xFFCFF4FF),
                previewSurface = Color(0xFF0E2332),
            )
        }

        else -> ExpressiveCardColors(
            container = cs.surfaceContainerHigh,
            onContainer = cs.onSurface,
            onContainerMuted = cs.onSurfaceVariant,
            iconContainer = cs.primaryContainer,
            onIconContainer = cs.onPrimaryContainer,
            pillContainer = cs.surfaceContainerHighest,
            onPillContainer = cs.onSurface,
            previewSurface = cs.surfaceContainerLow,
        )
    }
}

enum class RecallCategory(val label: String, val tint: Color) {
    Passwords("Passwords", Color(0xFF8EB8FF)),
    Receipts("Receipts", Color(0xFF8B96FF)),
    Warranties("Warranties", Color(0xFF5CE8C4)),
    Subscriptions("Subscriptions", Color(0xFFF59AE6)),
    Files("Documents", Color(0xFF6BC2FF)),
    Screenshots("Screen Snap", Color(0xFF5CE8C4)),
    TemporaryClick("Temporary Click", Color(0xFF64DCFA)),
    Reminders("Reminders", Color(0xFF8EB8FF));
    val surface: Color get() = RecallSurface
    val border: Color get() = RecallOutline
}

val RecallVioletTile = RecallCategory.Passwords.surface
val RecallVioletText = RecallCategory.Passwords.tint
val RecallAmberTile = RecallWarning.copy(alpha = .14f).compositeOver(RecallSurface)
val RecallAmberText = RecallWarning
val RecallCoralTile = RecallWarning.copy(alpha = .14f).compositeOver(RecallSurface)
val RecallCoralText = RecallWarning
val RecallTealTile = RecallCategory.Files.surface
val RecallTealText = RecallCategory.Files.tint
val RecallSmartNotesTint: Color
    @Composable
    @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.tertiary
