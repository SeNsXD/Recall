package com.recall.app.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class VoiceNoteRecorder(context: Context) {
    private val app = context.applicationContext
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startedAt: Long = 0L

    fun start(): File {
        check(recorder == null) { "Already recording" }
        val dir = File(app.filesDir, "voice_notes").apply { mkdirs() }
        val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(app) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(128_000)
            r.setAudioSamplingRate(44_100)
            r.setOutputFile(file.absolutePath)
            r.prepare()
            r.start()
        } catch (t: Throwable) {
            runCatching { r.release() }
            file.delete()
            throw t
        }
        recorder = r
        currentFile = file
        startedAt = System.currentTimeMillis()
        return file
    }

    fun stop(): Pair<File, Long>? {
        val r = recorder ?: return null
        val file = currentFile
        val duration = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
        recorder = null
        currentFile = null
        startedAt = 0L
        return try {
            r.stop()
            r.release()
            if (file != null && file.isFile && file.length() > 0L) file to duration else null
        } catch (_: Throwable) {
            runCatching { r.release() }
            file?.delete()
            null
        }
    }

    /** Loudest sample since the last call (0..32767); 0 when not recording. Drives the live level animation. */
    fun maxAmplitude(): Int = try { recorder?.maxAmplitude ?: 0 } catch (_: Throwable) { 0 }

    fun cancel() {
        val r = recorder
        recorder = null
        val file = currentFile
        currentFile = null
        startedAt = 0L
        if (r != null) {
            runCatching { r.stop() }
            runCatching { r.release() }
        }
        file?.delete()
    }
}
