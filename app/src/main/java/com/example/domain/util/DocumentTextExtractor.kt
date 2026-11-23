package com.example.domain.util

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.model.ExtractedDocumentContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.Inflater
import java.util.zip.ZipInputStream

object DocumentTextExtractor {

    private const val MAX_FILE_BYTES = 15 * 1024 * 1024 // 15 MB safety guard

    suspend fun extractFromUri(context: Context, uri: Uri): Result<ExtractedDocumentContent> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val fileName = resolveFileName(context, uri)
                val mimeType = resolver.getType(uri).orEmpty().lowercase()
                val rawBytes = resolver.openInputStream(uri)?.use { readBoundedBytes(it) }
                    ?: error("Unable to open the selected document.")

                val isDocx = fileName.endsWith(".docx", ignoreCase = true) ||
                    mimeType.contains("wordprocessingml") ||
                    (rawBytes.size >= 2 && rawBytes[0] == 0x50.toByte() && rawBytes[1] == 0x4B.toByte())

                val isPdf = fileName.endsWith(".pdf", ignoreCase = true) ||
                    mimeType.contains("pdf") ||
                    (rawBytes.size >= 4 && String(rawBytes, 0, 4, Charsets.US_ASCII) == "%PDF")

                when {
                    isDocx -> {
                        val text = extractDocxText(rawBytes)
                        val estimatedPages = (text.length / 2600).coerceAtLeast(1)
                        ExtractedDocumentContent(
                            fileName = fileName,
                            fileType = "DOCX",
                            pageCount = estimatedPages,
                            text = text,
                            extractionWarning = if (text.isBlank()) {
                                "DOCX contained no readable body text. You can paste contract clauses below."
                            } else null
                        )
                    }

                    isPdf -> {
                        val pageCount = countPdfPages(context, uri)
                        val text = extractPdfText(rawBytes)
                        val warning = if (text.isBlank()) {
                            "This PDF appears to use scanned images or custom font encodings ($pageCount page(s)). Paste text below or connect your FastAPI OCR pipeline."
                        } else null
                        ExtractedDocumentContent(
                            fileName = fileName,
                            fileType = "PDF",
                            pageCount = pageCount.coerceAtLeast(1),
                            text = text,
                            extractionWarning = warning
                        )
                    }

                    else -> {
                        val text = rawBytes.toString(Charsets.UTF_8).trim()
                        ExtractedDocumentContent(
                            fileName = fileName,
                            fileType = "TEXT",
                            pageCount = (text.length / 2600).coerceAtLeast(1),
                            text = text
                        )
                    }
                }
            }
        }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "contract_document"
    }

    private fun readBoundedBytes(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_FILE_BYTES) {
                error("Document exceeds the 15 MB upload limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun extractDocxText(bytes: ByteArray): String {
        val paragraphs = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val xmlBytes = zis.readBytes()
                    paragraphs.addAll(parseWordDocumentXml(xmlBytes))
                    break
                }
                entry = zis.nextEntry
            }
        }
        return paragraphs.filter { it.isNotBlank() }.joinToString("\n\n").trim()
    }

    private fun parseWordDocumentXml(xmlBytes: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val currentParagraph = StringBuilder()
        var eventType = parser.eventType
        var insideText = false

        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "w:p", "p" -> currentParagraph.clear()
                        "w:t", "t" -> insideText = true
                        "w:tab", "tab" -> currentParagraph.append('\t')
                        "w:br", "br" -> currentParagraph.append('\n')
                    }
                }

                XmlPullParser.TEXT -> {
                    if (insideText) {
                        currentParagraph.append(parser.text.orEmpty())
                    }
                }

                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "w:t", "t" -> insideText = false
                        "w:p", "p" -> {
                            val line = currentParagraph.toString().trim()
                            if (line.isNotEmpty()) result += line
                            currentParagraph.clear()
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return result
    }

    private fun countPdfPages(context: Context, uri: Uri): Int {
        return runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    renderer.pageCount
                }
            } ?: 1
        }.getOrDefault(1)
    }

    /**
     * Pure-Kotlin PDF content-stream parser supporting uncompressed & FlateDecode streams,
     * BT..ET text blocks, Tj / TJ operators, and PDF escaped/UTF-16BE string literals.
     */
    private fun extractPdfText(rawBytes: ByteArray): String {
        val rawLatin = String(rawBytes, Charsets.ISO_8859_1)
        val extractedBlocks = mutableListOf<String>()

        var searchFrom = 0
        while (searchFrom < rawLatin.length) {
            val streamMarker = rawLatin.indexOf("stream", searchFrom)
            if (streamMarker < 0) break

            // Verify token boundary before "stream"
            val validPrefix = streamMarker == 0 || rawLatin[streamMarker - 1].isWhitespace() || rawLatin[streamMarker - 1] == '>'
            if (!validPrefix) {
                searchFrom = streamMarker + 6
                continue
            }

            var dataStart = streamMarker + 6
            if (dataStart < rawLatin.length && rawLatin[dataStart] == '\r') dataStart++
            if (dataStart < rawLatin.length && rawLatin[dataStart] == '\n') dataStart++

            val endStream = rawLatin.indexOf("endstream", dataStart)
            if (endStream < 0) break

            val headerLookback = rawLatin.substring((streamMarker - 220).coerceAtLeast(0), streamMarker)
            val isFlate = headerLookback.contains("/FlateDecode")
            val slice = rawBytes.copyOfRange(dataStart, endStream)

            val decodedStreamBytes = if (isFlate) {
                inflateZlib(slice) ?: slice
            } else {
                inflateZlib(slice) ?: slice
            }

            val streamText = String(decodedStreamBytes, Charsets.ISO_8859_1)
            if (streamText.contains("BT") && (streamText.contains("Tj") || streamText.contains("TJ"))) {
                val parsed = parsePdfTextOperators(streamText)
                if (parsed.isNotBlank()) {
                    extractedBlocks += parsed
                }
            }

            searchFrom = endStream + 9
        }

        return extractedBlocks
            .joinToString("\n\n")
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
    }

    private fun inflateZlib(compressed: ByteArray): ByteArray? {
        if (compressed.isEmpty()) return null
        return runCatching {
            val inflater = Inflater()
            try {
                inflater.setInput(compressed)
                val output = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                while (!inflater.finished()) {
                    val count = inflater.inflate(buf)
                    if (count == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    } else {
                        output.write(buf, 0, count)
                    }
                    if (output.size() > 8 * 1024 * 1024) break
                }
                val bytes = output.toByteArray()
                if (bytes.isNotEmpty()) bytes else null
            } finally {
                inflater.end()
            }
        }.getOrNull()
    }

    private fun parsePdfTextOperators(stream: String): String {
        val sb = StringBuilder()
        val btPattern = Regex("""BT(.*?)ET""", RegexOption.DOT_MATCHES_ALL)
        val tjOrArrayPattern = Regex("""(\[(?:[^\[\]]|\((?:\\.|[^\\()])*\))*\])\s*TJ|(\((?:\\.|[^\\()])*\))\s*Tj""")

        for (btMatch in btPattern.findAll(stream)) {
            val block = btMatch.groupValues[1]
            val lineBuilder = StringBuilder()
            for (op in tjOrArrayPattern.findAll(block)) {
                val tjArray = op.groupValues[1]
                val tjSingle = op.groupValues[2]
                if (tjSingle.isNotEmpty()) {
                    lineBuilder.append(decodePdfLiteral(tjSingle))
                } else if (tjArray.isNotEmpty()) {
                    val itemRegex = Regex("""(\((?:\\.|[^\\()])*\))|(-?\d+(?:\.\d+)?)""")
                    for (item in itemRegex.findAll(tjArray)) {
                        val lit = item.groupValues[1]
                        val kern = item.groupValues[2]
                        if (lit.isNotEmpty()) {
                            lineBuilder.append(decodePdfLiteral(lit))
                        } else if (kern.isNotEmpty()) {
                            val num = kern.toDoubleOrNull() ?: 0.0
                            if (num < -140.0 && lineBuilder.isNotEmpty() && !lineBuilder.last().isWhitespace()) {
                                lineBuilder.append(' ')
                            }
                        }
                    }
                }
                if (block.contains("T*") || block.contains("Td") || block.contains("TD")) {
                    // keep flowing cleanly
                }
            }
            val cleaned = lineBuilder.toString().trim()
            if (cleaned.isNotEmpty()) {
                sb.append(cleaned).append('\n')
            }
        }
        return sb.toString().trim()
    }

    private fun decodePdfLiteral(rawWithParens: String): String {
        if (rawWithParens.length < 2) return ""
        val inner = rawWithParens.substring(1, rawWithParens.length - 1)
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < inner.length) {
            val c = inner[i]
            if (c == '\\' && i + 1 < inner.length) {
                val next = inner[i + 1]
                when (next) {
                    'n' -> { out.write('\n'.code); i += 2 }
                    'r' -> { out.write('\r'.code); i += 2 }
                    't' -> { out.write('\t'.code); i += 2 }
                    'b' -> { out.write('\b'.code); i += 2 }
                    'f' -> { out.write(0x0C); i += 2 }
                    '(', ')', '\\' -> { out.write(next.code); i += 2 }
                    in '0'..'7' -> {
                        var octal = ""
                        var j = i + 1
                        while (j < inner.length && octal.length < 3 && inner[j] in '0'..'7') {
                            octal += inner[j]
                            j++
                        }
                        out.write(octal.toInt(8))
                        i = j
                    }
                    else -> { out.write(next.code); i += 2 }
                }
            } else {
                out.write(c.code)
                i++
            }
        }
        val bytes = out.toByteArray()
        return if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        } else {
            String(bytes, Charsets.ISO_8859_1)
        }
    }
}
