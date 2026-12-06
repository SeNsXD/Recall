package com.recall.app.data

import android.util.Xml
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

/** Reads only the main DOCX text part and bounds both expanded XML bytes and returned characters. */
object DocxTextReader {
    private const val MAX_EXPANDED_XML_BYTES = 16L * 1024L * 1024L

    suspend fun read(file: File, maxCharacters: Int): String = withContext(Dispatchers.IO) {
        require(maxCharacters > 0)
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: return@use ""
            val boundedInput = ExpandedXmlLimitInputStream(zip.getInputStream(entry), MAX_EXPANDED_XML_BYTES)
            boundedInput.use { input ->
                val parser = Xml.newPullParser()
                parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
                parser.setInput(input, null)

                val output = StringBuilder(minOf(maxCharacters, 32_768))
                var insideText = false
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT && output.length < maxCharacters) {
                    when (event) {
                        XmlPullParser.START_TAG -> when (parser.name) {
                            "p" -> if (output.isNotEmpty() && output.last() != '\n') output.append('\n')
                            "t" -> insideText = true
                            "tab" -> output.append('\t')
                            "br", "cr" -> output.append('\n')
                            "tc" -> if (output.isNotEmpty() && output.last() != '\t' && output.last() != '\n') output.append("   ")
                        }
                        XmlPullParser.END_TAG -> if (parser.name == "t") insideText = false
                        XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (insideText) {
                            val text = parser.text.orEmpty()
                            val remaining = maxCharacters - output.length
                            output.append(text, 0, minOf(text.length, remaining))
                        }
                    }
                    if (output.length >= maxCharacters) break
                    event = parser.next()
                }
                output.toString()
            }
        }
    }

    /** A malformed ZIP entry can't inflate indefinitely even when its central-directory size is false. */
    private class ExpandedXmlLimitInputStream(input: InputStream, private val limit: Long) : FilterInputStream(input) {
        private var bytesRead = 0L

        override fun read(): Int {
            if (bytesRead >= limit) {
                val extra = `in`.read()
                if (extra < 0) return -1
                throw IOException("The Word document is too large to preview safely")
            }
            val value = `in`.read()
            if (value >= 0) bytesRead++
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (bytesRead >= limit) {
                val extra = `in`.read()
                if (extra < 0) return -1
                throw IOException("The Word document is too large to preview safely")
            }
            val allowed = minOf(length.toLong(), limit - bytesRead).toInt()
            val count = `in`.read(buffer, offset, allowed)
            if (count > 0) bytesRead += count
            return count
        }
    }
}
