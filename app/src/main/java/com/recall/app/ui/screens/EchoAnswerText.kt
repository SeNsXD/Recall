package com.recall.app.ui.screens

private val lockedSentence = Regex("[A-Z][A-Za-z ]*? (?:is|are) locked, so I left (?:it|them) out\\.")

/**
 * The one line Echo shows above a list of rows. The full text (with its bullet points) is still what Echo reads aloud;
 * on screen the rows say the same thing, so only the opening sentence stays. A note about locked cards is kept,
 * because it explains why something is missing.
 */
internal fun echoAnswerHeadline(text: String, hasRows: Boolean): String {
    if (!hasRows) return text
    val firstBullet = text.indexOf("\n•")
    if (firstBullet < 0) return text
    val head = text.substring(0, firstBullet).trim()
    val locked = lockedSentence.find(text)?.value
    return if (locked != null && locked !in head) "$head $locked" else head
}
