package com.example.domain.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.RiskLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2)

    suspend fun writeReportToUri(
        context: Context,
        analysis: DocumentAnalysis,
        destinationUri: Uri
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(destinationUri)?.use { stream ->
                renderPdf(analysis, stream)
            } ?: error("Unable to open destination file for PDF report.")
        }
    }

    suspend fun createShareableReportUri(
        context: Context,
        analysis: DocumentAnalysis
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeName = analysis.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val file = File(dir, "LexGuard_Report_${safeName}_${analysis.id}.pdf")
            FileOutputStream(file).use { stream ->
                renderPdf(analysis, stream)
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
        }
    }

    private fun renderPdf(analysis: DocumentAnalysis, outputStream: OutputStream) {
        val pdf = PdfDocument()
        try {
            var pageNumber = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            var canvas = page.canvas
            var y = drawHeader(canvas, analysis, isFirstPage = true)

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F274A")
                textSize = 14f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 10.5f
            }
            val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 9.5f
            }
            val dividerPaint = Paint().apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 1f
            }

            fun ensureSpace(neededHeight: Float) {
                if (y + neededHeight > PAGE_HEIGHT - 44f) {
                    drawFooter(canvas, pageNumber)
                    pdf.finishPage(page)
                    pageNumber++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
                    canvas = page.canvas
                    y = drawHeader(canvas, analysis, isFirstPage = false)
                }
            }

            fun drawWrappedText(text: String, paint: TextPaint, xOffset: Float = 0f, width: Float = CONTENT_WIDTH): Float {
                val layout = StaticLayout.Builder.obtain(
                    text, 0, text.length, paint, width.toInt()
                )
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2f, 1.12f)
                    .build()
                ensureSpace(layout.height.toFloat() + 6f)
                canvas.save()
                canvas.translate(MARGIN + xOffset, y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + 6f
                return layout.height.toFloat()
            }

            // Metadata card
            val dateStr = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(analysis.createdAt))
            val metaText = "Document: ${analysis.fileName} (${analysis.fileType}, ${analysis.pageCount} pages)  •  Analyzed: $dateStr\n" +
                "Language: ${analysis.language.englishName} (${analysis.language.nativeLabel})  •  Overall Risk: ${analysis.overallRiskLevel.name} (${analysis.riskScore}/100)\n" +
                "PII Masked: ${analysis.totalPiiMasked} total (Aadhaar: ${analysis.aadhaarCount}, PAN: ${analysis.panCount}, Phone: ${analysis.phoneCount}, Email: ${analysis.emailCount})"
            drawWrappedText(metaText, mutedPaint)

            if (analysis.isSampleAi) {
                val noticePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#4328B8")
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.ITALIC)
                }
                drawWrappedText("Note: ${analysis.aiSourceLabel}", noticePaint)
            }

            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, dividerPaint)
            y += 14f

            // Executive Summary
            ensureSpace(40f)
            canvas.drawText("Executive Summary", MARGIN, y, titlePaint)
            y += 18f
            drawWrappedText(analysis.summary, bodyPaint)
            y += 8f

            // Flagged Risk Clauses
            ensureSpace(40f)
            canvas.drawText("Flagged Risk Clauses (${analysis.clauses.size})", MARGIN, y, titlePaint)
            y += 18f

            if (analysis.clauses.isEmpty()) {
                drawWrappedText("No high or medium risk clauses flagged.", mutedPaint)
            } else {
                analysis.clauses.forEachIndexed { index, clause ->
                    ensureSpace(88f)
                    val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = when (clause.riskLevel) {
                            RiskLevel.HIGH -> Color.parseColor("#DC2626")
                            RiskLevel.MEDIUM -> Color.parseColor("#D97706")
                            RiskLevel.LOW -> Color.parseColor("#059669")
                        }
                        textSize = 11f
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    canvas.drawText(
                        "${index + 1}. [${clause.riskLevel.name}] ${clause.clauseTitle} (${clause.category})",
                        MARGIN,
                        y,
                        badgePaint
                    )
                    y += 15f
                    drawWrappedText("Excerpt: \"${clause.clauseExcerpt}\"", mutedPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f)
                    drawWrappedText("Risk Assessment: ${clause.explanation}", bodyPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f)
                    drawWrappedText("Mitigation: ${clause.recommendation}", bodyPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f)
                    y += 6f
                }
            }

            // Contradictions
            ensureSpace(40f)
            canvas.drawText("Contradictions Detected (${analysis.contradictions.size})", MARGIN, y, titlePaint)
            y += 18f

            if (analysis.contradictions.isEmpty()) {
                drawWrappedText("No contradictory clauses detected.", mutedPaint)
            } else {
                analysis.contradictions.forEachIndexed { idx, conflict ->
                    ensureSpace(75f)
                    drawWrappedText(
                        "${idx + 1}. [${conflict.severity.name}] ${conflict.description}\n• Provision A: ${conflict.clauseA}\n• Provision B: ${conflict.clauseB}",
                        bodyPaint,
                        xOffset = 8f,
                        width = CONTENT_WIDTH - 8f
                    )
                    y += 4f
                }
            }

            // Q&A Transcript if present
            if (analysis.qaMessages.isNotEmpty()) {
                ensureSpace(40f)
                canvas.drawText("Document Q&A Transcript", MARGIN, y, titlePaint)
                y += 18f
                analysis.qaMessages.forEach { msg ->
                    val prefix = if (msg.isUserMessage) "Q: " else "A: "
                    drawWrappedText("$prefix${msg.text}", bodyPaint, xOffset = 8f, width = CONTENT_WIDTH - 8f)
                }
            }

            drawFooter(canvas, pageNumber)
            pdf.finishPage(page)
            pdf.writeTo(outputStream)
        } finally {
            pdf.close()
        }
    }

    private fun drawHeader(canvas: Canvas, analysis: DocumentAnalysis, isFirstPage: Boolean): Float {
        val headerHeight = if (isFirstPage) 72f else 48f
        val bgPaint = Paint().apply { color = Color.parseColor("#0F274A") }
        val accentPaint = Paint().apply { color = Color.parseColor("#6D4AFF") }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), headerHeight, bgPaint)
        canvas.drawRect(0f, headerHeight - 3f, PAGE_WIDTH.toFloat(), headerHeight, accentPaint)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (isFirstPage) 18f else 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 10f
        }

        if (isFirstPage) {
            canvas.drawText("LexGuard — Legal Document Risk Analysis Report", MARGIN, 34f, brandPaint)
            canvas.drawText("Confidential Automated Risk & PII Redaction Audit", MARGIN, 52f, subPaint)
        } else {
            canvas.drawText("LexGuard Report • ${analysis.fileName}", MARGIN, 30f, brandPaint)
        }
        return headerHeight + 22f
    }

    private fun drawFooter(canvas: Canvas, pageNumber: Int) {
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 9f
        }
        canvas.drawText("Generated by LexGuard AI Legal Risk Suite", MARGIN, PAGE_HEIGHT - 20f, footerPaint)
        canvas.drawText("Page $pageNumber", PAGE_WIDTH - MARGIN - 40f, PAGE_HEIGHT - 20f, footerPaint)
    }
}
