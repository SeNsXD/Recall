package com.recall.app.reminders

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.regex.Pattern

data class ExtractedTimeCandidate(
    val date: LocalDate,
    val time: LocalTime,
    val scheduledAt: Long,
    val textSnippet: String,
    val originalMatch: String,
)

object ImageTimeExtractor {

    /**
     * Inspects OCR text extracted from an image, finds all time and date expressions,
     * calculates their target epoch millis, and provides surrounding context snippets.
     */
    fun extractCandidates(fullText: String, nowMillis: Long = System.currentTimeMillis()): List<ExtractedTimeCandidate> {
        val clean = fullText.replace("\r", "").replace(Regex("\\s+"), " ")
        val zone = ZoneId.systemDefault()
        val clock = Clock.fixed(Instant.ofEpochMilli(nowMillis), zone)
        val nowDateTime = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val today = nowDateTime.toLocalDate()
        val currentTime = nowDateTime.toLocalTime()

        val candidates = mutableListOf<ExtractedTimeCandidate>()

        // 1. Try parsing full sentences or lines with ReminderParser
        val lines = fullText.split("\n").map { it.trim() }.filter { it.isNotBlank() }
        lines.forEach { line ->
            val parsed = ReminderParser.parse(line, clock)
            val time = parsed.time ?: return@forEach
            // An explicit date that has already passed can't be turned into a reminder.
            if (parsed.problem != null && parsed.dateSpecified) return@forEach
            var targetDate = parsed.date ?: today
            var epochMillis = parsed.scheduledAt
                ?: targetDate.atTime(time).atZone(zone).toInstant().toEpochMilli()
            // "7am" with no date means the next time that clock time happens, not earlier today.
            if (epochMillis <= nowMillis && !parsed.dateSpecified) {
                targetDate = targetDate.plusDays(1)
                epochMillis = targetDate.atTime(time).atZone(zone).toInstant().toEpochMilli()
            }
            if (epochMillis <= nowMillis) return@forEach
            candidates.add(
                ExtractedTimeCandidate(
                    date = targetDate,
                    time = time,
                    scheduledAt = epochMillis,
                    textSnippet = line.take(120),
                    originalMatch = line
                )
            )
        }

        if (candidates.isNotEmpty()) {
            return candidates.distinctBy { it.scheduledAt }
        }

        // 2. Regex fallback for discrete time patterns (e.g. "3:42 PM", "15:42", "7:30 PM", "11:05 AM")
        val pattern = Pattern.compile("(?i)\\b(\\d{1,2}):(\\d{2})\\s*(AM|PM)?\\b")
        val matcher = pattern.matcher(clean)

        while (matcher.find()) {
            val hour = matcher.group(1)?.toIntOrNull() ?: continue
            val minute = matcher.group(2)?.toIntOrNull() ?: continue
            val ampm = matcher.group(3)

            if (minute !in 0..59) continue
            val isPm = ampm?.equals("PM", ignoreCase = true) == true
            val h24: Int? = when {
                ampm != null && hour !in 1..12 -> null
                ampm != null && isPm && hour < 12 -> hour + 12
                ampm != null && !isPm && hour == 12 -> 0
                ampm != null -> hour
                hour !in 0..23 -> null // 24:00 is not a valid time; 00:30 is midnight
                else -> hour
            }
            if (h24 == null) continue

            val localTime = LocalTime.of(h24, minute)
            val targetDate = if (localTime.isBefore(currentTime)) today.plusDays(1) else today
            val epochMillis = targetDate.atTime(localTime).atZone(zone).toInstant().toEpochMilli()

            val start = (matcher.start() - 30).coerceAtLeast(0)
            val end = (matcher.end() + 30).coerceAtMost(clean.length)
            val snippet = clean.substring(start, end).trim()

            candidates.add(
                ExtractedTimeCandidate(
                    date = targetDate,
                    time = localTime,
                    scheduledAt = epochMillis,
                    textSnippet = snippet,
                    originalMatch = matcher.group(0) ?: ""
                )
            )
        }

        return candidates.distinctBy { it.scheduledAt }
    }
}
