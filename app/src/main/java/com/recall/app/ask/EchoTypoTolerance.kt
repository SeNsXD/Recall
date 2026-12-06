package com.recall.app.ask

import java.util.Locale

/**
 * Typo tolerance for common keyword misspellings in Echo queries and commands.
 * Applied only on a second pass when exact parsing yields no command or returns unknown.
 */
object EchoTypoTolerance {
    private val replacements = listOf(
        Regex("\\b(remnd|remnde|rmind|reminde|remimber|remider)\\b", RegexOption.IGNORE_CASE) to "remind",
        Regex("\\b(tomorow|tommorrow|tomro|tmrw|tomrw)\\b", RegexOption.IGNORE_CASE) to "tomorrow",
        Regex("\\b(yesturday|yesteday|yesrday)\\b", RegexOption.IGNORE_CASE) to "yesterday",
        Regex("\\b(reseipts|receits|recipts|reciepts|resipts)\\b", RegexOption.IGNORE_CASE) to "receipts",
        Regex("\\b(reseipt|receit|recipt|reciept|resipt)\\b", RegexOption.IGNORE_CASE) to "receipt",
        Regex("\\b(subscrptions|subcriptions|suscriptions)\\b", RegexOption.IGNORE_CASE) to "subscriptions",
        Regex("\\b(subscrption|subcription|suscription|subscripton)\\b", RegexOption.IGNORE_CASE) to "subscription",
        Regex("\\b(waranties|warenties)\\b", RegexOption.IGNORE_CASE) to "warranties",
        Regex("\\b(waranty|warenty|warrantee)\\b", RegexOption.IGNORE_CASE) to "warranty",
        Regex("\\b(pakcing|paking)\\b", RegexOption.IGNORE_CASE) to "packing",
        Regex("\\b(expriy|expry|expir)\\b", RegexOption.IGNORE_CASE) to "expire",
        Regex("\\b(serach|srch)\\b", RegexOption.IGNORE_CASE) to "search",
        Regex("\\b(pasport|passprt)\\b", RegexOption.IGNORE_CASE) to "passport",
    )

    fun correct(text: String): String {
        if (text.length > 500) return text
        var result = text
        for ((pattern, replacement) in replacements) {
            result = pattern.replace(result, replacement)
        }
        return result
    }
}
