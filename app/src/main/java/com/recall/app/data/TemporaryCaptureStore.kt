package com.recall.app.data

import android.content.Context
import java.io.File
import java.util.UUID

/** Camera staging only. Never accepts a provider path and never touches Gallery media. */
class TemporaryCaptureStore(context: Context) {
    private val dir=File(context.cacheDir,"camera/temporary_click")
    fun create(video: Boolean=false): File {
        check(dir.mkdirs() || dir.isDirectory)
        return File(dir,"owned_${UUID.randomUUID()}.${if(video) "mp4" else "jpg"}").apply { check(createNewFile()) }
    }
    fun owned(path: String?): File? = path?.let {
        val file=File(it).canonicalFile
        file.takeIf { f -> f.parentFile == dir.canonicalFile && f.name.startsWith("owned_") && f.extension in setOf("jpg","mp4") }
    }
    fun delete(path: String?) { owned(path)?.delete() }
    fun cleanupStale(now: Long=System.currentTimeMillis()) {
        dir.listFiles()?.forEach { file -> if(now-file.lastModified()>24*3_600_000L) delete(file.path) }
    }
    fun clear(): Boolean {
        var complete=true
        dir.listFiles()?.forEach { if(owned(it.path)?.delete() != true) complete=false }
        return complete
    }
}
