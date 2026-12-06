package com.recall.app.backup

import org.json.JSONObject
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal class DriveFailure(val status:Int) : Exception()
data class CloudBackup(val id:String,val createdAt:Long,val size:Long,val md5:String,val appVersion:String,val format:Int)

/** Drive REST v3; the sole storage scope is drive.appdata. Tokens never enter preferences. */
internal class DriveBackupClient(private val token:String) {
    companion object { const val SCOPE="https://www.googleapis.com/auth/drive.appdata" }
    private fun encode(value:String)=URLEncoder.encode(value,"UTF-8")
    private fun connection(url:String,method:String):HttpURLConnection {
        require(url.startsWith("https://www.googleapis.com/"))
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod=method;connectTimeout=30_000;readTimeout=60_000;instanceFollowRedirects=false
            setRequestProperty("Authorization","Bearer $token")
        }
    }
    private fun response(c:HttpURLConnection):JSONObject {
        if(c.responseCode !in 200..299)throw DriveFailure(c.responseCode)
        val bytes=c.inputStream.use { input -> val out=java.io.ByteArrayOutputStream();val buffer=ByteArray(8192)
            while(true) { val n=input.read(buffer);if(n<0)break;require(out.size()+n<=8*1024*1024);out.write(buffer,0,n) };out.toByteArray() }
        return if(bytes.isEmpty())JSONObject() else JSONObject(String(bytes,Charsets.UTF_8))
    }
    private fun json(path:String,method:String="GET",body:JSONObject?=null):JSONObject {
        val c=connection("https://www.googleapis.com/drive/v3/$path",method)
        try {
            if(body!=null) { c.doOutput=true;c.setRequestProperty("Content-Type","application/json; charset=UTF-8")
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) } }
            return response(c)
        } finally { c.disconnect() }
    }
    fun account(): String {
        val driveEmail = runCatching {
            json("about?fields=user(emailAddress)").optJSONObject("user")?.optString("emailAddress")
        }.getOrNull()
        if (!driveEmail.isNullOrBlank()) return driveEmail

        val userInfoEmail = runCatching {
            val c = connection("https://www.googleapis.com/oauth2/v3/userinfo", "GET")
            try {
                if (c.responseCode in 200..299) response(c).optString("email") else null
            } finally {
                c.disconnect()
            }
        }.getOrNull()
        if (!userInfoEmail.isNullOrBlank()) return userInfoEmail

        return ""
    }
    private fun cloud(value:JSONObject):CloudBackup {
        val props=value.optJSONObject("appProperties") ?: value.getJSONObject("appProperties")
        require(props.optString("recallBackup")=="1" && props.optString("complete")=="true")
        val size = value.optLong("size", value.optString("size").toLongOrNull() ?: 0L)
        val createdAt = props.optString("createdAt").toLongOrNull() ?: System.currentTimeMillis()
        val md5 = value.optString("md5Checksum", "")
        val appVersion = props.optString("appVersion", "1.0")
        val format = props.optString("format").toIntOrNull() ?: BackupCrypto.FORMAT
        return CloudBackup(value.getString("id"), createdAt, size, md5, appVersion, format)
    }
    fun list():List<CloudBackup> {
        val result=mutableListOf<CloudBackup>();var page:String?=null
        do {
            val query="trashed=false and appProperties has { key='recallBackup' and value='1' } and appProperties has { key='complete' and value='true' }"
            val answer=json("files?spaces=appDataFolder&orderBy=createdTime%20desc&q=${encode(query)}&pageSize=100&fields=${encode("nextPageToken,files(id,size,md5Checksum,appProperties)")}"+
                (page?.let { "&pageToken=${encode(it)}" } ?: ""))
            val files=answer.getJSONArray("files");for(i in 0 until files.length())runCatching { cloud(files.getJSONObject(i)) }.getOrNull()?.let(result::add)
            page=answer.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while(page!=null)
        return result
    }
    private fun candidates(all:Boolean=false):List<JSONObject> {
        val result=mutableListOf<JSONObject>();var page:String?=null
        do {
            val query="trashed=false and appProperties has { key='recallBackup' and value='1' }"+
                if(all) "" else " and appProperties has { key='complete' and value='false' }"
            val answer=json("files?spaces=appDataFolder&q=${encode(query)}&pageSize=100&fields=${encode("nextPageToken,files(id,appProperties)")}"+
                (page?.let { "&pageToken=${encode(it)}" } ?: ""))
            val files=answer.getJSONArray("files");for(i in 0 until files.length())result.add(files.getJSONObject(i))
            page=answer.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while(page!=null);return result
    }
    private fun hash(file:File):String {
        val digest=MessageDigest.getInstance("MD5");file.inputStream().use { input -> val buffer=ByteArray(64*1024)
            while(true) { val n=input.read(buffer);if(n<0)break;digest.update(buffer,0,n) } }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }
    suspend fun upload(file:File,progress:(String)->Unit,fraction:(Float)->Unit={}):CloudBackup {
        // Abandoned resumable sessions are never offered for restore and are bounded in time.
        candidates().filter { it.optJSONObject("appProperties")?.optString("createdAt")?.toLongOrNull()?.let { date -> date<System.currentTimeMillis()-24*60*60*1000L } == true }
            .forEach { it.optString("id").takeIf(String::isNotBlank)?.let(::delete) }
        val header=file.inputStream().use { BackupCrypto.readHeader(it).first }
        val properties=JSONObject().put("recallBackup","1").put("complete","false")
            .put("createdAt",header.getLong("createdAt").toString()).put("appVersion",header.getString("appVersion")).put("format",header.getInt("formatVersion").toString()).put("encryptionVersion",header.getInt("encryptionVersion").toString())
            .put("recoveryMode",header.optString("recoveryMode","PASSPHRASE"))
        val init=connection("https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&fields=id,size,md5Checksum,appProperties","POST")
        val session:String
        try {
            init.doOutput=true;init.setRequestProperty("Content-Type","application/json; charset=UTF-8")
            init.setRequestProperty("X-Upload-Content-Type","application/octet-stream");init.setRequestProperty("X-Upload-Content-Length",file.length().toString())
            init.outputStream.use { it.write(JSONObject().put("name","Recall-${UUID.randomUUID()}.rcb").put("parents",JSONArray(listOf("appDataFolder")))
                .put("mimeType","application/octet-stream").put("appProperties",properties).toString().toByteArray()) }
            if(init.responseCode !in 200..299)throw DriveFailure(init.responseCode)
            session=init.getHeaderField("Location") ?: error("Upload could not start")
            require(session.startsWith("https://www.googleapis.com/"))
        } finally { init.disconnect() }
        var uploadedId:String?=null
        fraction(0f)
        try {
            file.inputStream().use { input ->
                var position=0L
                while(position<file.length()) {
                    currentCoroutineContext().ensureActive()
                    val size=minOf(8L*1024*1024,file.length()-position).toInt()
                    val c=connection(session,"PUT")
                    try {
                        c.doOutput=true;c.setRequestProperty("Content-Type","application/octet-stream")
                        c.setRequestProperty("Content-Range","bytes $position-${position+size-1}/${file.length()}")
                        c.setFixedLengthStreamingMode(size)
                        c.outputStream.use { out -> val buffer=ByteArray(64*1024);var left=size
                            while(left>0) { currentCoroutineContext().ensureActive();val n=input.read(buffer,0,minOf(left,buffer.size));require(n>0);out.write(buffer,0,n);left-=n;fraction((position+size-left).toFloat()/file.length()) } }
                        val code=c.responseCode
                        if(position+size==file.length())uploadedId=response(c).getString("id")
                        else { if(code!=308)throw DriveFailure(code)
                            require(c.getHeaderField("Range")=="bytes=0-${position+size-1}") }
                        position+=size;progress("Uploading… ${position*100/file.length()}%")
                    } finally { c.disconnect() }
                }
            }
            val id=uploadedId ?: error("Upload incomplete")
            val info=json("files/${encode(id)}?fields=id,size,md5Checksum,appProperties")
            val remoteSize = info.optLong("size", info.optString("size").toLongOrNull() ?: -1L)
            val remoteMd5 = info.optString("md5Checksum", "")
            val localHash = hash(file)
            require((remoteSize == -1L || remoteSize == file.length()) && (remoteMd5.isEmpty() || remoteMd5.equals(localHash, ignoreCase = true)))
            properties.put("complete","true")
            json("files/${encode(id)}","PATCH",JSONObject().put("appProperties",properties))
            return cloud(json("files/${encode(id)}?fields=id,size,md5Checksum,appProperties"))
        } catch(e:Exception) { uploadedId?.let { runCatching { delete(it) } };throw e }
    }
    suspend fun download(backup:CloudBackup,target:File,progress:(String)->Unit) {
        require(backup in list())
        val c=connection("https://www.googleapis.com/drive/v3/files/${encode(backup.id)}?alt=media","GET")
        try {
            if(c.responseCode !in 200..299)throw DriveFailure(c.responseCode)
            c.inputStream.use { input -> target.outputStream().use { out -> val buffer=ByteArray(64*1024);var count=0L
                while(true) { currentCoroutineContext().ensureActive();val n=input.read(buffer);if(n<0)break;count+=n
                    require(count<=backup.size);out.write(buffer,0,n);progress("Downloading… ${count*100/backup.size.coerceAtLeast(1)}%") }
                require(count==backup.size) } }
            require(hash(target)==backup.md5)
        } finally { c.disconnect() }
    }
    fun delete(id:String) { json("files/${encode(id)}","DELETE") }
    fun retainThree() { list().drop(3).forEach { delete(it.id) } }
    fun deleteLegacyEmbeddedBackups() {
        candidates(all=true).forEach { candidate ->
            val props = candidate.optJSONObject("appProperties")
            val recoveryMode = props?.optString("recoveryMode")
            if (recoveryMode != "PASSPHRASE") {
                candidate.optString("id").takeIf(String::isNotBlank)?.let(::delete)
            }
        }
    }
    fun deleteAll() { candidates(all=true).forEach { delete(it.getString("id")) } }
}
