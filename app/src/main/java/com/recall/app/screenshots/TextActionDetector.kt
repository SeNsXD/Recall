package com.recall.app.screenshots

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import com.recall.app.reminders.ImageTimeExtractor
import com.recall.app.util.SensitiveClipboardHelper
import java.util.regex.Pattern

enum class ActionKind {
    PHONE,
    ADDRESS,
    DATE_EVENT,
    URL,
    EMAIL,
    OTP
}

data class DetectedAction(
    val kind: ActionKind,
    val label: String,
    val value: String,
    val epochMillis: Long? = null
)

object TextActionDetector {

    private val PHONE_PATTERN = Pattern.compile("""(?:\+?\d{1,3}[-.\s]?)?\(?\d{3}\)?[-.\s]?\d{3}[-.\s]?\d{4}|\b\d{10}\b""")
    private val EMAIL_PATTERN = Pattern.compile("""\b[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,}\b""")
    private val URL_PATTERN = Pattern.compile("""(?i)\b(?:https?://|www\.)[^\s<>"{}|\\^`]+""")
    private val OTP_PATTERN = Pattern.compile("""(?i)\b(?:code|otp|pin|verification|login|passcode|secret)\b[^\r\n0-9]{0,25}(\b\d{4,8}\b)|(\b\d{4,8}\b)[^\r\n]{0,25}\b(?:is your (?:otp|code|verification|login))\b""")
    private val ADDRESS_PATTERN = Pattern.compile("""(?i)\b\d{1,5}\s+[A-Za-z0-9\s.,]+(?:\b(?:Street|St|Avenue|Ave|Road|Rd|Boulevard|Blvd|Drive|Dr|Lane|Ln|Way|Court|Ct|Circle|Cir)\b)""")

    fun detectActions(text: String): List<DetectedAction> {
        val actions = mutableListOf<DetectedAction>()
        if (text.isBlank()) return actions

        // 1. Detect OTP / Verification codes
        val otpMatcher = OTP_PATTERN.matcher(text)
        if (otpMatcher.find()) {
            val code = otpMatcher.group(1) ?: otpMatcher.group(2)
            if (code != null) {
                actions.add(DetectedAction(ActionKind.OTP, "Copy Code ($code)", code))
            }
        }

        // 2. Detect URLs
        val urlMatcher = URL_PATTERN.matcher(text)
        while (urlMatcher.find()) {
            var url = urlMatcher.group()
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
                url = "https://$url"
            }
            actions.add(DetectedAction(ActionKind.URL, "Open Link", url))
        }

        // 3. Detect Phone numbers
        val phoneMatcher = PHONE_PATTERN.matcher(text)
        while (phoneMatcher.find()) {
            val phone = phoneMatcher.group()
            // Exclude common timestamps or short digits
            if (phone.replace(Regex("[^0-9]"), "").length in 7..15) {
                actions.add(DetectedAction(ActionKind.PHONE, "Call $phone", phone))
            }
        }

        // 4. Detect Emails
        val emailMatcher = EMAIL_PATTERN.matcher(text)
        while (emailMatcher.find()) {
            val email = emailMatcher.group()
            actions.add(DetectedAction(ActionKind.EMAIL, "Email $email", email))
        }

        // 5. Detect Addresses
        val addrMatcher = ADDRESS_PATTERN.matcher(text)
        if (addrMatcher.find()) {
            val address = addrMatcher.group().trim()
            actions.add(DetectedAction(ActionKind.ADDRESS, "Map: ${address.take(24)}", address))
        }

        // 6. Detect Dates / Times via ImageTimeExtractor
        val candidates = ImageTimeExtractor.extractCandidates(text)
        candidates.firstOrNull()?.let { candidate ->
            actions.add(
                DetectedAction(
                    ActionKind.DATE_EVENT,
                    "Calendar: ${candidate.originalMatch.take(24)}",
                    candidate.textSnippet,
                    epochMillis = candidate.scheduledAt
                )
            )
        }

        return actions.distinctBy { "${it.kind}_${it.value}" }.take(6)
    }

    fun executeAction(
        context: Context,
        action: DetectedAction,
        onConfirmUrl: (String) -> Unit,
        onMessage: (String) -> Unit
    ) {
        when (action.kind) {
            ActionKind.OTP -> {
                SensitiveClipboardHelper.copySensitive(context, "Verification code", action.value)
                onMessage("Code copied to clipboard (clears in 30s)")
            }
            ActionKind.URL -> {
                // Open confirmation dialog before visiting URL
                onConfirmUrl(action.value)
            }
            ActionKind.PHONE -> {
                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${action.value}"))
                launchSafely(context, intent, onMessage)
            }
            ActionKind.EMAIL -> {
                val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${action.value}"))
                launchSafely(context, intent, onMessage)
            }
            ActionKind.ADDRESS -> {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(action.value)}"))
                launchSafely(context, intent, onMessage)
            }
            ActionKind.DATE_EVENT -> {
                val intent = Intent(Intent.ACTION_INSERT)
                    .setData(CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, action.epochMillis ?: System.currentTimeMillis())
                    .putExtra(CalendarContract.Events.TITLE, action.value.take(40))
                launchSafely(context, intent, onMessage)
            }
        }
    }

    private fun launchSafely(context: Context, intent: Intent, onMessage: (String) -> Unit) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            onMessage("No app available to handle this action")
        } catch (e: Exception) {
            onMessage("Could not open action: ${e.localizedMessage ?: "Unknown error"}")
        }
    }
}
