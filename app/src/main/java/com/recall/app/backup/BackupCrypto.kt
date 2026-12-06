package com.recall.app.backup

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.*
import java.nio.ByteBuffer
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal fun ByteArray.b64(): String = Base64.encodeToString(this, Base64.NO_WRAP)
internal fun String.unb64(): ByteArray = Base64.decode(this, Base64.NO_WRAP)
internal fun randomBytes(size: Int) = ByteArray(size).also { SecureRandom().nextBytes(it) }
internal fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)

internal class LegacyBackupUnavailable: Exception()
internal class WrongBackupPassphrase: Exception()
internal class NotLegacyBackupFile: Exception()
internal class DrivePassphraseRequiredException: Exception()

internal object BackupCrypto {
    const val FORMAT = 2
    const val LEGACY_FORMAT = 1
    const val CHUNK = 64 * 1024
    private const val MAGIC = 0x52434231
    fun aes(mode: Int, key: ByteArray, iv: ByteArray, aad: ByteArray, data: ByteArray): ByteArray {
        require(key.size == 32 && iv.size == 12)
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)); updateAAD(aad); doFinal(data)
        }
    }
    private fun envelope(context: Context): JSONObject {
        val version=context.packageManager.getPackageInfo(context.packageName,0).versionName
        return JSONObject().put("formatVersion",FORMAT).put("encryptionVersion",2)
            .put("createdAt",System.currentTimeMillis()).put("appVersion",version).put("schemaVersion",10)
            .put("cipher","AES-256-GCM-CHUNKED").put("noncePrefix",randomBytes(8).b64())
    }
    /** Authenticated access to the Google account/Recall Drive app-data backup grants restore
     * capability. The per-package random key travels in this envelope; there is no second secret
     * boundary against someone who can obtain the whole Drive package. User payload stays encrypted. */
    fun header(context: Context): Pair<JSONObject,ByteArray> {
        val key=randomBytes(32)
        return envelope(context).put("recoveryMode","GOOGLE_ACCOUNT")
            .put("recoveryKey",key.b64()) to key
    }
    /** Restore staging deliberately does NOT carry portable recovery material. Its key remains
     * memory-only, so a leftover staging file alone cannot disclose an attachment. */
    fun stagingHeader(context: Context,stageKey: ByteArray): Pair<JSONObject,ByteArray> {
        val key=randomBytes(32);val iv=randomBytes(12)
        return envelope(context).put("recoveryMode","LOCAL_STAGING").put("keyIv",iv.b64())
            .put("dataKey",aes(Cipher.ENCRYPT_MODE,stageKey,iv,"RecallStageKey/v2".toByteArray(),key).b64()) to key
    }
    fun readHeader(input: InputStream): Pair<JSONObject, ByteArray> {
        val data = DataInputStream(input)
        require(data.readInt() == MAGIC)
        val length = data.readInt(); require(length in 1..16_384)
        val bytes = ByteArray(length); data.readFully(bytes)
        val header = JSONObject(String(bytes, Charsets.UTF_8))
        val format=header.getInt("formatVersion");val encryption=header.getInt("encryptionVersion")
        require((format==LEGACY_FORMAT && encryption==1) || (format==FORMAT && encryption==2))
        if(format==FORMAT)require(header.getString("recoveryMode") in setOf("GOOGLE_ACCOUNT","LOCAL_STAGING","PASSPHRASE"))
        require(header.getString("cipher") == "AES-256-GCM-CHUNKED")
        require(header.getString("noncePrefix").unb64().size == 8)
        return header to bytes
    }
    fun payloadKey(header: JSONObject,localKey: ByteArray?=null): ByteArray {
        val key=if(header.getInt("formatVersion")==LEGACY_FORMAT) {
            // Isolated legacy decoder: only an already configured device-local master can read v1.
            val master=localKey ?: throw LegacyBackupUnavailable()
            try { aes(Cipher.DECRYPT_MODE,master,header.getString("keyIv").unb64(),
                "RecallDataKey/v1".toByteArray(),header.getString("dataKey").unb64()) }
            catch(_:Exception) { throw LegacyBackupUnavailable() }
        } else when(header.getString("recoveryMode")) {
            "GOOGLE_ACCOUNT" -> header.getString("recoveryKey").unb64()
            "LOCAL_STAGING" -> aes(Cipher.DECRYPT_MODE,requireNotNull(localKey),header.getString("keyIv").unb64(),
                "RecallStageKey/v2".toByteArray(),header.getString("dataKey").unb64())
            // Legacy Backup file: the data key is wrapped by a key derived from the user's password.
            "PASSPHRASE" -> try { aes(Cipher.DECRYPT_MODE,requireNotNull(localKey),header.getString("keyIv").unb64(),
                "RecallPassphraseKey/v1".toByteArray(),header.getString("dataKey").unb64()) } catch(_:Exception) { throw WrongBackupPassphrase() }
            else -> error("Unsupported recovery mode")
        }
        if(key.size!=32) { key.fill(0);error("Invalid backup key material") }
        return key
    }
    // ---- Legacy Backup file (password protected, stays on the phone / SD card / any folder) ----
    private const val KDF_ITERATIONS = 600_000
    private fun derive(passphrase: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, iterations, 256)
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded } finally { spec.clearPassword() }
    }
    data class PassphraseExportResult(val header: JSONObject, val dataKey: ByteArray, val wrapKey: ByteArray)

    fun passphraseHeaderWithWrap(context: Context, passphrase: CharArray): PassphraseExportResult {
        val dataKey=randomBytes(32);val salt=randomBytes(16);val iv=randomBytes(12)
        val wrap=derive(passphrase,salt,KDF_ITERATIONS)
        val header = envelope(context).put("recoveryMode","PASSPHRASE").put("kdf","PBKDF2-HMAC-SHA256")
            .put("iterations",KDF_ITERATIONS).put("salt",salt.b64()).put("keyIv",iv.b64())
            .put("dataKey",aes(Cipher.ENCRYPT_MODE,wrap,iv,"RecallPassphraseKey/v1".toByteArray(),dataKey).b64())
        return PassphraseExportResult(header, dataKey, wrap)
    }

    /** Same encrypted container as the Drive backup, but the data key is locked by the user's password. */
    fun passphraseHeader(context: Context, passphrase: CharArray): Pair<JSONObject,ByteArray> {
        val res = passphraseHeaderWithWrap(context, passphrase)
        res.wrapKey.fill(0)
        return res.header to res.dataKey
    }
    fun passphraseWrapKey(header: JSONObject, passphrase: CharArray): ByteArray {
        val iterations=header.getInt("iterations");require(iterations in 100_000..2_000_000)
        val salt=header.getString("salt").unb64();require(salt.size==16)
        return derive(passphrase,salt,iterations)
    }
    fun verifyPassphraseWithWrap(file: File, wrap: ByteArray, checkCancelled: () -> Unit) {
        file.inputStream().buffered().use { raw ->
            val (header, bytes) = readHeader(raw)
            require(header.getInt("formatVersion") == FORMAT && header.getString("recoveryMode") == "PASSPHRASE")
            DecryptedInput(raw, header, bytes, payloadKey(header, wrap)).use { input ->
                val buffer = ByteArray(CHUNK)
                try { while(input.read(buffer) > 0) { buffer.fill(0); checkCancelled() } }
                finally { buffer.fill(0) }
            }
        }
    }

    fun verifyPassphrase(file: File,passphrase: CharArray,checkCancelled:()->Unit) {
        file.inputStream().buffered().use { raw ->
            val (header,_) = readHeader(raw)
            require(header.getInt("formatVersion") == FORMAT && header.getString("recoveryMode") == "PASSPHRASE")
            val wrap = passphraseWrapKey(header, passphrase)
            try {
                verifyPassphraseWithWrap(file, wrap, checkCancelled)
            } finally { wrap.fill(0) }
        }
    }

    fun verifyPortable(file: File,checkCancelled:()->Unit) {
        file.inputStream().buffered().use { raw ->
            val (header,bytes)=readHeader(raw)
            require(header.getInt("formatVersion")==FORMAT && header.getString("recoveryMode")=="GOOGLE_ACCOUNT")
            DecryptedInput(raw,header,bytes,payloadKey(header)).use { input ->
                val buffer=ByteArray(CHUNK)
                try { while(input.read(buffer)>0) { buffer.fill(0);checkCancelled() } }
                finally { buffer.fill(0) }
            }
        }
    }

    /** Every chunk and the terminal record authenticate the exact envelope and position.
     * A fresh 256-bit data key is used per package. No whole-file GCM buffering on Android. */
    class EncryptedOutput(output: OutputStream, header: JSONObject, private val key: ByteArray) : OutputStream() {
        private val out = DataOutputStream(output)
        private val bytes = header.toString().toByteArray(Charsets.UTF_8)
        private val digest = sha256(bytes)
        private val prefix = header.getString("noncePrefix").unb64()
        private val buffer = ByteArray(CHUNK); private var count = 0; private var index = 0L; private var closed = false
        init { out.writeInt(MAGIC); out.writeInt(bytes.size); out.write(bytes) }
        override fun write(value: Int) { buffer[count++] = value.toByte(); if(count == CHUNK) emit() }
        override fun write(data: ByteArray, off: Int, len: Int) {
            var start=off; var left=len
            while(left>0) { val n=minOf(left, CHUNK-count); data.copyInto(buffer,count,start,start+n)
                count+=n;start+=n;left-=n;if(count==CHUNK)emit() }
        }
        private fun emit() {
            check(index <= 0xffffffffL)
            val iv=ByteBuffer.allocate(12).put(prefix).putInt(index.toInt()).array()
            val aad=ByteBuffer.allocate(44).put(digest).putLong(index).putInt(count).array()
            val plain=buffer.copyOf(count)
            val encrypted=try { aes(Cipher.ENCRYPT_MODE,key,iv,aad,plain) } finally { plain.fill(0) }
            out.writeInt(count);out.write(encrypted);buffer.fill(0);count=0;index++
        }
        override fun close() { if(closed)return;closed=true
            try { if(count>0)emit();emit();out.flush() } finally { buffer.fill(0);key.fill(0);out.close() } }
    }
    class DecryptedInput(input: InputStream, header: JSONObject, headerBytes: ByteArray, private val key: ByteArray) : InputStream() {
        private val source=DataInputStream(input);private val digest=sha256(headerBytes)
        private val prefix=header.getString("noncePrefix").unb64()
        private var index=0L;private var buffer=ByteArray(0);private var offset=0;private var ended=false
        private fun availableChunk(): Boolean {
            if(offset<buffer.size)return true
            if(ended)return false
            buffer.fill(0);check(index<=0xffffffffL)
            val n=source.readInt();require(n in 0..CHUNK)
            val encrypted=ByteArray(n+16);source.readFully(encrypted)
            val iv=ByteBuffer.allocate(12).put(prefix).putInt(index.toInt()).array()
            val aad=ByteBuffer.allocate(44).put(digest).putLong(index).putInt(n).array()
            buffer=aes(Cipher.DECRYPT_MODE,key,iv,aad,encrypted);offset=0;index++
            if(n==0) { require(source.read()==-1);ended=true;return false };return true
        }
        override fun read(): Int = if(availableChunk()) buffer[offset++].toInt() and 255 else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if(len==0)return 0;if(!availableChunk())return -1
            val n=minOf(len,buffer.size-offset);buffer.copyInto(b,off,offset,offset+n);offset+=n;return n
        }
        fun authenticateEnd() { val discard=ByteArray(CHUNK);while(read(discard)>0)discard.fill(0);discard.fill(0) }
        override fun close() { buffer.fill(0);key.fill(0);source.close() }
    }
}

/** Device-only restore journal protection and retained legacy-master wrapping. */
internal class LocalBackupSecrets {
    companion object {
        private val LOCK = Any()
    }
    private fun key(): javax.crypto.SecretKey = synchronized(LOCK) {
        val store=KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("recall_backup_local_v1",null) as? javax.crypto.SecretKey)?.let { return it }
        // Never replace a key that exists but cannot be read right now: the sealed recovery passphrase would become unreadable.
        check(!store.containsAlias("recall_backup_local_v1")) { "Backup key temporarily unavailable" }
        return KeyGenerator.getInstance("AES","AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("recall_backup_local_v1",KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setUnlockedDeviceRequired(true).build())
            generateKey()
        }
    }
    fun seal(bytes: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run {
        init(Cipher.ENCRYPT_MODE,key());updateAAD("RecallLocalBackup/v1".toByteArray());iv+doFinal(bytes)
    }
    fun open(bytes: ByteArray): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run {
        require(bytes.size>=28);init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,bytes.copyOfRange(0,12)))
        updateAAD("RecallLocalBackup/v1".toByteArray());doFinal(bytes,12,bytes.size-12)
    }
}
