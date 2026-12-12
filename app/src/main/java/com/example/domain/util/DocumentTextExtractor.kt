package com.example.domain.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer as AndroidPdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.domain.model.AppLanguage
import com.example.domain.model.ExtractionOutcome
import com.example.domain.model.ExtractionProgress
import com.example.domain.model.ExtractionStatus
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.rendering.ImageType
import com.tom_roush.pdfbox.rendering.PDFRenderer
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream

class DocumentTextExtractor(
    private val ocrEngine: OcrEngine,
    private val maxFileBytes: Long = DEFAULT_MAX_FILE_BYTES
) {
    suspend fun extractFromUri(
        context: Context,
        uri: Uri,
        language: AppLanguage = AppLanguage.EN,
        onProgress: (ExtractionProgress) -> Unit = {}
    ): ExtractionOutcome = withContext(Dispatchers.IO) {
        ensurePdfBoxInitialized(context)

        val resolver = context.contentResolver
        val fileName = resolveFileName(context, uri)
        val mimeType = resolver.getType(uri).orEmpty().lowercase()

        onProgress(
            ExtractionProgress(
                status = ExtractionStatus.DETECTING_TYPE,
                message = "Inspecting $fileName..."
            )
        )

        val declaredSize = resolveFileSize(context, uri)
        if (declaredSize != null && declaredSize > maxFileBytes) {
            return@withContext ExtractionOutcome(
                status = ExtractionStatus.SIZE_LIMIT_EXCEEDED,
                fileName = fileName,
                fileType = inferExtensionType(fileName, mimeType),
                pageCount = 0,
                extractedText = "",
                errorMessage = "File size (${formatMb(declaredSize)}) exceeds the ${formatMb(maxFileBytes)} limit."
            )
        }

        val rawBytes = try {
            resolver.openInputStream(uri)?.use { stream ->
                readBoundedBytes(stream, maxFileBytes)
            } ?: return@withContext ExtractionOutcome(
                status = ExtractionStatus.CORRUPTED_FILE,
                fileName = fileName,
                fileType = inferExtensionType(fileName, mimeType),
                pageCount = 0,
                extractedText = "",
                errorMessage = "Unable to open the selected file stream."
            )
        } catch (e: SizeLimitExceededException) {
            return@withContext ExtractionOutcome(
                status = ExtractionStatus.SIZE_LIMIT_EXCEEDED,
                fileName = fileName,
                fileType = inferExtensionType(fileName, mimeType),
                pageCount = 0,
                extractedText = "",
                errorMessage = e.message
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return@withContext ExtractionOutcome(
                status = ExtractionStatus.CORRUPTED_FILE,
                fileName = fileName,
                fileType = inferExtensionType(fileName, mimeType),
                pageCount = 0,
                extractedText = "",
                errorMessage = "Failed to read file: ${e.localizedMessage ?: "I/O error"}"
            )
        }

        extractFromBytes(
            context = context,
            bytes = rawBytes,
            fileName = fileName,
            mimeType = mimeType,
            language = language,
            sourceUri = uri,
            onProgress = onProgress
        )
    }

    suspend fun extractFromBytes(
        context: Context? = null,
        bytes: ByteArray,
        fileName: String,
        mimeType: String = "",
        language: AppLanguage = AppLanguage.EN,
        sourceUri: Uri? = null,
        onProgress: (ExtractionProgress) -> Unit = {}
    ): ExtractionOutcome = withContext(Dispatchers.IO) {
        if (context != null) {
            ensurePdfBoxInitialized(context)
        }

        if (bytes.size.toLong() > maxFileBytes) {
            return@withContext ExtractionOutcome(
                status = ExtractionStatus.SIZE_LIMIT_EXCEEDED,
                fileName = fileName,
                fileType = inferExtensionType(fileName, mimeType),
                pageCount = 0,
                extractedText = "",
                errorMessage = "File size (${formatMb(bytes.size.toLong())}) exceeds the ${formatMb(maxFileBytes)} limit."
            )
        }

        if (bytes.isEmpty()) {
            return@withContext ExtractionOutcome(
                status = ExtractionStatus.EMPTY_DOCUMENT,
                fileName = fileName,
                fileType = inferExtensionType(fileName, mimeType),
                pageCount = 0,
                extractedText = "",
                errorMessage = "The selected document is empty (0 bytes)."
            )
        }

        val detectedType = detectFileType(bytes, fileName, mimeType)
        when (detectedType) {
            DetectedFileType.PDF -> extractPdf(context, bytes, fileName, language, sourceUri, onProgress)
            DetectedFileType.DOCX -> extractDocx(bytes, fileName, language, onProgress)
            DetectedFileType.IMAGE -> extractImage(bytes, fileName, language, onProgress)
            DetectedFileType.TXT -> extractTxt(bytes, fileName, onProgress)
            DetectedFileType.UNSUPPORTED -> ExtractionOutcome(
                status = ExtractionStatus.UNSUPPORTED_FORMAT,
                fileName = fileName,
                fileType = "UNSUPPORTED",
                pageCount = 0,
                extractedText = "",
                errorMessage = "Unsupported file format for \"$fileName\". Supported formats: PDF, DOCX, TXT, JPG, PNG."
            )
        }
    }

    private suspend fun extractPdf(
        context: Context?,
        bytes: ByteArray,
        fileName: String,
        language: AppLanguage,
        sourceUri: Uri?,
        onProgress: (ExtractionProgress) -> Unit
    ): ExtractionOutcome {
        val document: PDDocument = try {
            PDDocument.load(ByteArrayInputStream(bytes))
        } catch (e: CancellationException) {
            throw e
        } catch (e: InvalidPasswordException) {
            Log.w(TAG, "Encrypted/password-protected PDF $fileName", e)
            return ExtractionOutcome(
                status = ExtractionStatus.PASSWORD_PROTECTED,
                fileName = fileName,
                fileType = "PDF",
                pageCount = 0,
                extractedText = "",
                errorMessage = "This PDF is password-protected or encrypted. Please upload an unlocked copy."
            )
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            val isPasswordError = msg.contains("password", ignoreCase = true) ||
                msg.contains("encrypted", ignoreCase = true) ||
                msg.contains("decrypt", ignoreCase = true)
            if (isPasswordError) {
                return ExtractionOutcome(
                    status = ExtractionStatus.PASSWORD_PROTECTED,
                    fileName = fileName,
                    fileType = "PDF",
                    pageCount = 0,
                    extractedText = "",
                    errorMessage = "This PDF is password-protected or encrypted. Please upload an unlocked copy."
                )
            }
            Log.e(TAG, "PDFBox failed to load PDF $fileName", e)
            return ExtractionOutcome(
                status = ExtractionStatus.CORRUPTED_FILE,
                fileName = fileName,
                fileType = "PDF",
                pageCount = 0,
                extractedText = "",
                errorMessage = "The uploaded PDF appears corrupted or unreadable. Please try a different file."
            )
        }

        return document.use { pdf ->
            val totalPages = pdf.numberOfPages
            if (totalPages <= 0) {
                return@use ExtractionOutcome(
                    status = ExtractionStatus.EMPTY_DOCUMENT,
                    fileName = fileName,
                    fileType = "PDF",
                    pageCount = 0,
                    extractedText = "",
                    errorMessage = "This PDF contains 0 pages."
                )
            }

            val stripper = PDFTextStripper().apply {
                sortByPosition = true
                addMoreFormatting = true
                paragraphStart = "\n"
                lineSeparator = "\n"
            }
            val pdfBoxRenderer = PDFRenderer(pdf)

            val pageTexts = mutableListOf<String>()
            val warnings = mutableListOf<String>()
            val pageErrors = mutableListOf<String>()
            val confidences = mutableListOf<Float>()
            var ocrPagesCount = 0
            var lastOcrEngine: String? = null

            for (pageIndex in 0 until totalPages) {
                val pageNum = pageIndex + 1
                onProgress(
                    ExtractionProgress(
                        status = ExtractionStatus.EXTRACTING_DIGITAL_TEXT,
                        currentPage = pageNum,
                        totalPages = totalPages,
                        ocrPagesProcessed = ocrPagesCount,
                        message = "Extracting page $pageNum of $totalPages..."
                    )
                )

                val digitalText = try {
                    stripper.startPage = pageNum
                    stripper.endPage = pageNum
                    stripper.getText(pdf).trim()
                } catch (e: Exception) {
                    Log.w(TAG, "Digital PDF text extraction failed on page $pageNum", e)
                    ""
                }

                if (isMeaningfulDigitalText(digitalText)) {
                    pageTexts += "--- Page $pageNum ---\n${normalizeParagraphs(digitalText)}"
                } else {
                    // Page appears scanned or image-only -> render & run OCR
                    onProgress(
                        ExtractionProgress(
                            status = ExtractionStatus.RUNNING_OCR,
                            currentPage = pageNum,
                            totalPages = totalPages,
                            ocrPagesProcessed = ocrPagesCount,
                            message = "Running OCR on page $pageNum of $totalPages..."
                        )
                    )

                    val bitmap = renderPdfPageBitmap(context, pdfBoxRenderer, sourceUri, pageIndex)
                    if (bitmap == null) {
                        pageErrors += "Page $pageNum: Could not render page image for OCR."
                        continue
                    }

                    try {
                        ocrPagesCount++
                        val ocrResult = ocrEngine.recognizeText(bitmap, language)
                        ocrResult.onSuccess { res ->
                            lastOcrEngine = res.engineName
                            res.averageConfidence?.let { confidences += it }
                            res.warning?.let { w ->
                                if (w !in warnings) warnings += w
                            }
                            val recognized = res.text.trim()
                            if (recognized.isNotEmpty()) {
                                pageTexts += "--- Page $pageNum (OCR) ---\n$recognized"
                            } else {
                                warnings += "Page $pageNum: OCR found no readable text."
                            }
                        }.onFailure { err ->
                            pageErrors += "Page $pageNum OCR failed: ${err.localizedMessage ?: "Recognition error"}"
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }
            }

            val combinedText = pageTexts.joinToString("\n\n").trim()
            val avgConfidence = if (confidences.isNotEmpty()) confidences.average().toFloat() else null

            val finalStatus = when {
                combinedText.isBlank() && pageErrors.isNotEmpty() -> ExtractionStatus.OCR_FAILED
                combinedText.isBlank() && ocrPagesCount > 0 -> ExtractionStatus.SCANNED_NO_TEXT
                combinedText.isBlank() -> ExtractionStatus.EMPTY_DOCUMENT
                pageErrors.isNotEmpty() || warnings.isNotEmpty() -> ExtractionStatus.PARTIAL_SUCCESS
                else -> ExtractionStatus.COMPLETED
            }

            val finalError = when (finalStatus) {
                ExtractionStatus.OCR_FAILED -> pageErrors.joinToString("\n")
                ExtractionStatus.SCANNED_NO_TEXT -> "No readable text could be recognized from the scanned PDF pages."
                ExtractionStatus.EMPTY_DOCUMENT -> "The PDF document contains no extractable text."
                else -> null
            }

            ExtractionOutcome(
                status = finalStatus,
                fileName = fileName,
                fileType = "PDF",
                pageCount = totalPages,
                extractedText = combinedText,
                ocrUsed = ocrPagesCount > 0,
                ocrEngineLabel = lastOcrEngine,
                ocrConfidence = avgConfidence,
                warnings = warnings,
                pageErrors = pageErrors,
                errorMessage = finalError
            )
        }
    }

    private fun renderPdfPageBitmap(
        context: Context?,
        pdfBoxRenderer: PDFRenderer,
        sourceUri: Uri?,
        pageIndex: Int
    ): Bitmap? {
        // Primary: PDFBox renderer (works across Android & JVM Robolectric)
        val pdfBoxBitmap = runCatching {
            pdfBoxRenderer.renderImageWithDPI(pageIndex, 200f, ImageType.RGB)
        }.onFailure {
            Log.w(TAG, "PDFBox PDFRenderer failed on page ${pageIndex + 1}, trying Android PdfRenderer", it)
        }.getOrNull()

        if (pdfBoxBitmap != null) return pdfBoxBitmap

        // Fallback: Native Android PdfRenderer if Uri is available
        if (context != null && sourceUri != null) {
            return runCatching {
                context.contentResolver.openFileDescriptor(sourceUri, "r")?.use { pfd ->
                    AndroidPdfRenderer(pfd).use { renderer ->
                        if (pageIndex < renderer.pageCount) {
                            renderer.openPage(pageIndex).use { page ->
                                val scale = 2
                                val width = (page.width * scale).coerceIn(600, 2400)
                                val height = (page.height * scale).coerceIn(800, 3200)
                                val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(android.graphics.Color.WHITE)
                                page.render(bmp, null, null, AndroidPdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                bmp
                            }
                        } else null
                    }
                }
            }.getOrNull()
        }
        return null
    }

    private suspend fun extractDocx(
        bytes: ByteArray,
        fileName: String,
        language: AppLanguage,
        onProgress: (ExtractionProgress) -> Unit
    ): ExtractionOutcome {
        onProgress(
            ExtractionProgress(
                status = ExtractionStatus.EXTRACTING_DIGITAL_TEXT,
                currentPage = 1,
                totalPages = 1,
                message = "Reading DOCX structure, tables & media..."
            )
        )

        // Encrypted Office OOXML (.docx) wraps EncryptedPackage inside an OLE2 Compound Binary header
        val ole2Magic = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte()
        )
        if (bytes.size >= 8 && bytes.copyOfRange(0, 8).contentEquals(ole2Magic)) {
            return ExtractionOutcome(
                status = ExtractionStatus.PASSWORD_PROTECTED,
                fileName = fileName,
                fileType = "DOCX",
                pageCount = 0,
                extractedText = "",
                errorMessage = "This DOCX file is password-protected or encrypted. Please upload an unlocked copy."
            )
        }

        val entries = linkedMapOf<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                var totalUncompressed = 0L
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val content = readBoundedBytes(zis, maxFileBytes)
                        totalUncompressed += content.size
                        if (totalUncompressed > maxFileBytes * 3) {
                            return ExtractionOutcome(
                                status = ExtractionStatus.SIZE_LIMIT_EXCEEDED,
                                fileName = fileName,
                                fileType = "DOCX",
                                pageCount = 0,
                                extractedText = "",
                                errorMessage = "Expanded DOCX contents exceed safety size limit."
                            )
                        }
                        entries[entry.name] = content
                    }
                    entry = zis.nextEntry
                }
            }
        } catch (e: SizeLimitExceededException) {
            return ExtractionOutcome(
                status = ExtractionStatus.SIZE_LIMIT_EXCEEDED,
                fileName = fileName,
                fileType = "DOCX",
                pageCount = 0,
                extractedText = "",
                errorMessage = e.message
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage.orEmpty()
            val encryptedZip = msg.contains("encrypt", ignoreCase = true) ||
                msg.contains("password", ignoreCase = true)
            if (encryptedZip) {
                return ExtractionOutcome(
                    status = ExtractionStatus.PASSWORD_PROTECTED,
                    fileName = fileName,
                    fileType = "DOCX",
                    pageCount = 0,
                    extractedText = "",
                    errorMessage = "This DOCX file is password-protected or encrypted. Please upload an unlocked copy."
                )
            }
            return ExtractionOutcome(
                status = ExtractionStatus.CORRUPTED_FILE,
                fileName = fileName,
                fileType = "DOCX",
                pageCount = 0,
                extractedText = "",
                errorMessage = "The uploaded DOCX file appears corrupted or unreadable."
            )
        }

        if (entries.containsKey("EncryptedPackage") || entries.containsKey("EncryptionInfo")) {
            return ExtractionOutcome(
                status = ExtractionStatus.PASSWORD_PROTECTED,
                fileName = fileName,
                fileType = "DOCX",
                pageCount = 0,
                extractedText = "",
                errorMessage = "This DOCX file is password-protected or encrypted. Please upload an unlocked copy."
            )
        }

        val documentXml = entries["word/document.xml"]
            ?: return ExtractionOutcome(
                status = ExtractionStatus.CORRUPTED_FILE,
                fileName = fileName,
                fileType = "DOCX",
                pageCount = 0,
                extractedText = "",
                errorMessage = "Invalid or corrupted DOCX file: missing word/document.xml."
            )

        val sections = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val pageErrors = mutableListOf<String>()
        val confidences = mutableListOf<Float>()
        var ocrUsed = false
        var ocrEngineName: String? = null

        try {
            // Headers
            entries.keys.filter { it.startsWith("word/header") && it.endsWith(".xml") }
                .sorted()
                .forEach { key ->
                    val headerText = parseDocxXml(entries.getValue(key))
                    if (headerText.isNotBlank()) sections += headerText
                }

            // Main Body (paragraphs, headings, lists, tables)
            val bodyText = parseDocxXml(documentXml)
            if (bodyText.isNotBlank()) {
                sections += bodyText
            }

            // Footers
            entries.keys.filter { it.startsWith("word/footer") && it.endsWith(".xml") }
                .sorted()
                .forEach { key ->
                    val footerText = parseDocxXml(entries.getValue(key))
                    if (footerText.isNotBlank()) sections += footerText
                }
        } catch (e: Exception) {
            return ExtractionOutcome(
                status = ExtractionStatus.CORRUPTED_FILE,
                fileName = fileName,
                fileType = "DOCX",
                pageCount = 0,
                extractedText = "",
                errorMessage = "Corrupted DOCX XML content: ${e.localizedMessage ?: "XML parse error"}"
            )
        }

        // Embedded images inside word/media/*
        val mediaEntries = entries.entries
            .filter { (name, _) ->
                name.startsWith("word/media/") && (
                    name.endsWith(".png", true) ||
                        name.endsWith(".jpg", true) ||
                        name.endsWith(".jpeg", true) ||
                        name.endsWith(".webp", true)
                    )
            }
            .sortedBy { it.key }

        if (mediaEntries.isNotEmpty()) {
            mediaEntries.forEachIndexed { idx, (name, mediaBytes) ->
                onProgress(
                    ExtractionProgress(
                        status = ExtractionStatus.RUNNING_OCR,
                        currentPage = idx + 1,
                        totalPages = mediaEntries.size,
                        ocrPagesProcessed = idx,
                        message = "Running OCR on embedded image ${idx + 1} of ${mediaEntries.size}..."
                    )
                )
                val bmp = decodeSampledBitmap(mediaBytes)
                if (bmp != null) {
                    try {
                        ocrUsed = true
                        ocrEngine.recognizeText(bmp, language)
                            .onSuccess { res ->
                                ocrEngineName = res.engineName
                                res.averageConfidence?.let { confidences += it }
                                res.warning?.let { if (it !in warnings) warnings += it }
                                if (res.text.isNotBlank()) {
                                    sections += "[Embedded Image: ${name.substringAfterLast('/')}]\n${res.text}"
                                }
                            }
                            .onFailure { err ->
                                pageErrors += "Embedded image ${name.substringAfterLast('/')}: ${err.localizedMessage ?: "OCR failed"}"
                            }
                    } finally {
                        bmp.recycle()
                    }
                }
            }
        }

        val combined = sections.filter { it.isNotBlank() }.joinToString("\n\n").trim()
        val pageEstimate = (combined.length / 2600).coerceAtLeast(1)

        val status = when {
            combined.isBlank() && pageErrors.isNotEmpty() -> ExtractionStatus.OCR_FAILED
            combined.isBlank() -> ExtractionStatus.EMPTY_DOCUMENT
            pageErrors.isNotEmpty() || warnings.isNotEmpty() -> ExtractionStatus.PARTIAL_SUCCESS
            else -> ExtractionStatus.COMPLETED
        }

        val error = when (status) {
            ExtractionStatus.OCR_FAILED -> pageErrors.joinToString("\n")
            ExtractionStatus.EMPTY_DOCUMENT -> "The DOCX document contains no readable text."
            else -> null
        }

        return ExtractionOutcome(
            status = status,
            fileName = fileName,
            fileType = "DOCX",
            pageCount = if (combined.isBlank()) 0 else pageEstimate,
            extractedText = combined,
            ocrUsed = ocrUsed,
            ocrEngineLabel = ocrEngineName,
            ocrConfidence = if (confidences.isNotEmpty()) confidences.average().toFloat() else null,
            warnings = warnings,
            pageErrors = pageErrors,
            errorMessage = error
        )
    }

    private fun parseDocxXml(xmlBytes: ByteArray): String {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        val outputBlocks = mutableListOf<String>()
        val currentParagraph = StringBuilder()
        var currentStyle: String? = null
        var isListItem = false
        var inTable = false
        val tableRows = mutableListOf<List<String>>()
        var currentRowCells = mutableListOf<String>()
        var inCell = false
        val currentCellParagraphs = mutableListOf<String>()
        var insideText = false

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            val tag = parser.name.orEmpty()
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    when (tag) {
                        "w:tbl", "tbl" -> {
                            inTable = true
                            tableRows.clear()
                        }
                        "w:tr", "tr" -> {
                            if (inTable) currentRowCells = mutableListOf()
                        }
                        "w:tc", "tc" -> {
                            if (inTable) {
                                inCell = true
                                currentCellParagraphs.clear()
                            }
                        }
                        "w:p", "p" -> {
                            currentParagraph.clear()
                            currentStyle = null
                            isListItem = false
                        }
                        "w:pStyle", "pStyle" -> {
                            currentStyle = parser.getAttributeValue(null, "w:val")
                                ?: parser.getAttributeValue(null, "val")
                        }
                        "w:numPr", "numPr" -> {
                            isListItem = true
                        }
                        "w:t", "t", "w:delText", "delText" -> insideText = true
                        "w:tab", "tab" -> currentParagraph.append('\t')
                        "w:br", "br", "w:cr", "cr" -> currentParagraph.append('\n')
                    }
                }

                XmlPullParser.TEXT -> {
                    if (insideText) {
                        currentParagraph.append(parser.text.orEmpty())
                    }
                }

                XmlPullParser.END_TAG -> {
                    when (tag) {
                        "w:t", "t", "w:delText", "delText" -> insideText = false
                        "w:p", "p" -> {
                            val rawLine = currentParagraph.toString().trim()
                            if (rawLine.isNotEmpty()) {
                                val formatted = when {
                                    isListItem -> "• $rawLine"
                                    currentStyle?.contains("Heading", ignoreCase = true) == true ||
                                        currentStyle?.equals("Title", ignoreCase = true) == true ->
                                        rawLine
                                    else -> rawLine
                                }
                                if (inCell) {
                                    currentCellParagraphs += formatted
                                } else {
                                    outputBlocks += formatted
                                }
                            }
                            currentParagraph.clear()
                        }
                        "w:tc", "tc" -> {
                            if (inTable) {
                                inCell = false
                                currentRowCells += currentCellParagraphs.joinToString(" ")
                                currentCellParagraphs.clear()
                            }
                        }
                        "w:tr", "tr" -> {
                            if (inTable && currentRowCells.any { it.isNotBlank() }) {
                                tableRows += currentRowCells.toList()
                            }
                        }
                        "w:tbl", "tbl" -> {
                            if (inTable && tableRows.isNotEmpty()) {
                                val tableText = tableRows.joinToString("\n") { row ->
                                    row.joinToString(" | ")
                                }
                                outputBlocks += tableText
                            }
                            inTable = false
                            tableRows.clear()
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return outputBlocks.joinToString("\n\n").trim()
    }

    private suspend fun extractImage(
        bytes: ByteArray,
        fileName: String,
        language: AppLanguage,
        onProgress: (ExtractionProgress) -> Unit
    ): ExtractionOutcome {
        onProgress(
            ExtractionProgress(
                status = ExtractionStatus.RUNNING_OCR,
                currentPage = 1,
                totalPages = 1,
                ocrPagesProcessed = 0,
                message = "Running OCR on image $fileName..."
            )
        )

        val bitmap = decodeSampledBitmap(bytes)
            ?: return ExtractionOutcome(
                status = ExtractionStatus.CORRUPTED_FILE,
                fileName = fileName,
                fileType = "IMAGE",
                pageCount = 0,
                extractedText = "",
                errorMessage = "Corrupted or unreadable image file: $fileName."
            )

        return try {
            val result = ocrEngine.recognizeText(bitmap, language)
            result.fold(
                onSuccess = { res ->
                    val text = res.text.trim()
                    val warnings = listOfNotNull(res.warning)
                    when {
                        text.isBlank() -> ExtractionOutcome(
                            status = ExtractionStatus.SCANNED_NO_TEXT,
                            fileName = fileName,
                            fileType = "IMAGE",
                            pageCount = 1,
                            extractedText = "",
                            ocrUsed = true,
                            ocrEngineLabel = res.engineName,
                            ocrConfidence = res.averageConfidence,
                            warnings = warnings,
                            errorMessage = "No readable text was detected in the image."
                        )
                        warnings.isNotEmpty() -> ExtractionOutcome(
                            status = ExtractionStatus.PARTIAL_SUCCESS,
                            fileName = fileName,
                            fileType = "IMAGE",
                            pageCount = 1,
                            extractedText = text,
                            ocrUsed = true,
                            ocrEngineLabel = res.engineName,
                            ocrConfidence = res.averageConfidence,
                            warnings = warnings
                        )
                        else -> ExtractionOutcome(
                            status = ExtractionStatus.COMPLETED,
                            fileName = fileName,
                            fileType = "IMAGE",
                            pageCount = 1,
                            extractedText = text,
                            ocrUsed = true,
                            ocrEngineLabel = res.engineName,
                            ocrConfidence = res.averageConfidence
                        )
                    }
                },
                onFailure = { err ->
                    ExtractionOutcome(
                        status = ExtractionStatus.OCR_FAILED,
                        fileName = fileName,
                        fileType = "IMAGE",
                        pageCount = 1,
                        extractedText = "",
                        ocrUsed = true,
                        pageErrors = listOf(err.localizedMessage ?: "OCR failed"),
                        errorMessage = err.localizedMessage ?: "OCR recognition failed for image."
                    )
                }
            )
        } finally {
            bitmap.recycle()
        }
    }

    private fun extractTxt(
        bytes: ByteArray,
        fileName: String,
        onProgress: (ExtractionProgress) -> Unit
    ): ExtractionOutcome {
        onProgress(
            ExtractionProgress(
                status = ExtractionStatus.EXTRACTING_DIGITAL_TEXT,
                currentPage = 1,
                totalPages = 1,
                message = "Reading text document..."
            )
        )
        val text = bytes.toString(Charsets.UTF_8).trim()
        if (text.isBlank()) {
            return ExtractionOutcome(
                status = ExtractionStatus.EMPTY_DOCUMENT,
                fileName = fileName,
                fileType = "TXT",
                pageCount = 0,
                extractedText = "",
                errorMessage = "The text document is empty."
            )
        }
        return ExtractionOutcome(
            status = ExtractionStatus.COMPLETED,
            fileName = fileName,
            fileType = "TXT",
            pageCount = (text.length / 2600).coerceAtLeast(1),
            extractedText = text
        )
    }

    private fun decodeSampledBitmap(bytes: ByteArray, maxDimension: Int = 2200): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDimension || bounds.outHeight / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }

    private fun detectFileType(bytes: ByteArray, fileName: String, mimeType: String): DetectedFileType {
        // Magic bytes first
        if (bytes.size >= 5 && String(bytes, 0, 5, Charsets.US_ASCII) == "%PDF-") {
            return DetectedFileType.PDF
        }
        if (bytes.size >= 4 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        ) {
            return DetectedFileType.IMAGE
        }
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return DetectedFileType.IMAGE
        }
        if (bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
            if (fileName.endsWith(".docx", true) ||
                mimeType.contains("wordprocessingml") ||
                (!fileName.contains('.') && mimeType.isBlank())
            ) {
                return DetectedFileType.DOCX
            }
        }

        // Extension / MIME fallback (ensures corrupted .pdf / .docx are still routed to PDF/DOCX validator and flagged as CORRUPTED_FILE)
        return when {
            fileName.endsWith(".pdf", true) || mimeType.contains("pdf") -> DetectedFileType.PDF
            fileName.endsWith(".docx", true) || mimeType.contains("wordprocessingml") -> DetectedFileType.DOCX
            fileName.endsWith(".jpg", true) || fileName.endsWith(".jpeg", true) ||
                fileName.endsWith(".png", true) || fileName.endsWith(".webp", true) ||
                mimeType.startsWith("image/") -> DetectedFileType.IMAGE
            fileName.endsWith(".txt", true) || fileName.endsWith(".md", true) ||
                fileName.endsWith(".csv", true) || mimeType.startsWith("text/") -> DetectedFileType.TXT
            else -> DetectedFileType.UNSUPPORTED
        }
    }

    private fun inferExtensionType(fileName: String, mimeType: String): String = when {
        fileName.endsWith(".pdf", true) || mimeType.contains("pdf") -> "PDF"
        fileName.endsWith(".docx", true) || mimeType.contains("wordprocessingml") -> "DOCX"
        fileName.endsWith(".jpg", true) || fileName.endsWith(".jpeg", true) ||
            fileName.endsWith(".png", true) || mimeType.startsWith("image/") -> "IMAGE"
        fileName.endsWith(".txt", true) || mimeType.startsWith("text/") -> "TXT"
        else -> "UNKNOWN"
    }

    private fun isMeaningfulDigitalText(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 20) return false
        val alnumCount = trimmed.count { it.isLetterOrDigit() }
        return alnumCount >= 12
    }

    private fun normalizeParagraphs(text: String): String {
        return text
            .replace("\r\n", "\n")
            .replace(Regex("[ \\t]{2,}"), " ")
            .replace(Regex("\\n{3,}"), "\n\n")
            .trim()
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

    private fun resolveFileSize(context: Context, uri: Uri): Long? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else null
                    } else null
                }
        }.getOrNull()
    }

    private fun readBoundedBytes(input: InputStream, limit: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > limit) {
                throw SizeLimitExceededException("File exceeds the ${formatMb(limit)} maximum size limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun formatMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }

    private enum class DetectedFileType {
        PDF, DOCX, IMAGE, TXT, UNSUPPORTED
    }

    private class SizeLimitExceededException(message: String) : Exception(message)

    companion object {
        private const val TAG = "DocumentTextExtractor"
        const val DEFAULT_MAX_FILE_BYTES: Long = 15L * 1024L * 1024L
        private val pdfBoxInitialized = AtomicBoolean(false)

        fun ensurePdfBoxInitialized(context: Context) {
            if (pdfBoxInitialized.compareAndSet(false, true)) {
                runCatching {
                    PDFBoxResourceLoader.init(context.applicationContext)
                }.onFailure {
                    Log.w(TAG, "PDFBoxResourceLoader.init skipped/failed", it)
                }
            }
        }
    }
}
