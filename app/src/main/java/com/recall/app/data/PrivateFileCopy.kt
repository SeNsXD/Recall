package com.recall.app.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Copies a stream without buffering the whole file and leaves a little working room for Android. */
internal suspend fun copyIntoPrivateFile(
    source: InputStream,
    destination: File,
    maxBytes: Long? = null,
): Long {
    val parent = destination.absoluteFile.parentFile
        ?: throw IOException("Couldn't find the destination folder")
    val buffer = ByteArray(COPY_BUFFER_BYTES)
    var total = 0L

    source.use { input ->
        FileOutputStream(destination).use { output ->
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue

                val nextTotal = total + count
                if (nextTotal < total || (maxBytes != null && nextTotal > maxBytes)) {
                    throw IOException("This file is larger than Recall can save")
                }

                val freeBytes = parent.usableSpace.coerceAtLeast(0L)
                if (freeBytes < MIN_REMAINING_STORAGE_BYTES ||
                    count.toLong() > freeBytes - MIN_REMAINING_STORAGE_BYTES
                ) {
                    throw IOException("Not enough free phone storage to save this file")
                }

                output.write(buffer, 0, count)
                total = nextTotal
            }
            output.flush()
            output.fd.sync()
        }
    }
    return total
}

/** Writes shared text in bounded encoder chunks instead of allocating a second byte array for all of it. */
internal suspend fun writeTextIntoPrivateFile(text: String, destination: File): Long {
    val parent = destination.absoluteFile.parentFile
        ?: throw IOException("Couldn't find the destination folder")
    val coroutineContext = currentCoroutineContext()
    var total = 0L
    FileOutputStream(destination).use { fileOutput ->
        val guardedOutput = object : OutputStream() {
            override fun write(value: Int) {
                checkRoom(1)
                fileOutput.write(value)
                total++
            }

            override fun write(buffer: ByteArray, offset: Int, length: Int) {
                if (length == 0) return
                checkRoom(length)
                fileOutput.write(buffer, offset, length)
                total += length
            }

            private fun checkRoom(incoming: Int) {
                coroutineContext.ensureActive()
                val freeBytes = parent.usableSpace.coerceAtLeast(0L)
                if (freeBytes < MIN_REMAINING_STORAGE_BYTES ||
                    incoming.toLong() > freeBytes - MIN_REMAINING_STORAGE_BYTES
                ) {
                    throw IOException("Not enough free phone storage to save this text")
                }
            }
        }
        val writer = OutputStreamWriter(guardedOutput, StandardCharsets.UTF_8)
        writer.write(text)
        writer.close()
        fileOutput.fd.sync()
    }
    return total
}

private const val COPY_BUFFER_BYTES = 64 * 1024
private const val MIN_REMAINING_STORAGE_BYTES = 16L * 1024L * 1024L
