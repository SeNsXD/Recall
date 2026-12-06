package com.recall.app.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.recall.app.data.local.CustomLibraryEntryEntity
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** A saved card's private details. Only the encrypted form is stored. */
data class SecureCardFields(
    val kind: SecureCardKind,
    val number: String,
    val holder: String,
    val expires: String,
    val detail: String,
    /** Printed on the back of some cards (Aadhaar, licence). Optional. */
    val address: String = "",
    /** The card's own colour (ARGB) read from its photo when it was scanned. 0 = none, so the card type's default colour is used. */
    val accent: Int = 0,
    val cvv: String = "",
) {
    fun toJson(): String = JSONObject()
        .put("number", number).put("holder", holder).put("expires", expires).put("detail", detail)
        .put("address", address).put("accent", accent).put("cvv", cvv).toString()

    companion object {
        fun fromJson(kind: SecureCardKind, json: String): SecureCardFields {
            val o = JSONObject(json)
            return SecureCardFields(kind, o.optString("number"), o.optString("holder"), o.optString("expires"), o.optString("detail"),
                o.optString("address"), o.optInt("accent", 0), o.optString("cvv"))
        }
    }
}

/** AES-GCM with a key held by the Android Keystore. Ciphertext only goes to the database. */
object CardSecrets {
    private const val ALIAS = "recall_card_secrets"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        return Base64.encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    fun open(blob: String): String? = runCatching {
        val all = Base64.decode(blob, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all.copyOfRange(0, 12)))
        String(cipher.doFinal(all.copyOfRange(12, all.size)), Charsets.UTF_8)
    }.getOrNull()

    @Synchronized
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setUnlockedDeviceRequired(true)
            .build())
        return gen.generateKey()
    }
}

/** Opens a saved scanned card; null if it is not a scanned card or cannot be decrypted. */
fun CustomLibraryEntryEntity.secureFields(): SecureCardFields? {
    val kind = cardKind?.let { runCatching { SecureCardKind.valueOf(it) }.getOrNull() } ?: return null
    val blob = secureData ?: return null
    val json = CardSecrets.open(blob) ?: return null
    return runCatching { SecureCardFields.fromJson(kind, json) }.getOrNull()
}

fun SecureCardFields.toDraft(): SecureCardDraft = SecureCardDraft(kind, number, holder, expires, detail, address, accent, cvv)

/** Adds what was read from the back of the card; anything not found keeps its current value. */
fun SecureCardDraft.withBack(back: SecureCardBack): SecureCardDraft =
    copy(address = back.address.ifBlank { address })

/** Null until there is a card type and a number. */
fun SecureCardDraft.toFields(): SecureCardFields? {
    val k = kind ?: return null
    if (number.isBlank()) return null
    return SecureCardFields(k, number.trim().replace(Regex("\\s+"), " "), holder.trim(), expires.trim(), detail.trim(),
        address.trim().replace(Regex("\\s+"), " "), accent, cvv.trim())
}
