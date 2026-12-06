package com.recall.app.data

/** Best-effort, deterministic grouping of private on-device OCR text. */
data class SmartTextGroup(val label: String, val values: List<String>)

object SmartTextClassifier {
    private val email = Regex("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b")
    private val time = Regex("(?i)(?<!\\d)(?:(?:0?[1-9]|1[0-2]):[0-5]\\d\\s?(?:AM|PM)|(?:[01]?\\d|2[0-3]):[0-5]\\d)(?!\\d)")
    private val number = Regex("(?<!\\w)(?:\\+?\\d[\\d ().-]{6,}\\d)(?!\\w)")
    private val otpLabel = Regex("(?i)\\b(?:OTP|one[ -]?time password|verification code|security code|passcode|login code)\\b")
    private val labelledName = Regex("(?i)^(?:name|full name|customer|recipient|contact)\\s*[:\\-]\\s*(.{2,70})$")
    private val labelledAddress = Regex("(?i)^(?:address|shipping address|billing address|street address|location)\\s*[:\\-]\\s*(.{4,140})$")
    private val street = Regex("(?i)\\b(?:street|st\\.?|road|rd\\.?|avenue|ave\\.?|lane|ln\\.?|drive|dr\\.?|boulevard|blvd\\.?|apartment|suite|floor|building|postal code|zip code|p\\.?o\\.? box)\\b")
    private val plainName = Regex("[A-Z][a-z]+(?:[-'][A-Z]?[a-z]+)?(?:\\s+[A-Z][a-z]+(?:[-'][A-Z]?[a-z]+)?){1,2}")
    private val fieldLabel = Regex("(?i)^(?:your\\s+)?(?:email(?: address)?|e-mail|phone(?: number)?|mobile|telephone|tel|time|appointment|OTP|one[ -]?time password|verification code|security code|passcode|login code)\\s*[:\\-]?\\s*")

    fun classify(text: String): List<SmartTextGroup> {
        val groups = linkedMapOf("Names" to mutableListOf<String>(), "Addresses" to mutableListOf<String>(), "Email addresses" to mutableListOf<String>(), "Phone numbers" to mutableListOf<String>(), "Times" to mutableListOf<String>(), "OTPs / verification codes" to mutableListOf<String>(), "Other extracted text" to mutableListOf<String>())
        val seen = mutableSetOf<String>()
        fun add(category: String, value: String) {
            val clean = value.trim().trim(',', ';', ':', '.', '-', ' ')
            val key = clean.lowercase()
            if (clean.isNotBlank() && seen.add(key)) groups.getValue(category).add(clean)
        }
        text.lineSequence().map(String::trim).filter(String::isNotBlank).forEach { line ->
            val otp = if (otpLabel.containsMatchIn(line)) Regex("(?<!\\d)\\d{4,8}(?!\\d)").find(line)?.value else null
            otp?.let { add("OTPs / verification codes", it) }
            val name = labelledName.find(line)?.groupValues?.get(1)
            if (name != null) add("Names", name)
            val address = labelledAddress.find(line)?.groupValues?.get(1)
            if (address != null) add("Addresses", address)
            val emails = email.findAll(line).map { it.value }.toList()
            val times = time.findAll(line).map { it.value }.toList()
            val phones = number.findAll(line).map { it.value }.filter { match ->
                val digits = match.count(Char::isDigit)
                digits in 8..15 && match.filter(Char::isDigit) != otp
            }.toList()
            emails.forEach { add("Email addresses", it) }
            times.forEach { add("Times", it) }
            phones.forEach { add("Phone numbers", it) }

            val streetAddress = address == null && street.containsMatchIn(line) && Regex("\\d").containsMatchIn(line)
            if (streetAddress) add("Addresses", line)
            val likelyName = name == null && address == null && !streetAddress && otp == null &&
                emails.isEmpty() && times.isEmpty() && phones.isEmpty() && plainName.matches(line) && line.split(Regex("\\s+")).size <= 3
            if (likelyName) add("Names", line)

            // Preserve content that was not recognized, while removing extracted values and their common labels.
            var remainder = line
            emails.forEach { remainder = remainder.replace(it, " ") }
            times.forEach { remainder = remainder.replace(it, " ") }
            phones.forEach { remainder = remainder.replace(it, " ") }
            otp?.let { remainder = remainder.replace(it, " ") }
            remainder = fieldLabel.replace(remainder, " ").trim(' ', '-', '|', ',', ';', ':', '.')
            if (name != null || address != null || streetAddress || likelyName) remainder = ""
            if (remainder.isNotBlank()) add("Other extracted text", remainder)
        }
        return groups.map { SmartTextGroup(it.key, it.value.toList()) }
    }
}
