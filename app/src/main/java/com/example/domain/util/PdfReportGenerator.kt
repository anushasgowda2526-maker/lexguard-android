package com.example.domain.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.domain.i18n.AppStrings
import com.example.domain.i18n.LocalizedStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.RiskLevel
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class VerifiedPdfReport(
    val bytes: ByteArray,
    val pageCount: Int,
    val sizeBytes: Long,
    val language: AppLanguage,
    val fileName: String,
    val verificationSummary: String
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VerifiedPdfReport) return false
        return bytes.contentEquals(other.bytes) &&
            pageCount == other.pageCount &&
            sizeBytes == other.sizeBytes &&
            language == other.language &&
            fileName == other.fileName &&
            verificationSummary == other.verificationSummary
    }

    override fun hashCode(): Int {
        var result = bytes.contentHashCode()
        result = 31 * result + pageCount
        result = 31 * result + sizeBytes.hashCode()
        result = 31 * result + language.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + verificationSummary.hashCode()
        return result
    }
}

object PdfReportGenerator {

    const val A4_WIDTH_PT = 595
    const val A4_HEIGHT_PT = 842
    private const val MARGIN = 40f
    private const val CONTENT_WIDTH = A4_WIDTH_PT - (MARGIN * 2)
    private const val CONTENT_BOTTOM = A4_HEIGHT_PT - 48f

    suspend fun generateAndVerifyReport(
        context: Context,
        analysis: DocumentAnalysis,
        language: AppLanguage = analysis.language,
        includeRecommendations: Boolean = true,
        includePiiAudit: Boolean = true
    ): Result<VerifiedPdfReport> = withContext(Dispatchers.IO) {
        runCatching {
            val report = MultilingualReportTranslator.translate(analysis, language)
            validateTranslatedReportCompleteness(report)

            val strings = LocalizedStrings.get(language)
            val (pdfBytes, renderedPages) = try {
                renderVectorPdfDocument(
                    context = context,
                    report = report,
                    strings = strings,
                    includeRecommendations = includeRecommendations,
                    includePiiAudit = includePiiAudit
                )
            } catch (nativeUnavailable: IllegalStateException) {
                // In JVM host environments where SkPDF native handle is closed/unlinked,
                // render the exact same Canvas + StaticLayout pages to an A4 PDFBox document.
                if (nativeUnavailable.message?.contains("closed", ignoreCase = true) == true) {
                    renderRasterizedA4PdfBox(
                        context = context,
                        report = report,
                        strings = strings,
                        includeRecommendations = includeRecommendations,
                        includePiiAudit = includePiiAudit
                    )
                } else {
                    throw nativeUnavailable
                }
            }

            verifyPdfBytes(
                context = context,
                bytes = pdfBytes,
                expectedPageCount = renderedPages,
                report = report
            )
        }
    }

    suspend fun writeVerifiedBytesToUri(
        context: Context,
        verified: VerifiedPdfReport,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(verified.bytes.isNotEmpty() && verified.pageCount >= 1) {
                "Verified PDF payload is empty."
            }
            context.contentResolver.openOutputStream(destinationUri)?.use { stream ->
                stream.write(verified.bytes)
                stream.flush()
            } ?: error("Unable to open destination file for PDF report.")
        }
    }

    suspend fun createShareableVerifiedUri(
        context: Context,
        verified: VerifiedPdfReport
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            require(verified.bytes.isNotEmpty() && verified.pageCount >= 1) {
                "Verified PDF payload is empty."
            }
            val dir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeName = verified.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(dir, safeName)
            FileOutputStream(file).use { stream ->
                stream.write(verified.bytes)
                stream.flush()
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }
    }

    suspend fun writeReportToUri(
        context: Context,
        analysis: DocumentAnalysis,
        destinationUri: Uri,
        language: AppLanguage = analysis.language,
        includeRecommendations: Boolean = true,
        includePiiAudit: Boolean = true
    ): Result<VerifiedPdfReport> {
        val verified = generateAndVerifyReport(
            context = context,
            analysis = analysis,
            language = language,
            includeRecommendations = includeRecommendations,
            includePiiAudit = includePiiAudit
        ).getOrElse { return Result.failure(it) }
        return writeVerifiedBytesToUri(context, verified, destinationUri).map { verified }
    }

    suspend fun createShareableReportUri(
        context: Context,
        analysis: DocumentAnalysis,
        language: AppLanguage = analysis.language,
        includeRecommendations: Boolean = true,
        includePiiAudit: Boolean = true
    ): Result<Uri> {
        val verified = generateAndVerifyReport(
            context = context,
            analysis = analysis,
            language = language,
            includeRecommendations = includeRecommendations,
            includePiiAudit = includePiiAudit
        ).getOrElse { return Result.failure(it) }
        return createShareableVerifiedUri(context, verified)
    }

    internal fun validateTranslatedReportCompleteness(report: TranslatedAnalysisReport) {
        require(report.fileName.isNotBlank()) { "Document name missing from report." }
        require(report.localizedSummary.isNotBlank()) { "Document summary missing from report." }
        require(report.localizedScoreExplanation.isNotBlank()) { "Risk score explanation missing from report." }
        require(!report.localizedSummary.contains('\uFFFD')) { "Invalid replacement glyph detected in summary." }
        require(!report.localizedScoreExplanation.contains('\uFFFD')) { "Invalid replacement glyph detected in score explanation." }
        report.findings.forEach { finding ->
            require(finding.localizedTitle.isNotBlank() && finding.localizedExplanation.isNotBlank()) {
                "Incomplete translated finding in report."
            }
            require(!finding.localizedTitle.contains('\uFFFD') && !finding.localizedExplanation.contains('\uFFFD')) {
                "Invalid replacement glyph detected in translated finding."
            }
        }
        report.missingClauses.forEach { missing ->
            require(missing.localizedTitle.isNotBlank() && missing.localizedWhyItMatters.isNotBlank()) {
                "Incomplete translated missing clause in report."
            }
        }
    }

    internal fun verifyPdfBytes(
        context: Context,
        bytes: ByteArray,
        expectedPageCount: Int,
        report: TranslatedAnalysisReport
    ): VerifiedPdfReport {
        require(bytes.size > 200) { "Generated PDF is unexpectedly small or empty (${bytes.size} bytes)." }
        val header = bytes.copyOfRange(0, minOf(bytes.size, 8)).toString(Charsets.ISO_8859_1)
        require(header.startsWith("%PDF-")) { "Generated file does not have a valid %PDF header." }

        val tailStart = (bytes.size - 128).coerceAtLeast(0)
        val tail = bytes.copyOfRange(tailStart, bytes.size).toString(Charsets.ISO_8859_1)
        require(tail.contains("%%EOF")) { "Generated PDF is truncated and missing %%EOF marker." }

        DocumentTextExtractor.ensurePdfBoxInitialized(context)
        PDDocument.load(ByteArrayInputStream(bytes)).use { pdDoc ->
            val parsedPages = pdDoc.numberOfPages
            require(parsedPages >= 1) { "Verified PDF contains 0 pages." }
            require(parsedPages == expectedPageCount) {
                "Verified PDF page count ($parsedPages) does not match rendered pages ($expectedPageCount)."
            }
            for (i in 0 until parsedPages) {
                val page = pdDoc.getPage(i)
                val box = page.mediaBox
                require(box != null && box.width in 590f..600f && box.height in 837f..847f) {
                    "Page ${i + 1} does not conform to A4 dimensions (actual: ${box?.width}x${box?.height})."
                }
                val contentLength = page.contents.use { it.readBytes().size }
                require(contentLength > 0) {
                    "Page ${i + 1} has empty PDF content stream."
                }
            }
        }

        val baseName = report.fileName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val langTag = report.reportLanguage.code.uppercase(Locale.US)
        val downloadFileName = "${baseName}_LexGuard_Report_${langTag}.pdf"
        return VerifiedPdfReport(
            bytes = bytes,
            pageCount = expectedPageCount,
            sizeBytes = bytes.size.toLong(),
            language = report.reportLanguage,
            fileName = downloadFileName,
            verificationSummary = "A4 PDF verified ($expectedPageCount pages, ${bytes.size / 1024} KB, ${report.reportLanguage.englishName})"
        )
    }

    private fun renderVectorPdfDocument(
        context: Context,
        report: TranslatedAnalysisReport,
        strings: AppStrings,
        includeRecommendations: Boolean,
        includePiiAudit: Boolean
    ): Pair<ByteArray, Int> {
        val pdf = PdfDocument()
        val baos = ByteArrayOutputStream()
        try {
            var currentPage: PdfDocument.Page? = null
            val totalPages = renderReportPages(
                context = context,
                report = report,
                strings = strings,
                includeRecommendations = includeRecommendations,
                includePiiAudit = includePiiAudit,
                onStartPage = { pageNumber ->
                    val p = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, pageNumber).create())
                    currentPage = p
                    p.canvas
                },
                onFinishPage = {
                    currentPage?.let { pdf.finishPage(it) }
                    currentPage = null
                }
            )
            pdf.writeTo(baos)
            return baos.toByteArray() to totalPages
        } finally {
            pdf.close()
        }
    }

    private fun renderRasterizedA4PdfBox(
        context: Context,
        report: TranslatedAnalysisReport,
        strings: AppStrings,
        includeRecommendations: Boolean,
        includePiiAudit: Boolean
    ): Pair<ByteArray, Int> {
        DocumentTextExtractor.ensurePdfBoxInitialized(context)
        val pdDoc = PDDocument()
        val baos = ByteArrayOutputStream()
        val scale = 2
        try {
            var currentBitmap: Bitmap? = null
            val totalPages = renderReportPages(
                context = context,
                report = report,
                strings = strings,
                includeRecommendations = includeRecommendations,
                includePiiAudit = includePiiAudit,
                onStartPage = {
                    val bmp = Bitmap.createBitmap(
                        A4_WIDTH_PT * scale,
                        A4_HEIGHT_PT * scale,
                        Bitmap.Config.ARGB_8888
                    )
                    currentBitmap = bmp
                    Canvas(bmp).apply {
                        drawColor(Color.WHITE)
                        scale(scale.toFloat(), scale.toFloat())
                    }
                },
                onFinishPage = {
                    val bmp = currentBitmap
                    if (bmp != null) {
                        val pdPage = PDPage(PDRectangle.A4)
                        pdDoc.addPage(pdPage)
                        val xImage = LosslessFactory.createFromImage(pdDoc, bmp)
                        PDPageContentStream(pdDoc, pdPage).use { cs ->
                            cs.drawImage(xImage, 0f, 0f, A4_WIDTH_PT.toFloat(), A4_HEIGHT_PT.toFloat())
                        }
                        bmp.recycle()
                        currentBitmap = null
                    }
                }
            )
            pdDoc.save(baos)
            return baos.toByteArray() to totalPages
        } finally {
            pdDoc.close()
        }
    }

    private fun renderReportPages(
        context: Context,
        report: TranslatedAnalysisReport,
        strings: AppStrings,
        includeRecommendations: Boolean,
        includePiiAudit: Boolean,
        onStartPage: (pageNumber: Int) -> Canvas,
        onFinishPage: () -> Unit
    ): Int {
        val regularTypeface = UnicodeFontProvider.getReportTypeface(context, report.reportLanguage, bold = false)
        val boldTypeface = UnicodeFontProvider.getReportTypeface(context, report.reportLanguage, bold = true)
        val italicTypeface = UnicodeFontProvider.getReportTypeface(context, report.reportLanguage, italic = true)

        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F274A")
            textSize = 13f
            typeface = boldTypeface
        }
        val subHeadingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 10.8f
            typeface = boldTypeface
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 10f
            typeface = regularTypeface
        }
        val boldBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 10f
            typeface = boldTypeface
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 9.2f
            typeface = regularTypeface
        }
        val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9.3f
            typeface = italicTypeface
        }
        val scoreNumberPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F274A")
            textSize = 20f
            typeface = boldTypeface
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }
        val footerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8.5f
            typeface = regularTypeface
        }
        val boxFillPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val boxBorderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val accentBarPaint = Paint().apply {
            color = Color.parseColor("#5B4CD4")
            style = Paint.Style.FILL
        }

        var pageNumber = 1
        var canvas = onStartPage(pageNumber)
        canvas.drawColor(Color.WHITE)
        var y = drawHeader(
            canvas = canvas,
            report = report,
            strings = strings,
            boldTypeface = boldTypeface,
            regularTypeface = regularTypeface,
            isFirstPage = true
        )

        fun finishCurrentAndStartNextPage() {
            drawFooter(canvas, strings, pageNumber, footerTextPaint, dividerPaint)
            onFinishPage()
            pageNumber++
            canvas = onStartPage(pageNumber)
            canvas.drawColor(Color.WHITE)
            y = drawHeader(
                canvas = canvas,
                report = report,
                strings = strings,
                boldTypeface = boldTypeface,
                regularTypeface = regularTypeface,
                isFirstPage = false
            )
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > CONTENT_BOTTOM) {
                finishCurrentAndStartNextPage()
            }
        }

        fun drawWrappedText(
            text: String,
            paint: TextPaint,
            xOffset: Float = 0f,
            width: Float = CONTENT_WIDTH,
            paragraphSpacing: Float = 5f
        ) {
            if (text.isBlank()) return
            val layoutWidth = width.toInt().coerceAtLeast(40)
            val layout = buildStaticLayout(text, paint, layoutWidth)
            var lineIndex = 0
            while (lineIndex < layout.lineCount) {
                val firstLineTop = layout.getLineTop(lineIndex).toFloat()
                val firstLineHeight = (layout.getLineBottom(lineIndex) - firstLineTop)
                if (y + firstLineHeight > CONTENT_BOTTOM) {
                    finishCurrentAndStartNextPage()
                }
                var endLineIndex = lineIndex
                while (endLineIndex + 1 < layout.lineCount) {
                    val nextBottom = layout.getLineBottom(endLineIndex + 1).toFloat()
                    val chunkHeight = nextBottom - firstLineTop
                    if (y + chunkHeight <= CONTENT_BOTTOM) {
                        endLineIndex++
                    } else {
                        break
                    }
                }
                val chunkBottom = layout.getLineBottom(endLineIndex).toFloat()
                val chunkHeight = (chunkBottom - firstLineTop).coerceAtLeast(1f)
                canvas.save()
                canvas.clipRect(MARGIN + xOffset, y, MARGIN + xOffset + layoutWidth, y + chunkHeight)
                canvas.translate(MARGIN + xOffset, y - firstLineTop)
                layout.draw(canvas)
                canvas.restore()
                y += chunkHeight
                lineIndex = endLineIndex + 1
            }
            y += paragraphSpacing
        }

        fun drawQuoteBox(
            label: String,
            quoteText: String,
            borderColorHex: String = "#CBD5E1",
            bgColorHex: String = "#F8FAFC"
        ) {
            val innerWidth = (CONTENT_WIDTH - 24f).toInt().coerceAtLeast(40)
            val combined = "$label: \"$quoteText\""
            val layout = buildStaticLayout(combined, quotePaint, innerWidth)
            val neededHeight = layout.height + 16f
            val maxSinglePageHeight = CONTENT_BOTTOM - 96f
            if (neededHeight <= maxSinglePageHeight) {
                ensureSpace(neededHeight + 4f)
                val rect = RectF(MARGIN + 8f, y, A4_WIDTH_PT - MARGIN, y + neededHeight)
                val fill = Paint().apply {
                    color = Color.parseColor(bgColorHex)
                    style = Paint.Style.FILL
                }
                val stroke = Paint().apply {
                    color = Color.parseColor(borderColorHex)
                    style = Paint.Style.STROKE
                    strokeWidth = 0.8f
                }
                canvas.drawRoundRect(rect, 6f, 6f, fill)
                canvas.drawRoundRect(rect, 6f, 6f, stroke)
                canvas.save()
                canvas.translate(MARGIN + 16f, y + 8f)
                layout.draw(canvas)
                canvas.restore()
                y += neededHeight + 6f
            } else {
                drawWrappedText(combined, quotePaint, xOffset = 12f, width = CONTENT_WIDTH - 16f, paragraphSpacing = 6f)
            }
        }

        fun drawSectionHeading(title: String) {
            ensureSpace(46f)
            y += 4f
            val titleLayout = buildStaticLayout(title, sectionPaint, (CONTENT_WIDTH - 12f).toInt())
            val barHeight = titleLayout.height.toFloat().coerceAtLeast(16f)
            canvas.drawRect(MARGIN, y + 1f, MARGIN + 3.5f, y + barHeight - 1f, accentBarPaint)
            canvas.save()
            canvas.translate(MARGIN + 10f, y)
            titleLayout.draw(canvas)
            canvas.restore()
            y += barHeight + 6f
        }

        fun drawRiskPillLine(level: RiskLevel, prefixLabel: String, titleText: String) {
            val (fgHex, bgHex) = riskColorsHex(level)
            val pillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(fgHex)
                textSize = 9.5f
                typeface = boldTypeface
            }
            val titleLayout = buildStaticLayout(titleText, subHeadingPaint, CONTENT_WIDTH.toInt())
            val pillLayout = buildStaticLayout(prefixLabel, pillPaint, (CONTENT_WIDTH - 24f).toInt())
            ensureSpace(pillLayout.height + titleLayout.height + 24f)

            val pillWidth = CONTENT_WIDTH.coerceAtMost(measureMaxLineWidth(pillLayout) + 16f)
            val pillHeight = pillLayout.height + 8f
            val pillRect = RectF(MARGIN, y, MARGIN + pillWidth, y + pillHeight)
            val pillBg = Paint().apply {
                color = Color.parseColor(bgHex)
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(pillRect, 5f, 5f, pillBg)
            canvas.save()
            canvas.translate(MARGIN + 8f, y + 4f)
            pillLayout.draw(canvas)
            canvas.restore()
            y += pillHeight + 4f

            drawWrappedText(titleText, subHeadingPaint, xOffset = 0f, width = CONTENT_WIDTH, paragraphSpacing = 3f)
        }

        // SECTION 2: Document Details & Report Metadata
        val dateFormatter = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
        val generatedDateStr = dateFormatter.format(Date())
        val analyzedDateStr = dateFormatter.format(Date(report.analyzedAtMillis))
        val metaLines = buildString {
            appendLine("${strings.pdfDocumentNameLabel}: ${report.fileName} (${report.fileType} • ${report.pageCount} ${strings.pdfPagesUnit})")
            appendLine("${strings.pdfReportDateLabel}: $generatedDateStr  •  ${strings.pdfAnalyzedDateLabel}: $analyzedDateStr")
            appendLine("${strings.pdfLanguageLabel}: ${report.reportLanguage.englishName} (${report.reportLanguage.nativeLabel})  •  ${strings.analysisModeLabel}: ${report.localizedEngineLabel}")
            if (includePiiAudit) {
                append("${strings.piiAuditTitle}: ${report.piiTotalMasked} (${strings.aadhaarLabel}: ${report.aadhaarCount}, ${strings.panLabel}: ${report.panCount}, ${strings.phoneLabel}: ${report.phoneCount}, ${strings.emailShortLabel}: ${report.emailCount})")
            }
        }.trim()
        val metaLayout = buildStaticLayout(metaLines, mutedPaint, (CONTENT_WIDTH - 20f).toInt())
        val metaBoxHeight = metaLayout.height + 16f
        ensureSpace(metaBoxHeight + 12f)
        val metaRect = RectF(MARGIN, y, A4_WIDTH_PT - MARGIN, y + metaBoxHeight)
        canvas.drawRoundRect(metaRect, 8f, 8f, boxFillPaint)
        canvas.drawRoundRect(metaRect, 8f, 8f, boxBorderPaint)
        canvas.save()
        canvas.translate(MARGIN + 10f, y + 8f)
        metaLayout.draw(canvas)
        canvas.restore()
        y += metaBoxHeight + 12f

        // SECTION 3: Overall Risk Score & Risk Level
        drawSectionHeading(strings.overallRiskScoreLabel)
        val (overallFg, overallBg) = riskColorsHex(report.overallRiskLevel)
        val scoreValText = if (report.riskScore < 0) report.localizedRiskLevelLabel else "${report.riskScore} / 100"
        val scoreHeader = "$scoreValText   •   ${report.localizedRiskLevelLabel}   •   ${report.localizedDocumentCategory}"
        val scoreHeaderPaint = TextPaint(scoreNumberPaint).apply {
            textSize = 13.5f
            color = Color.parseColor(overallFg)
        }
        val scoreLayout = buildStaticLayout(scoreHeader, scoreHeaderPaint, (CONTENT_WIDTH - 20f).toInt())
        val expLayout = buildStaticLayout(report.localizedScoreExplanation, bodyPaint, (CONTENT_WIDTH - 20f).toInt())
        val scoreBoxHeight = scoreLayout.height + expLayout.height + 22f
        ensureSpace(scoreBoxHeight + 10f)
        val scoreBgPaint = Paint().apply {
            color = Color.parseColor(overallBg)
            style = Paint.Style.FILL
        }
        val scoreRect = RectF(MARGIN, y, A4_WIDTH_PT - MARGIN, y + scoreBoxHeight)
        canvas.drawRoundRect(scoreRect, 8f, 8f, scoreBgPaint)
        canvas.drawRoundRect(scoreRect, 8f, 8f, boxBorderPaint)
        canvas.save()
        canvas.translate(MARGIN + 10f, y + 8f)
        scoreLayout.draw(canvas)
        canvas.translate(0f, scoreLayout.height + 6f)
        expLayout.draw(canvas)
        canvas.restore()
        y += scoreBoxHeight + 12f

        // SECTION 4: Important Risk Findings
        drawSectionHeading("${strings.importantFindingsTitle} (${report.findings.size})")
        if (report.findings.isEmpty()) {
            drawWrappedText(strings.noRiskyFindingsDesc, mutedPaint, paragraphSpacing = 8f)
        } else {
            report.findings.forEachIndexed { index, finding ->
                val locParts = listOfNotNull(
                    finding.sourceClause.pageNumber?.let { "${strings.pdfPageWord} $it" },
                    finding.sourceClause.sectionRef
                )
                val locSuffix = if (locParts.isNotEmpty()) "  •  ${locParts.joinToString(", ")}" else ""
                val pillText = "● ${finding.localizedRiskLabel}  •  ${finding.confidencePercent}% ${strings.pdfConfidenceShort}  •  ${finding.localizedCategory}$locSuffix"
                drawRiskPillLine(
                    level = finding.sourceClause.riskLevel,
                    prefixLabel = pillText,
                    titleText = "${index + 1}. ${finding.localizedTitle}"
                )
                drawQuoteBox(strings.originalClauseLabel, finding.originalExcerpt)
                drawWrappedText("${strings.simpleMeaningLabel}: ${finding.simpleMeaning}", bodyPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f, paragraphSpacing = 3f)
                drawWrappedText("${strings.whyRiskyLabel}: ${finding.localizedExplanation} ${finding.whyItMatters}", bodyPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f, paragraphSpacing = 3f)
                if (includeRecommendations) {
                    drawWrappedText("${strings.suggestedActionLabel}: ${finding.localizedRecommendation}", boldBodyPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f, paragraphSpacing = 3f)
                    drawWrappedText("${strings.saferWordingLabel}: \"${finding.alternativeWording}\"", mutedPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f, paragraphSpacing = 6f)
                } else {
                    y += 4f
                }
                ensureSpace(8f)
                canvas.drawLine(MARGIN, y, A4_WIDTH_PT - MARGIN, y, dividerPaint)
                y += 8f
            }
        }

        // SECTION 5: Missing Clauses
        drawSectionHeading("${strings.missingClausesTitle} (${report.missingClauses.size})")
        if (report.missingClauses.isEmpty()) {
            drawWrappedText(strings.essentialClausesCoveredDesc, mutedPaint, paragraphSpacing = 8f)
        } else {
            report.missingClauses.forEachIndexed { idx, missing ->
                drawRiskPillLine(
                    level = missing.source.importance,
                    prefixLabel = "● ${missing.localizedImportanceLabel}  •  ${missing.localizedCategory}",
                    titleText = "${idx + 1}. ${missing.localizedTitle}"
                )
                drawWrappedText("• ${missing.localizedProblem} ${missing.localizedWhyItMatters}", bodyPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f, paragraphSpacing = 3f)
                if (includeRecommendations) {
                    drawWrappedText("• ${strings.suggestedActionLabel}: ${missing.localizedAction}", boldBodyPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f, paragraphSpacing = 2f)
                    drawWrappedText("${strings.saferWordingLabel}: \"${missing.suggestedWording}\"", mutedPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f, paragraphSpacing = 6f)
                } else {
                    y += 4f
                }
            }
        }

        // SECTION 6: Important Contradictions (if detected)
        if (report.contradictions.isNotEmpty()) {
            drawSectionHeading("${strings.contradictionsFoundTitle} (${report.contradictions.size})")
            report.contradictions.forEachIndexed { idx, conflict ->
                drawRiskPillLine(
                    level = conflict.source.severity,
                    prefixLabel = "● ${conflict.localizedSeverityLabel}",
                    titleText = "${idx + 1}. ${conflict.localizedDescription}"
                )
                drawQuoteBox(strings.clauseALabel, conflict.originalClauseA)
                drawQuoteBox(strings.clauseBLabel, conflict.originalClauseB, borderColorHex = "#FCA5A5", bgColorHex = "#FEF2F2")
            }
        } else {
            drawSectionHeading("${strings.contradictionsFoundTitle} (0)")
            drawWrappedText("${strings.noContradictionsTitle} — ${strings.noContradictionsDesc}", mutedPaint, paragraphSpacing = 8f)
        }

        // SECTION 7: Practical Recommendations
        drawSectionHeading(strings.practicalRecommendationsTitle)
        report.practicalRecommendations.forEach { rec ->
            drawWrappedText("• $rec", bodyPaint, xOffset = 6f, width = CONTENT_WIDTH - 6f, paragraphSpacing = 4f)
        }
        y += 4f

        // SECTION 8: Document Summary
        drawSectionHeading(strings.documentSummaryTitle)
        drawWrappedText(report.localizedSummary, bodyPaint, xOffset = 0f, width = CONTENT_WIDTH, paragraphSpacing = 8f)

        // Final footer
        drawFooter(canvas, strings, pageNumber, footerTextPaint, dividerPaint)
        onFinishPage()
        return pageNumber
    }

    private fun drawHeader(
        canvas: Canvas,
        report: TranslatedAnalysisReport,
        strings: AppStrings,
        boldTypeface: android.graphics.Typeface,
        regularTypeface: android.graphics.Typeface,
        isFirstPage: Boolean
    ): Float {
        val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (isFirstPage) 15f else 11.5f
            typeface = boldTypeface
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 9.2f
            typeface = regularTypeface
        }

        val titleText = if (isFirstPage) {
            strings.pdfReportBannerTitle
        } else {
            "${strings.appName} • ${report.fileName}"
        }
        val titleLayout = buildStaticLayout(titleText, brandPaint, CONTENT_WIDTH.toInt())
        val subLayout = if (isFirstPage) {
            buildStaticLayout(strings.pdfDisclaimer, subPaint, CONTENT_WIDTH.toInt())
        } else {
            null
        }
        val headerHeight = if (isFirstPage) {
            (18f + titleLayout.height + 4f + (subLayout?.height ?: 0) + 14f).coerceAtLeast(74f)
        } else {
            (14f + titleLayout.height + 12f).coerceAtLeast(44f)
        }

        val bgPaint = Paint().apply { color = Color.parseColor("#0F274A") }
        val accentPaint = Paint().apply { color = Color.parseColor("#1D4ED8") }
        canvas.drawRect(0f, 0f, A4_WIDTH_PT.toFloat(), headerHeight, bgPaint)
        canvas.drawRect(0f, headerHeight - 3f, A4_WIDTH_PT.toFloat(), headerHeight, accentPaint)

        canvas.save()
        canvas.translate(MARGIN, if (isFirstPage) 16f else 12f)
        titleLayout.draw(canvas)
        if (subLayout != null) {
            canvas.translate(0f, titleLayout.height + 4f)
            subLayout.draw(canvas)
        }
        canvas.restore()

        return headerHeight + 16f
    }

    private fun drawFooter(
        canvas: Canvas,
        strings: AppStrings,
        pageNumber: Int,
        footerPaint: TextPaint,
        dividerPaint: Paint
    ) {
        val lineY = A4_HEIGHT_PT - 34f
        canvas.drawLine(MARGIN, lineY, A4_WIDTH_PT - MARGIN, lineY, dividerPaint)

        val pageLabel = "${strings.pdfPageWord} $pageNumber"
        val pageLabelWidth = footerPaint.measureText(pageLabel).coerceAtLeast(36f)
        val leftWidth = (CONTENT_WIDTH - pageLabelWidth - 12f).toInt().coerceAtLeast(100)

        val leftLayout = buildStaticLayout(strings.pdfFooterBrand, footerPaint, leftWidth)
        canvas.save()
        canvas.translate(MARGIN, A4_HEIGHT_PT - 26f)
        leftLayout.draw(canvas)
        canvas.restore()

        val pageLayout = buildStaticLayout(pageLabel, footerPaint, (pageLabelWidth + 6f).toInt())
        canvas.save()
        canvas.translate(A4_WIDTH_PT - MARGIN - pageLabelWidth, A4_HEIGHT_PT - 26f)
        pageLayout.draw(canvas)
        canvas.restore()
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(24))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.15f)
            .setIncludePad(false)
            .build()
    }

    private fun measureMaxLineWidth(layout: StaticLayout): Float {
        var max = 0f
        for (i in 0 until layout.lineCount) {
            max = maxOf(max, layout.getLineWidth(i))
        }
        return max
    }

    private fun riskColorsHex(level: RiskLevel): Pair<String, String> = when (level) {
        RiskLevel.HIGH -> "#B91C1C" to "#FEE2E2"
        RiskLevel.MEDIUM -> "#B45309" to "#FEF3C7"
        RiskLevel.LOW -> "#047857" to "#D1FAE5"
    }
}
