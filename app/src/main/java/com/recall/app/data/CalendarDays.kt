package com.recall.app.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.util.Locale

/** One of the listed Indian festivals / public holidays ([festival]) on [date]. [daysAway] is 0 for today, and also while a multi-day festival that ends on [endDate] is under way. */
data class SpecialDay(val title: String, val date: LocalDate, val daysAway: Int, val festival: Festival, val endDate: LocalDate? = null)

enum class CalendarPlanKind { Movie, Travel }

/** A locally recognized movie or travel plan from a visible Android calendar. */
data class CalendarPlan(
    val key: String,
    val kind: CalendarPlanKind,
    val title: String,
    val date: LocalDate,
    val startAt: Long,
    val endAt: Long?,
    val isAllDay: Boolean,
    val timeZoneId: String?,
    val venue: String? = null,
    val travelType: String? = null,
    val origin: String? = null,
    val destination: String? = null,
)

/** What a calendar entry in the Birthdays calendar stands for: a [Festival.Birthday] or [Festival.Anniversary] of [name]. */
internal data class PersonalDayTitle(val kind: Festival, val name: String)

/**
 * Upcoming Indian public holidays and festivals for the Home card. The days that fall on a fixed date (and Good Friday)
 * are built in, so they show without any permission. The rest move with the lunar calendar, so they are read from the
 * phone's calendar when access is allowed. Read-only: Recall never writes to the calendar.
 * The festival methods read holiday calendars and the personal-day method reads birthday calendars. The separate
 * [upcomingPlans] method scans visible calendars for strong movie/travel signals only; unrelated events are ignored.
 * Hidden calendars are left out, and all calendar access is read-only.
 */
object CalendarDays {
    fun hasPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    internal fun isSpecialDaysCalendar(displayName: String?, owner: String?): Boolean =
        listOf(displayName, owner).any { it?.contains("holiday", ignoreCase = true) == true || it?.contains("festival", ignoreCase = true) == true }

    /** Birthdays and anniversaries are only looked for this far ahead. */
    private const val PERSONAL_HORIZON_DAYS = 30
    private const val PLAN_HORIZON_DAYS = 90

    /**
     * The next few special days, soonest first. [festivals] turns the public holidays and festivals on or off,
     * [birthdays] and [anniversaries] do the same for the people in the phone's Birthdays calendar.
     */
    suspend fun upcoming(
        context: Context,
        today: LocalDate,
        horizonDays: Int = 1,
        limit: Int = 3,
        festivals: Boolean = true,
        birthdays: Boolean = false,
        anniversaries: Boolean = false,
        /** Days the user added themselves; they always show. */
        custom: List<CustomDay> = emptyList(),
    ): List<SpecialDay> {
        val granted = hasPermission(context)
        val festivalDays = if (!festivals) emptyList() else {
            val fromCalendar = if (granted) {
                withContext(Dispatchers.IO) { runCatching { query(context, today, horizonDays) }.getOrDefault(emptyList()) }
            } else emptyList()
            IndianFestivals.soonest(IndianFestivals.builtIn(today, horizonDays) + fromCalendar, limit)
        }
        val personalDays = if (granted && (birthdays || anniversaries)) {
            withContext(Dispatchers.IO) {
                runCatching { queryPersonal(context, today, PERSONAL_HORIZON_DAYS, birthdays, anniversaries) }.getOrDefault(emptyList())
            }
        } else emptyList()
        val ownDays = (personalDays + CustomDays.upcoming(custom, today, PERSONAL_HORIZON_DAYS))
            .distinctBy { Triple(it.festival, it.date, it.title) }
        return IndianFestivals.withPersonal(festivalDays, ownDays, limit)
    }

    /**
     * Upcoming movie and travel plans from visible calendars supplied through Android's Calendar Provider.
     * Descriptions are inspected only on-device to recognize an event; they are never returned or stored.
     */
    suspend fun upcomingPlans(
        context: Context,
        today: LocalDate,
        horizonDays: Int = PLAN_HORIZON_DAYS,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<CalendarPlan> {
        if (!hasPermission(context)) return emptyList()
        return withContext(Dispatchers.IO) {
            runCatching { queryPlans(context, today, horizonDays, nowMillis) }.getOrDefault(emptyList())
        }
    }

    /** The Birthdays calendar Google builds from contacts, or any visible calendar whose name says birthday. */
    internal fun isPersonalDaysCalendar(displayName: String?, owner: String?): Boolean =
        owner?.contains("addressbook#contacts", ignoreCase = true) == true || displayName?.contains("birthday", ignoreCase = true) == true

    /** "Riya's birthday", "Riya's Birthday", "Birthday: Riya" -> (Birthday, "Riya"); the same for anniversaries. Anything else is null. */
    internal fun parsePersonalDay(title: String?): PersonalDayTitle? {
        val text = title?.trim().orEmpty()
        if (text.isEmpty()) return null
        val kind = when {
            text.contains("anniversary", ignoreCase = true) -> Festival.Anniversary
            text.contains("birthday", ignoreCase = true) -> Festival.Birthday
            else -> return null
        }
        val name = text
            .replace(Regex("(?i)[\u2019']s\\s+(birthday|anniversary).*$"), "")
            .replace(Regex("(?i)\\b(birthday|anniversary)\\b"), "")
            .trim(' ', ':', '-', '\u2013')
            .ifBlank { text }
        return PersonalDayTitle(kind, name)
    }

    /** Read-only. Only calendars that [isPersonalDaysCalendar] accepts are opened, so meetings and appointments are never read. */
    private fun queryPersonal(context: Context, today: LocalDate, horizonDays: Int, birthdays: Boolean, anniversaries: Boolean): List<SpecialDay> {
        val resolver = context.contentResolver
        val calendarIds = mutableSetOf<Long>()
        resolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.OWNER_ACCOUNT, CalendarContract.Calendars.VISIBLE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getInt(3) != 1) continue
                if (isPersonalDaysCalendar(c.getString(1), c.getString(2))) calendarIds += c.getLong(0)
            }
        }
        if (calendarIds.isEmpty()) return emptyList()

        val zone = ZoneId.systemDefault()
        val from = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = today.plusDays(horizonDays.toLong() + 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()

        val days = mutableListOf<SpecialDay>()
        resolver.query(
            uri,
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_ID),
            null, null, "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getLong(3) !in calendarIds) continue
                val parsed = parsePersonalDay(c.getString(0)) ?: continue
                if (parsed.kind == Festival.Birthday && !birthdays) continue
                if (parsed.kind == Festival.Anniversary && !anniversaries) continue
                val begin = Instant.ofEpochMilli(c.getLong(1))
                val date = (if (c.getInt(2) == 1) begin.atZone(ZoneOffset.UTC) else begin.atZone(zone)).toLocalDate()
                val away = ChronoUnit.DAYS.between(today, date).toInt()
                if (away < 0) continue
                days += SpecialDay(parsed.name, date, away, parsed.kind)
            }
        }
        return days.distinctBy { Triple(it.festival, it.date, it.title) }
    }

    private fun query(context: Context, today: LocalDate, horizonDays: Int): List<SpecialDay> {
        val resolver = context.contentResolver
        val calendarIds = mutableSetOf<Long>()
        resolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.OWNER_ACCOUNT, CalendarContract.Calendars.VISIBLE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getInt(3) != 1) continue
                if (isSpecialDaysCalendar(c.getString(1), c.getString(2))) calendarIds += c.getLong(0)
            }
        }
        if (calendarIds.isEmpty()) return emptyList()

        val zone = ZoneId.systemDefault()
        // A day either side: all-day events are stored at UTC midnight, which can fall on the neighbouring local day.
        val from = today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = today.plusDays(horizonDays.toLong() + 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()

        val days = mutableListOf<SpecialDay>()
        resolver.query(
            uri,
            arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_ID),
            null, null, "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getLong(3) !in calendarIds) continue
                val festival = IndianFestivals.match(c.getString(0)) ?: continue
                val begin = Instant.ofEpochMilli(c.getLong(1))
                val date = (if (c.getInt(2) == 1) begin.atZone(ZoneOffset.UTC) else begin.atZone(zone)).toLocalDate()
                val away = ChronoUnit.DAYS.between(today, date).toInt()
                if (away !in 0..horizonDays) continue
                days += SpecialDay(festival.displayName, date, away, festival)
            }
        }
        return days
    }

    private data class CalendarEvent(
        val eventId: Long,
        val title: String,
        val description: String,
        val location: String,
        val begin: Long,
        val end: Long,
        val allDay: Boolean,
        val timeZoneId: String?,
    )

    private data class PlanMatch(
        val kind: CalendarPlanKind,
        val title: String,
        val venue: String? = null,
        val travelType: String? = null,
        val origin: String? = null,
        val destination: String? = null,
    )

    private fun queryPlans(context: Context, today: LocalDate, horizonDays: Int, nowMillis: Long): List<CalendarPlan> {
        if (horizonDays < 0) return emptyList()
        val resolver = context.contentResolver
        val visibleCalendars = mutableSetOf<Long>()
        resolver.query(
            CalendarContract.Calendars.CONTENT_URI,
            arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.OWNER_ACCOUNT, CalendarContract.Calendars.VISIBLE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getInt(3) != 1) continue
                val name = c.getString(1)
                val owner = c.getString(2)
                // These calendars already have dedicated handling above. Ordinary visible calendars are
                // scanned for strong movie/travel signals only; other events remain untouched.
                if (isSpecialDaysCalendar(name, owner) || isPersonalDaysCalendar(name, owner)) continue
                visibleCalendars += c.getLong(0)
            }
        }
        if (visibleCalendars.isEmpty()) return emptyList()

        val systemZone = ZoneId.systemDefault()
        // Include a day on either side so UTC-backed all-day instances and unusual event time zones
        // still land in the requested local-date window.
        val from = today.minusDays(1).atStartOfDay(systemZone).toInstant().toEpochMilli()
        val to = today.plusDays(horizonDays.toLong() + 2).atStartOfDay(systemZone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            ContentUris.appendId(it, from)
            ContentUris.appendId(it, to)
        }.build()
        // Calendar IDs are numeric provider values, so embedding them avoids large bind-argument
        // lists and ensures hidden calendars never enter this query's result set.
        val visibleCalendarSelection = "${CalendarContract.Instances.CALENDAR_ID} IN (${visibleCalendars.joinToString(",")})"
        val events = mutableListOf<CalendarEvent>()
        resolver.query(
            uri,
            arrayOf(
                CalendarContract.Events.TITLE,
                CalendarContract.Events.DESCRIPTION,
                CalendarContract.Events.EVENT_LOCATION,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Events.EVENT_TIMEZONE,
            ),
            visibleCalendarSelection, null, "${CalendarContract.Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.getLong(6) !in visibleCalendars) continue
                val title = c.getString(0)?.trim().orEmpty()
                if (title.isBlank()) continue
                events += CalendarEvent(
                    eventId = c.getLong(7),
                    title = title,
                    description = c.getString(1).orEmpty(),
                    location = c.getString(2)?.trim().orEmpty(),
                    begin = c.getLong(3),
                    end = c.getLong(4),
                    allDay = c.getInt(5) == 1,
                    timeZoneId = c.getString(8),
                )
            }
        }
        if (events.isEmpty()) return emptyList()

        val cancelled = cancelledEventIds(resolver, events.map { it.eventId }.distinct())
        val lastDate = today.plusDays(horizonDays.toLong())
        val plans = events.mapNotNull { event ->
            if (event.eventId in cancelled) return@mapNotNull null
            val eventZone = event.timeZoneId?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: systemZone
            val start = Instant.ofEpochMilli(event.begin)
            val date = if (event.allDay) start.atZone(ZoneOffset.UTC).toLocalDate() else start.atZone(eventZone).toLocalDate()
            if (date < today || date > lastDate) return@mapNotNull null
            // All-day events stay visible for their local calendar date. Timed events that have already
            // started are omitted rather than presented as upcoming plans.
            if (!event.allDay && event.begin < nowMillis) return@mapNotNull null
            val match = classifyPlan(event.title, event.description, event.location) ?: return@mapNotNull null
            val stableParts = listOf(
                match.kind.name,
                event.begin.toString(),
                normalizeForMatch(event.title),
                normalizeForMatch(event.location),
            )
            val signature = stableParts.joinToString("\u0000")
            CalendarPlan(
                key = "calendar-${match.kind.name.lowercase(Locale.ROOT)}-${event.begin}-${normalizeForMatch(event.title).hashCode()}-${normalizeForMatch(event.location).hashCode()}",
                kind = match.kind,
                title = match.title,
                date = date,
                startAt = event.begin,
                endAt = event.end.takeIf { it >= event.begin },
                isAllDay = event.allDay,
                timeZoneId = event.timeZoneId,
                venue = match.venue,
                travelType = match.travelType,
                origin = match.origin,
                destination = match.destination,
            ).let { signature to it }
        }.distinctBy { it.first }.map { it.second }
        return plans.sortedWith(compareBy<CalendarPlan> { it.startAt }.thenBy { it.title.lowercase(Locale.ROOT) })
    }

    private fun cancelledEventIds(resolver: android.content.ContentResolver, ids: List<Long>): Set<Long> {
        val cancelled = mutableSetOf<Long>()
        // Keep each selection comfortably below SQLite's bind-parameter limit.
        ids.distinct().chunked(400).forEach { chunk ->
            if (chunk.isEmpty()) return@forEach
            val placeholders = List(chunk.size) { "?" }.joinToString(",")
            runCatching {
                resolver.query(
                    CalendarContract.Events.CONTENT_URI,
                    arrayOf(CalendarContract.Events._ID, CalendarContract.Events.STATUS),
                    "${CalendarContract.Events._ID} IN ($placeholders)",
                    chunk.map { it.toString() }.toTypedArray(),
                    null,
                )?.use { c ->
                    while (c.moveToNext()) {
                        if (c.getInt(1) == CalendarContract.Events.STATUS_CANCELED) cancelled += c.getLong(0)
                    }
                }
            }
        }
        return cancelled
    }

    private fun classifyPlan(title: String, description: String, location: String): PlanMatch? {
        val combined = "$title $description $location"
        val movieVenue = Regex("(?i)\\b(cinema|cinemas|multiplex|pvr|inox|cinepolis|movie\\s+theatre|movie\\s+theater)\\b")
        val titleParts = title.split(Regex("\\s*(?:—|–|-|@)\\s*"), limit = 3)
        val venueInTitle = titleParts.lastOrNull()?.takeIf { titleParts.size > 1 && movieVenue.containsMatchIn(it) }
        val timeInTitle = Regex("(?i)\\b\\d{1,2}(?::\\d{2})\\s*(?:am|pm)\\b|\\b\\d{1,2}:\\d{2}\\b").containsMatchIn(title)
        val knownFilmName = Regex("(?i)\\b(interstellar|avengers|star wars|batman|superman|spider[- ]?man|mission impossible|jurassic|fast and furious|dune|avatar|deadpool|john wick|transformers|godzilla)\\b").containsMatchIn(title)
        val explicitMovieLabel = Regex("(?i)^\\s*(?:movie|film)\\s*[:–—-]").containsMatchIn(title)
        val movieActivity = Regex("(?i)\\b(movie night|film night|cinema night|movie tickets?|film tickets?|movie booking|cinema booking|screening|showtime|bookmyshow|paytm insider)\\b").containsMatchIn(combined)
        val genericActivity = Regex("(?i)\\b(meeting|appointment|class|lecture|call|office|work|lunch|dinner|birthday|doctor|dentist|errand|reminder)\\b").containsMatchIn(title)
        val venueContext = movieVenue.containsMatchIn(location) || venueInTitle != null
        val moviePlan = explicitMovieLabel || movieActivity ||
            (venueContext && titleParts.first().trim().length >= 3 && !genericActivity) ||
            (knownFilmName && timeInTitle)

        val hasFromToRoute = Regex("(?i)\\b(?:flight|train|bus|airline|rail|travel|trip|journey|drive)\\b.{0,60}\\bfrom\\s+.+?\\s+to\\s+.+|\\bfrom\\s+.+?\\s+to\\s+.+?\\b(?:flight|train|bus|airline|rail|travel|trip|journey|drive)\\b").containsMatchIn(combined)
        val destinationPhrase = Regex("(?i)\\b(?:flight|train|bus|trip|journey|travel)\\s+(?:to|for)\\s+\\S+").containsMatchIn(combined)
        val hotelStay = Regex("(?i)\\b(?:hotel|resort|homestay)\\b.{0,32}\\b(?:check.?in|check.?out|booking|reservation)\\b|\\b(?:check.?in|check.?out)\\b.{0,32}\\b(?:hotel|resort|homestay)\\b").containsMatchIn(combined)
        val roadTrip = Regex("(?i)\\broad\\s+trip\\b|\\btrip\\s+to\\s+\\S+").containsMatchIn(combined)
        val flightNumber = Regex("(?i)\\b(?:6e|ai|uk|sg|ix|qp|g8|i5|indigo|air\\s*india|vistara)\\s*-?\\s*\\d{2,4}\\b").containsMatchIn(title)
        val knownTrain = Regex("(?i)\\b(?:vande\\s+bharat|rajdhani|shatabdi|duronto|gatimaan|intercity)\\b").containsMatchIn(title)
        val bookingTransport = Regex("(?i)\\b(?:flight|airline|train|bus|rail|airport|boarding)\\b.{0,40}\\b(?:ticket|booking|reservation|journey|departure)\\b|\\b(?:ticket|booking|reservation|journey|departure)\\b.{0,40}\\b(?:flight|airline|train|bus|rail|airport|boarding)\\b").containsMatchIn(combined)
        val bookingProviderPlan = Regex("(?i)\\b(?:makemytrip|goibibo|ixigo|cleartrip|booking\\.com|irctc|redbus)\\b").containsMatchIn(combined) &&
            Regex("(?i)\\b(?:ticket|booking|reservation|hotel|flight|train|bus|trip|check.?in)\\b").containsMatchIn(combined)
        val travelType = when {
            Regex("(?i)\\b(?:flight|airline|airport|boarding)\\b").containsMatchIn(combined) || flightNumber -> "Flight"
            Regex("(?i)\\b(?:train|railway|rail)\\b").containsMatchIn(combined) || knownTrain -> "Train"
            Regex("(?i)\\bbus\\b").containsMatchIn(combined) -> "Bus"
            hotelStay -> "Hotel stay"
            roadTrip -> "Road trip"
            destinationPhrase || hasFromToRoute -> "Trip"
            else -> null
        }
        val travelPlan = destinationPhrase || hasFromToRoute || hotelStay || roadTrip || flightNumber || knownTrain || bookingTransport || bookingProviderPlan

        return when {
            moviePlan && !travelPlan -> PlanMatch(
                kind = CalendarPlanKind.Movie,
                title = movieDisplayTitle(title, venueInTitle).ifBlank { "Movie plan" },
                venue = (location.takeIf(String::isNotBlank) ?: venueInTitle)?.let(::safeDisplayTitle)?.takeIf(String::isNotBlank),
            )
            travelPlan && !moviePlan -> {
                // Only extracted route details are displayed; raw descriptions and booking codes stay private.
                val route = extractRoute(title) ?: extractRoute(description)
                PlanMatch(
                    kind = CalendarPlanKind.Travel,
                    title = safeDisplayTitle(title).ifBlank { "Travel plan" },
                    venue = safeDisplayTitle(location).takeIf(String::isNotBlank),
                    travelType = travelType ?: "Travel",
                    origin = route?.first,
                    destination = route?.second ?: extractDestination(title) ?: extractDestination(description),
                )
            }
            else -> null // Ambiguous entries remain ordinary calendar events.
        }
    }

    private fun movieDisplayTitle(title: String, venueInTitle: String?): String {
        var clean = if (venueInTitle != null) title.removeSuffix(venueInTitle).trim().trimEnd('—', '–', '-', '@') else title.trim()
        clean = Regex("(?i)^\\s*(?:movie|film)\\s*[:–—-]\\s*").replace(clean, "")
        return safeDisplayTitle(clean).ifBlank { safeDisplayTitle(title) }
    }

    private fun safeDisplayTitle(title: String): String {
        val withoutReference = Regex("(?i)(?:\\s*[|,;—–-]?\\s*)(?:pnr|booking\\s*(?:reference|ref|id)?|confirmation\\s*(?:code|number|no)?|reservation\\s*(?:code|number|no)?|order\\s*id|ticket\\s*(?:id|number|no))\\s*[:#-]?\\s*[A-Z0-9-]+.*$")
            .replace(title.trim(), "")
        val withoutTime = Regex("(?i)\\s*(?:—|–|-|@)\\s*\\d{1,2}(?::\\d{2})?\\s*(?:am|pm)?\\s*$").replace(withoutReference, "").trim()
        return withoutTime.ifBlank { withoutReference }
    }

    private fun extractRoute(text: String): Pair<String, String>? {
        val match = Regex("(?i)\\bfrom\\s+(.+?)\\s+to\\s+(.+?)(?=\\s*(?:[|;.\\n]|\\d{1,2}:\\d{2}|$))").find(text) ?: return null
        return cleanRoutePart(match.groupValues[1]) to cleanRoutePart(match.groupValues[2])
    }

    private fun extractDestination(text: String): String? {
        val explicit = Regex("(?i)\\b(?:flight|train|bus|trip|journey|travel)\\s+(?:to|for)\\s+(.+?)(?=\\s*(?:[|;.\\n]|\\d{1,2}:\\d{2}|$))").find(text)?.groupValues?.get(1)
            ?: Regex("(?i)\\b(?:check.?in|check.?out)\\s*(?:[-—–:]\\s*|in\\s+)([A-Z][\\p{L} .'-]{1,40})").find(text)?.groupValues?.get(1)
        return explicit?.let(::cleanRoutePart)?.takeIf(String::isNotBlank)
    }

    private fun cleanRoutePart(value: String): String = value
        .replace(Regex("(?i)\\b(?:pnr|booking|confirmation|reference|ref|ticket|order)\\b.*$"), "")
        .replace(Regex("(?i)\\s+(?:at|on)\\s+\\d{1,2}.*$"), "")
        .replace(Regex("\\s*(?:—|–|-|@)\\s*$"), "")
        .trim(' ', ',', '.', ':', ';', '-', '—', '–')

    private fun normalizeForMatch(value: String): String = value.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
}
