package com.recall.app.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The public holidays and festivals of India that Recall shows on the Home "All clear" card, in calendar order.
 * [aliases] are the other spellings a holiday calendar may use for the same day (Google writes "Id-ul-Zuha" where
 * people say "Bakrid"). Matching is done by [IndianFestivals.match].
 */
enum class Festival(
    val displayName: String,
    /** Shown beside the name and, large and faint, as the card's festival mark. */
    val emoji: String,
    /** A short wish shown as the card headline on the day itself. Null where a wish would be out of place. */
    val greeting: String?,
    val aliases: List<String>,
    /** Titles that look like this festival but are a different day (for example "Christmas Eve"). */
    val notThese: List<String> = emptyList(),
) {
    RepublicDay("Republic Day", "\uD83C\uDDEE\uD83C\uDDF3", "Happy Republic Day", listOf("republic day")),
    MakarSankranti("Makar Sankranti", "\uD83E\uDE81", "Happy Makar Sankranti", listOf("makar sankranti", "makara sankranti")),
    Pongal("Pongal", "\uD83C\uDF3E", "Happy Pongal", listOf("pongal")),
    MahaShivratri("Maha Shivratri", "\uD83D\uDD31", "Happy Maha Shivratri", listOf("maha shivratri", "maha shivaratri", "mahashivratri", "shivaratri", "shivratri")),
    Holi("Holi", "\uD83C\uDFA8", "Happy Holi", listOf("holi")),
    EidUlFitr("Eid-ul-Fitr", "\uD83C\uDF19", "Eid Mubarak", listOf("eid ul fitr", "eid al fitr", "id ul fitr", "idul fitr", "ramzan id", "ramadan eid")),
    RamNavami("Ram Navami", "\uD83C\uDFF9", "Happy Ram Navami", listOf("ram navami", "rama navami")),
    MahavirJayanti("Mahavir Jayanti", "\uD83D\uDE4F", "Happy Mahavir Jayanti", listOf("mahavir jayanti", "mahavira jayanti", "mahavir janma kalyanak")),
    GoodFriday("Good Friday", "\u271D\uFE0F", null, listOf("good friday")),
    Baisakhi("Baisakhi", "\uD83C\uDF3B", "Happy Baisakhi", listOf("baisakhi", "vaisakhi", "vaishakhi")),
    BuddhaPurnima("Buddha Purnima", "\u2638\uFE0F", "Happy Buddha Purnima", listOf("buddha purnima", "buddha jayanti", "vesak")),
    EidUlAdha("Eid-ul-Adha (Bakrid)", "\uD83D\uDD4C", "Eid Mubarak", listOf("eid ul adha", "eid al adha", "id ul zuha", "id ul adha", "bakrid", "bakr id", "bakri id")),
    Muharram("Muharram", "\uD83C\uDF19", null, listOf("muharram", "ashura")),
    RathYatra("Rath Yatra", "\uD83D\uDED5", "Happy Rath Yatra", listOf("rath yatra", "ratha yatra")),
    IndependenceDay("Independence Day", "\uD83C\uDDEE\uD83C\uDDF3", "Happy Independence Day", listOf("independence day")),
    EidEMilad("Eid-e-Milad", "\uD83C\uDF19", "Eid-e-Milad Mubarak", listOf("eid e milad", "id e milad", "milad un nabi", "milad i sherif", "mawlid")),
    RakshaBandhan("Raksha Bandhan", "\uD83C\uDF80", "Happy Raksha Bandhan", listOf("raksha bandhan", "rakshabandhan")),
    KrishnaJanmashtami("Krishna Janmashtami", "\uD83E\uDD9A", "Happy Janmashtami", listOf("krishna janmashtami", "janmashtami", "janmashtmi")),
    GaneshChaturthi("Ganesh Chaturthi", "\uD83D\uDC18", "Ganpati Bappa Morya", listOf("ganesh chaturthi", "ganesha chaturthi", "vinayaka chaturthi")),
    GandhiJayanti("Gandhi Jayanti", "\uD83D\uDD4A\uFE0F", null, listOf("gandhi jayanti")),
    DurgaPuja("Durga Puja", "\uD83C\uDF3A", "Shubho Durga Puja", listOf("durga puja", "durga ashtami", "maha ashtami", "maha saptami", "maha navami")),
    Dussehra("Dussehra (Vijayadashami)", "\uD83D\uDD25", "Happy Dussehra", listOf("dussehra", "dasara", "dasehra", "dusshera", "vijayadashami", "vijaya dashami")),
    Diwali("Diwali (Deepavali)", "\uD83E\uDE94", "Happy Diwali", listOf("diwali", "deepavali", "deepawali", "dipavali")),
    ChhathPuja("Chhath Puja", "\uD83C\uDF05", "Happy Chhath Puja", listOf("chhath puja", "chhath", "chath puja")),
    GuruNanakJayanti("Guru Nanak Jayanti", "\uD83D\uDE4F", "Happy Gurpurab", listOf("guru nanak jayanti", "guru nanak birthday", "guru nanak s birthday", "guru nanak dev", "gurpurab", "guru purab")),
    Christmas("Christmas", "\uD83C\uDF84", "Merry Christmas", listOf("christmas", "christmas day"), notThese = listOf("christmas eve")),
    NewYear("New Year's Day", "\uD83C\uDF86", "Happy New Year", listOf("new year", "new year s day"), notThese = listOf("new year eve", "new year s eve")),

    // Personal days read from the phone's Birthdays calendar (see CalendarDays). They have no aliases, so [IndianFestivals.match]
    // never returns them for a holiday calendar's entries.
    Birthday("Birthday", "\uD83C\uDF82", "Happy Birthday", emptyList()),
    Anniversary("Anniversary", "\uD83D\uDC8D", "Happy Anniversary", emptyList()),

    /** Any other day the user added themselves (see [CustomDays]). The card's headline is the day's own name. */
    Custom("Event", "\u2728", null, emptyList());

    /** A birthday or anniversary of someone the user knows, rather than a public festival. */
    val isPersonal: Boolean get() = this == Birthday || this == Anniversary

    /** A day that comes from the user (their calendar's Birthdays or the days they added) rather than the festival list. */
    val isOwn: Boolean get() = isPersonal || this == Custom
}

object IndianFestivals {
    /** Lower case, with punctuation turned into spaces, so "Id-ul-Zuha" and "id ul zuha" compare equal. */
    internal fun normalize(text: String): String =
        " " + text.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim() + " "

    /** The festival a calendar entry's title stands for, or null if it is not one of the listed days. */
    fun match(title: String?): Festival? {
        if (title.isNullOrBlank()) return null
        val padded = normalize(title)
        return Festival.entries.firstOrNull { f ->
            f.notThese.none { padded.contains(normalize(it)) } &&
                f.aliases.any { padded.contains(normalize(it)) }
        }
    }

    /**
     * The listed days that fall on the same date every year, plus Good Friday (worked out from Easter), so they show
     * even when calendar access is off. The other festivals move with the lunar calendar and come from the phone's
     * holiday calendar.
     */
    fun builtIn(today: LocalDate, horizonDays: Int = 60): List<SpecialDay> {
        val days = mutableListOf<SpecialDay>()
        for (year in today.year..today.plusDays(horizonDays.toLong()).year) {
            listOf(
                Festival.RepublicDay to LocalDate.of(year, 1, 26),
                Festival.IndependenceDay to LocalDate.of(year, 8, 15),
                Festival.GandhiJayanti to LocalDate.of(year, 10, 2),
                Festival.Christmas to LocalDate.of(year, 12, 25),
                Festival.NewYear to LocalDate.of(year, 1, 1),
                Festival.GoodFriday to easterSunday(year).minusDays(2),
            ).forEach { (festival, date) ->
                val away = ChronoUnit.DAYS.between(today, date).toInt()
                if (away in 0..horizonDays) days += SpecialDay(festival.displayName, date, away, festival)
            }
        }
        // Moving festivals whose 2026 dates are known, so they show (and an ongoing one keeps showing) without calendar access.
        MOVING_2026.forEach { (festival, start, end) ->
            if (today.isAfter(end)) return@forEach
            val away = maxOf(0, ChronoUnit.DAYS.between(today, start).toInt())
            if (away <= horizonDays) days += SpecialDay(festival.displayName, start, away, festival, end.takeIf { it != start })
        }
        return days
    }

    /** 2026 dates (start, end) of the listed festivals that move each year. Moon-sighted days (Eids, Muharram) can shift by a day. */
    private val MOVING_2026 = listOf(
        d(Festival.MakarSankranti, 1, 14), d(Festival.Pongal, 1, 14, 1, 17), d(Festival.MahaShivratri, 2, 15),
        d(Festival.Holi, 3, 4), d(Festival.EidUlFitr, 3, 20, 3, 21), d(Festival.RamNavami, 3, 26),
        d(Festival.MahavirJayanti, 3, 31), d(Festival.Baisakhi, 4, 13), d(Festival.BuddhaPurnima, 5, 1),
        d(Festival.EidUlAdha, 5, 27), d(Festival.Muharram, 6, 26), d(Festival.RathYatra, 7, 16),
        d(Festival.EidEMilad, 8, 26), d(Festival.RakshaBandhan, 8, 28), d(Festival.KrishnaJanmashtami, 9, 4),
        d(Festival.GaneshChaturthi, 9, 14), d(Festival.DurgaPuja, 10, 16, 10, 21), d(Festival.Dussehra, 10, 20),
        d(Festival.Diwali, 11, 8), d(Festival.ChhathPuja, 11, 14, 11, 15), d(Festival.GuruNanakJayanti, 11, 24),
    )

    private fun d(f: Festival, m: Int, day: Int, endM: Int = m, endDay: Int = day) =
        Triple(f, LocalDate.of(2026, m, day), LocalDate.of(2026, endM, endDay))

    /** One entry per festival (its nearest date), soonest first. */
    fun soonest(days: List<SpecialDay>, limit: Int): List<SpecialDay> =
        days.filter { it.daysAway >= 0 }
            .sortedWith(compareBy({ it.daysAway }, { it.date }, { it.festival.ordinal }))
            .distinctBy { it.festival }
            .take(limit)

    /**
     * The festivals from [soonest] together with birthdays and anniversaries, soonest first. Several people can share a
     * day (or a birthday), so the personal days are not collapsed to one per kind. On the same day one of the user's own goes first.
     */
    fun withPersonal(festivals: List<SpecialDay>, personal: List<SpecialDay>, limit: Int): List<SpecialDay> =
        (festivals + personal.filter { it.daysAway >= 0 })
            .sortedWith(compareBy({ it.daysAway }, { if (it.festival.isOwn) 0 else 1 }, { it.date }, { it.festival.ordinal }, { it.title }))
            .take(limit)

    /** Gregorian Easter Sunday (the standard "anonymous Gregorian" computus). */
    internal fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(year, month, day)
    }
}
