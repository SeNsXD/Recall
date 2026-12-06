package com.recall.app.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

fun customCardIcon(id: String): ImageVector = when (id) {
    "star" -> Icons.Outlined.StarBorder
    "work" -> Icons.Outlined.WorkOutline
    "school" -> Icons.Outlined.School
    "travel" -> Icons.Outlined.Flight
    "car" -> Icons.Outlined.DirectionsCar
    "home" -> Icons.Outlined.Home
    "book" -> Icons.Outlined.MenuBook
    "heart" -> Icons.Outlined.FavoriteBorder
    "shopping" -> Icons.Outlined.ShoppingBag
    "fitness" -> Icons.Outlined.FitnessCenter
    "music" -> Icons.Outlined.MusicNote
    "photo" -> Icons.Outlined.Image
    "document" -> Icons.Outlined.Description
    "bookmark" -> Icons.Outlined.BookmarkBorder
    "idea" -> Icons.Outlined.Lightbulb
    else -> Icons.Outlined.FolderOpen
}

class CustomCardAccent(val id: String, val label: String, val surface: Color, ink: Color) { val ink = readableContentColor(surface, ink) }
val customCardAccents = listOf(
    CustomCardAccent("purple", "Muted purple", Color(0xFF292333), Color(0xFFBDB0CE)),
    CustomCardAccent("navy", "Deep blue", Color(0xFF192637), Color(0xFFA6BBD1)),
    CustomCardAccent("teal", "Dark teal", Color(0xFF193130), Color(0xFF9EBFBA)),
    CustomCardAccent("burgundy", "Muted burgundy", Color(0xFF34232D), Color(0xFFC5A6B6)),
    CustomCardAccent("indigo", "Deep indigo", Color(0xFF252641), Color(0xFFB0ACD0)),
    CustomCardAccent("slate", "Slate", Color(0xFF282D35), Color(0xFFB0BAC7)),
)
fun customCardAccent(id: String) = customCardAccents.firstOrNull { it.id == id } ?: customCardAccents.first()
