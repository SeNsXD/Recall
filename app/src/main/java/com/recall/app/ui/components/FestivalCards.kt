package com.recall.app.ui.components

import androidx.compose.ui.graphics.Color
import com.recall.app.data.Festival

/** Everything that makes one festival card different from another. Artwork lives in res/drawable-nodpi/festival_<key>.png */
data class FestivalCardSpec(
    val key: String,
    val title: String,
    val tag: String,
    val gradient: List<Color>,
    val glow: Color,
    val content: Color,
    val dateText: Color,
    val artWidth: Float = 0.42f,
    val titleSp: Int = 26,
    val bleedBottom: Boolean = false,
    /** Space above the artwork (dp). Lower = artwork can grow taller. */
    val artTopPad: Int = 14,
)

enum class FestivalDay(val label: String) { Today("Today"), Tomorrow("Tomorrow") }

object FestivalCards {

    val all: List<FestivalCardSpec> = listOf(
        FestivalCardSpec(
            key = "republic_day",
            title = "Republic Day",
            tag = "🇮🇳 National Holiday",
            gradient = listOf(Color(0xFFFFF1DC), Color(0xFFFFFFFF), Color(0xFFE3F3E6)),
            glow = Color(0xFFFF9933),
            content = Color(0xFF0B2A5B),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.34f
        ),
        FestivalCardSpec(
            key = "makar_sankranti",
            title = "Makar Sankranti",
            tag = "🪁 Kite Festival",
            gradient = listOf(Color(0xFF6EC1FF), Color(0xFFD8F0FF)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF0B2A5B),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.44f
        ),
        FestivalCardSpec(
            key = "pongal",
            title = "Happy Pongal",
            tag = "🍚 Harvest Festival",
            gradient = listOf(Color(0xFF0A5C4A), Color(0xFF16866B)),
            glow = Color(0xFFFFD36B),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF0A5C4A),
            artWidth = 0.46f
        ),
        FestivalCardSpec(
            key = "maha_shivratri",
            title = "Maha Shivratri",
            tag = "🔱 Night of Shiva",
            gradient = listOf(Color(0xFF161B4A), Color(0xFF3B4DA0)),
            glow = Color(0xFFFFF3C4),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF161B4A)
        ),
        FestivalCardSpec(
            key = "holi",
            title = "Happy Holi",
            tag = "🎨 Festival of Colours",
            gradient = listOf(Color(0xFF3A0F4E), Color(0xFF7A1670), Color(0xFFB3175F)),
            glow = Color(0xFFFFC400),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF3A0F4E),
            artWidth = 0.58f,
            artTopPad = 4,
            bleedBottom = true
        ),
        FestivalCardSpec(
            key = "eid_ul_fitr",
            title = "Eid-ul-Fitr",
            tag = "🌙 Festival of Eid",
            gradient = listOf(Color(0xFF0F4C3A), Color(0xFF2E8B63)),
            glow = Color(0xFFFFE88A),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF0F4C3A),
            artWidth = 0.44f,
            titleSp = 24,
            bleedBottom = true
        ),
        FestivalCardSpec(
            key = "ram_navami",
            title = "Ram Navami",
            tag = "🏹 Birth of Lord Rama",
            gradient = listOf(Color(0xFFFFF1D0), Color(0xFFFFC878)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF5A2A0B),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.44f,
            bleedBottom = true
        ),
        FestivalCardSpec(
            key = "mahavir_jayanti",
            title = "Mahavir Jayanti",
            tag = "🪷 Birth of Mahavir",
            gradient = listOf(Color(0xFFFFF8EC), Color(0xFFFFDDAA)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF7A3A00),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.54f,
            titleSp = 24,
            bleedBottom = true
        ),
        FestivalCardSpec(
            key = "good_friday",
            title = "Good Friday",
            tag = "✝️ Christian Holiday",
            gradient = listOf(Color(0xFFECE6F3), Color(0xFFB9B6D6)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF14224A),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.58f,
            bleedBottom = true
        ),
        FestivalCardSpec(
            key = "baisakhi",
            title = "Happy Baisakhi",
            tag = "🥁 Punjabi New Year",
            gradient = listOf(Color(0xFFFFD34E), Color(0xFFFF9F1C)),
            glow = Color(0xFFFFF3B0),
            content = Color(0xFF4A2300),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.4f,
            titleSp = 24
        ),
        FestivalCardSpec(
            key = "buddha_purnima",
            title = "Buddha Purnima",
            tag = "☸️ Day of Enlightenment",
            gradient = listOf(Color(0xFF1C2541), Color(0xFF3A506B)),
            glow = Color(0xFFFFC857),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF1C2541),
            artWidth = 0.38f,
            titleSp = 24
        ),
        FestivalCardSpec(
            key = "eid_ul_adha",
            title = "Eid-ul-Adha",
            tag = "🐐 Festival of Sacrifice",
            gradient = listOf(Color(0xFFFBEFE0), Color(0xFFF0CDB0)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF6E1522),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.46f,
            titleSp = 24
        ),
        FestivalCardSpec(
            key = "muharram",
            title = "Muharram",
            tag = "🌙 Islamic New Year",
            gradient = listOf(Color(0xFFF7F4EC), Color(0xFFDDE4EE)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF14284B),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.54f,
            titleSp = 24
        ),
        FestivalCardSpec(
            key = "rath_yatra",
            title = "Rath Yatra",
            tag = "🛕 Chariot Festival",
            gradient = listOf(Color(0xFFCFE9FF), Color(0xFF8EC8F2)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF10305A),
            dateText = Color(0xFFFFFFFF)
        ),
        FestivalCardSpec(
            key = "independence_day",
            title = "Independence Day",
            tag = "🇮🇳 National Holiday",
            gradient = listOf(Color(0xFF0B2A5B), Color(0xFF1F5BB5)),
            glow = Color(0xFFFFB347),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF0B2A5B),
            artWidth = 0.36f,
            titleSp = 22
        ),
        FestivalCardSpec(
            key = "eid_e_milad",
            title = "Eid-e-Milad",
            tag = "🌙 Prophet's Birthday",
            gradient = listOf(Color(0xFFF3FBF1), Color(0xFFCDE9D6)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF0B4A32),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.36f,
            titleSp = 24
        ),
        FestivalCardSpec(
            key = "raksha_bandhan",
            title = "Raksha Bandhan",
            tag = "🧵 Sibling Festival",
            gradient = listOf(Color(0xFFFFD9E2), Color(0xFFFFB3C6)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF6B1330),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.46f,
            titleSp = 24
        ),
        FestivalCardSpec(
            key = "krishna_janmashtami",
            title = "Krishna Janmashtami",
            tag = "🦚 Birth of Krishna",
            gradient = listOf(Color(0xFF0B3B4F), Color(0xFF12707F)),
            glow = Color(0xFFFFE08A),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF0B3B4F),
            titleSp = 22
        ),
        FestivalCardSpec(
            key = "ganesh_chaturthi",
            title = "Ganesh Chaturthi",
            tag = "🐘 Festival of Ganesha",
            gradient = listOf(Color(0xFFFFCB3D), Color(0xFFFF9A1F)),
            glow = Color(0xFFFFF2B8),
            content = Color(0xFF3B1A06),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.38f,
            titleSp = 24
        ),
        FestivalCardSpec(
            key = "gandhi_jayanti",
            title = "Gandhi Jayanti",
            tag = "🕊️ Birth of Gandhi",
            gradient = listOf(Color(0xFFF4F5F8), Color(0xFFD5D9E2)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF2B2F3A),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.40f,
            titleSp = 24,
            bleedBottom = true
        ),
        FestivalCardSpec(
            key = "durga_puja",
            title = "Durga Puja",
            tag = "🦁 Festival of Durga",
            gradient = listOf(Color(0xFFA8121F), Color(0xFFF08A1B)),
            glow = Color(0xFFFFE3A3),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFFA8121F),
            artWidth = 0.42f,
            bleedBottom = true,
            artTopPad = 4
        ),
        FestivalCardSpec(
            key = "dussehra",
            title = "Dussehra",
            tag = "🔥 Victory of Good",
            gradient = listOf(Color(0xFFFFE0C2), Color(0xFFFFA07A)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFF4A1A00),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.40f,
            bleedBottom = true
        ),
        FestivalCardSpec(
            key = "diwali",
            title = "Happy Diwali",
            tag = "🪔 Festival of Lights",
            gradient = listOf(Color(0xFF3A0F1B), Color(0xFF8E1C2D)),
            glow = Color(0xFFFFB347),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF3A0F1B),
            artWidth = 0.5f
        ),
        FestivalCardSpec(
            key = "chhath_puja",
            title = "Chhath Puja",
            tag = "🌅 Sun Worship Festival",
            gradient = listOf(Color(0xFFFF8A3D), Color(0xFFFFC45E)),
            glow = Color(0xFFFFF1B8),
            content = Color(0xFF4A1A00),
            dateText = Color(0xFFFFFFFF),
            artWidth = 0.38f,
            bleedBottom = true
        ),
        FestivalCardSpec(
            key = "guru_nanak_jayanti",
            title = "Guru Nanak Jayanti",
            tag = "🙏 Gurpurab",
            gradient = listOf(Color(0xFF10306B), Color(0xFF2A62B8)),
            glow = Color(0xFFFFE08A),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF10306B),
            artWidth = 0.38f,
            titleSp = 24
        ),
        FestivalCardSpec(
            key = "christmas",
            title = "Merry Christmas",
            tag = "🎄 Christmas Day",
            gradient = listOf(Color(0xFF0B4F2E), Color(0xFF1F8049)),
            glow = Color(0xFFFFFFFF),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF0B4F2E),
            artWidth = 0.36f,
            titleSp = 24
        ),
        FestivalCardSpec(
            key = "new_year",
            title = "Happy New Year",
            tag = "🎆 New Year's Day",
            gradient = listOf(Color(0xFF1B1340), Color(0xFF4B2C8F)),
            glow = Color(0xFFFF9F6B),
            content = Color(0xFFFFFFFF),
            dateText = Color(0xFF1B1340),
            artWidth = 0.64f,
            titleSp = 22
        )
    )

    private val byKey = all.associateBy { it.key }

    /** [key] is the festival's drawable suffix, e.g. "holi", "republic_day". */
    fun get(key: String): FestivalCardSpec? = byKey[key]

    /** Connects the app's holiday registry to the matching artwork and card configuration. */
    fun get(festival: Festival): FestivalCardSpec? {
        val key = when (festival) {
            Festival.RepublicDay -> "republic_day"
            Festival.MakarSankranti -> "makar_sankranti"
            Festival.Pongal -> "pongal"
            Festival.MahaShivratri -> "maha_shivratri"
            Festival.Holi -> "holi"
            Festival.EidUlFitr -> "eid_ul_fitr"
            Festival.RamNavami -> "ram_navami"
            Festival.MahavirJayanti -> "mahavir_jayanti"
            Festival.GoodFriday -> "good_friday"
            Festival.Baisakhi -> "baisakhi"
            Festival.BuddhaPurnima -> "buddha_purnima"
            Festival.EidUlAdha -> "eid_ul_adha"
            Festival.Muharram -> "muharram"
            Festival.RathYatra -> "rath_yatra"
            Festival.IndependenceDay -> "independence_day"
            Festival.EidEMilad -> "eid_e_milad"
            Festival.RakshaBandhan -> "raksha_bandhan"
            Festival.KrishnaJanmashtami -> "krishna_janmashtami"
            Festival.GaneshChaturthi -> "ganesh_chaturthi"
            Festival.GandhiJayanti -> "gandhi_jayanti"
            Festival.DurgaPuja -> "durga_puja"
            Festival.Dussehra -> "dussehra"
            Festival.Diwali -> "diwali"
            Festival.ChhathPuja -> "chhath_puja"
            Festival.GuruNanakJayanti -> "guru_nanak_jayanti"
            Festival.Christmas -> "christmas"
            Festival.NewYear -> "new_year"
            Festival.Birthday, Festival.Anniversary, Festival.Custom -> return null
        }
        return get(key)
    }
}
