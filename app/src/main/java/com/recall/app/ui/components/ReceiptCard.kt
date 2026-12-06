package com.recall.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.LocalGroceryStore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.recall.app.data.ReceiptDetails
import com.recall.app.data.local.KnowledgeEntity
import com.recall.app.ui.theme.RecallCategory
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** "12 Oct", or "12 Oct 2025" when the receipt is from an earlier year. */
internal fun receiptDateText(millis: Long): String {
    val sameYear = Calendar.getInstance().get(Calendar.YEAR) == Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.YEAR)
    return SimpleDateFormat(if (sameYear) "d MMM" else "d MMM yyyy", Locale.ENGLISH).format(Date(millis))
}

/** "₹1,248" / "$426.50". */
internal fun receiptAmountText(amount: Double, currency: String = "₹"): String = currency + subscriptionPriceText(amount)

internal val ReceiptCurrencies = com.recall.app.data.ReceiptMeta.currencies

/** Backward-compatible UI facade delegating to [com.recall.app.data.ReceiptMeta]. */
internal object ReceiptMeta {
    fun parse(
        note: String?,
        fallbackTitle: String = "",
        fallbackCreatedAt: Long? = null,
        fallbackExpiresAt: Long? = null,
    ): ReceiptDetails = com.recall.app.data.ReceiptMeta.parse(note, fallbackTitle, fallbackCreatedAt, fallbackExpiresAt)

    fun compose(details: ReceiptDetails): String? = com.recall.app.data.ReceiptMeta.compose(details)

    fun parseCurrency(note: String?): String = com.recall.app.data.ReceiptMeta.parseCurrency(note)

    fun composeNote(currency: String, rawNote: String?, existingNote: String? = null): String? =
        com.recall.app.data.ReceiptMeta.composeNote(currency, rawNote, existingNote)

    fun withCurrency(existingNote: String?, newCurrency: String): String? =
        com.recall.app.data.ReceiptMeta.withCurrency(existingNote, newCurrency)

    fun cleanUserNote(note: String?): String = com.recall.app.data.ReceiptMeta.cleanUserNote(note)
}

internal data class ReceiptCategoryStyle(
    val icon: ImageVector,
    val container: Color,
    val accent: Color,
)

internal fun receiptCategoryStyle(category: String?): ReceiptCategoryStyle = when (category) {
    "Food & Dining" -> ReceiptCategoryStyle(Icons.Outlined.Restaurant, Color(0xFF281912), Color(0xFFFFB784))
    "Groceries" -> ReceiptCategoryStyle(Icons.Outlined.LocalGroceryStore, Color(0xFF10261C), Color(0xFF6FE6AD))
    "Shopping" -> ReceiptCategoryStyle(Icons.Outlined.ShoppingBag, Color(0xFF24162A), Color(0xFFE7A8FF))
    "Travel" -> ReceiptCategoryStyle(Icons.Outlined.DirectionsCar, Color(0xFF102130), Color(0xFF7FD2FF))
    "Bills & Utilities" -> ReceiptCategoryStyle(Icons.Outlined.Bolt, Color(0xFF29210F), Color(0xFFFFD670))
    "Health" -> ReceiptCategoryStyle(Icons.Outlined.MedicalServices, Color(0xFF2B141C), Color(0xFFFF9DB8))
    "Tech" -> ReceiptCategoryStyle(Icons.Outlined.Devices, Color(0xFF151C31), Color(0xFF9BB8FF))
    else -> ReceiptCategoryStyle(Icons.Outlined.ReceiptLong, Color(0xFF112622), RecallCategory.Receipts.tint)
}

internal fun receiptReturnBadge(returnUntilMillis: Long?, nowMillis: Long = System.currentTimeMillis()): Pair<String, Boolean>? {
    if (returnUntilMillis == null) return null
    val diffDays = TimeUnit.MILLISECONDS.toDays(returnUntilMillis - nowMillis)
    return when {
        diffDays < 0 -> "Return ended" to false
        diffDays == 0L -> "Return today" to true
        diffDays <= 7L -> "Return · ${diffDays}d left" to true
        else -> "Return by ${receiptDateText(returnUntilMillis)}" to true
    }
}

/**
 * Material You Expressive summary hero shown at the top of the Receipts screen.
 * Pure dark tonal fills with zero white glare or translucent outlines.
 */
@Composable
fun ReceiptsSummaryHeader(
    allReceipts: List<KnowledgeEntity>,
    filteredReceipts: List<KnowledgeEntity>,
    isFiltered: Boolean,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeList = if (isFiltered) filteredReceipts else allReceipts
    val totalsByCurrency = remember(activeList) {
        activeList.mapNotNull { r ->
            val amt = r.amount ?: return@mapNotNull null
            ReceiptMeta.parseCurrency(r.note) to amt
        }.groupBy({ it.first }, { it.second })
            .mapValues { (_, values) -> values.sum() }
            .entries
            .sortedByDescending { it.value }
    }
    val nowCal = remember { Calendar.getInstance() }
    val thisMonthTotal = remember(allReceipts) {
        val monthYear = nowCal.get(Calendar.YEAR) to nowCal.get(Calendar.MONTH)
        val primaryCurrency = totalsByCurrency.firstOrNull()?.key ?: "₹"
        val sum = allReceipts.mapNotNull { r ->
            val details = ReceiptMeta.parse(r.note, r.title, r.createdAt, r.expiresAt)
            if (details.currency != primaryCurrency) return@mapNotNull null
            val millis = details.purchaseDateMillis ?: r.createdAt
            val cal = Calendar.getInstance().apply { timeInMillis = millis }
            if (cal.get(Calendar.YEAR) == monthYear.first && cal.get(Calendar.MONTH) == monthYear.second) r.amount else null
        }.sum()
        primaryCurrency to sum
    }
    val activeReturns = remember(allReceipts) {
        val now = System.currentTimeMillis()
        allReceipts.count { r ->
            val exp = ReceiptMeta.parse(r.note, r.title, r.createdAt, r.expiresAt).returnUntilMillis
            exp != null && exp >= now
        }
    }

    val heroTint = RecallCategory.Receipts.tint
    val heroStart = Color(0xFF0E2420)
    val heroEnd = Color(0xFF131D29)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(heroStart, heroEnd)))
            .padding(horizontal = 18.dp, vertical = 16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (isFiltered) "FILTERED SPEND" else "TRACKED RECEIPTS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.1.sp,
                        ),
                        color = heroTint,
                    )
                    val headline = when {
                        totalsByCurrency.isEmpty() -> "${activeList.size} saved"
                        totalsByCurrency.size == 1 -> receiptAmountText(totalsByCurrency[0].value, totalsByCurrency[0].key)
                        else -> totalsByCurrency.take(2).joinToString(" · ") { receiptAmountText(it.value, it.key) }
                    }
                    Text(
                        text = headline,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFF3F8F6),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Surface(
                    onClick = onAddClick,
                    shape = RoundedCornerShape(18.dp),
                    color = heroTint,
                    contentColor = Color(0xFF052019),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(
                            "Add",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReceiptMetricChip(
                    label = "This month",
                    value = if (thisMonthTotal.second > 0) receiptAmountText(thisMonthTotal.second, thisMonthTotal.first) else "—",
                    accent = heroTint,
                    modifier = Modifier.weight(1f),
                )
                ReceiptMetricChip(
                    label = if (isFiltered) "Showing" else "Receipts",
                    value = "${activeList.size}",
                    accent = Color(0xFF9BB8FF),
                    modifier = Modifier.weight(1f),
                )
                ReceiptMetricChip(
                    label = "Returns",
                    value = if (activeReturns > 0) "$activeReturns open" else "None",
                    accent = if (activeReturns > 0) Color(0xFFFFD670) else Color(0xFF8C97AB),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ReceiptMetricChip(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color(0xFF0B1418))
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF91A1AE),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Material You Expressive receipt card with zero white glare or translucent outlines.
 * Displays receipt photo/PDF/category hero, amount pill, merchant, purchase date,
 * category & payment badges, return window indicator, and one-tap split bill action.
 */
@Composable
fun ReceiptCard(
    title: String,
    dateText: String,
    amountText: String?,
    preview: File?,
    image: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    gallery: Boolean = false,
    locked: Boolean = false,
    category: String? = null,
    paymentMethod: String? = null,
    returnUntilMillis: Long? = null,
    fileExtension: String? = null,
    onSplit: (() -> Unit)? = null,
    menu: (@Composable ColumnScope.(close: () -> Unit) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val style = remember(category) { receiptCategoryStyle(category) }
    val returnBadge = remember(returnUntilMillis) { receiptReturnBadge(returnUntilMillis) }

    Surface(
        modifier = modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick),
        shape = shape,
        color = colors.surfaceContainer,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (gallery) 228.dp else 132.dp)
                    .background(if (locked) colors.surfaceContainerHigh else style.container),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    locked -> {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.surfaceContainerHighest),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Lock, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(24.dp))
                        }
                    }
                    image && preview?.isFile == true -> {
                        AsyncImage(
                            model = preview,
                            contentDescription = "Receipt image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color(0x33000000), Color.Transparent, Color(0xAA07090E)),
                                    ),
                                ),
                        )
                    }
                    preview?.isFile == true -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(style.accent.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Outlined.Description, null, tint = style.accent, modifier = Modifier.size(24.dp))
                            }
                            Text(
                                text = (fileExtension?.uppercase()?.ifBlank { "FILE" } ?: "FILE"),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = style.accent,
                            )
                        }
                    }
                    else -> {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(style.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(style.icon, null, tint = style.accent, modifier = Modifier.size(26.dp))
                        }
                    }
                }

                // Category badge (top-left) when unlocked and categorized
                if (!locked && !category.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xD9090D14))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = category.substringBefore(" &"),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 10.sp),
                            color = style.accent,
                            maxLines = 1,
                        )
                    }
                }

                // Floating amount pill (bottom-start)
                if (!locked && amountText != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xE8070B11))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = amountText,
                            color = style.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }

                // Overflow menu button (top-end)
                if (!locked && menu != null) {
                    var open by remember { mutableStateOf(false) }
                    Box(Modifier.align(Alignment.TopEnd).padding(6.dp)) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(0xCC070B11))
                                .clickable { open = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.MoreVert, "Receipt options", tint = Color(0xFFE7ECF4), modifier = Modifier.size(17.dp))
                        }
                        RecallDropdownMenu(expanded = open, onDismissRequest = { open = false }) { menu { open = false } }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val metaLine = remember(dateText, paymentMethod, locked) {
                            if (locked) "Unlock to view"
                            else listOfNotNull(
                                dateText.takeIf { it.isNotBlank() },
                                paymentMethod?.takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                        }
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (!locked && onSplit != null) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(style.accent.copy(alpha = 0.14f))
                                .clickable(onClick = onSplit),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Outlined.Groups, "Split bill", tint = style.accent, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                if (!locked && returnBadge != null) {
                    val (label, active) = returnBadge
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) Color(0xFF231F10) else colors.surfaceContainerHigh)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = if (active) Color(0xFFFFD670) else colors.onSurfaceVariant,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                            color = if (active) Color(0xFFFFD670) else colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
