package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SessionPreferences
import com.example.domain.model.AppLanguage
import com.example.domain.model.ExtractionStatus
import com.example.domain.model.OcrResult
import com.example.domain.util.DocumentTextExtractor
import com.example.domain.util.HybridOcrEngine
import com.example.domain.util.MlKitOcrRunner
import com.example.domain.util.OcrEngine
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocumentExtractionTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        PDFBoxResourceLoader.init(context)
    }

    private class FakeOcrEngine(
        private val responses: MutableList<Result<OcrResult>> = mutableListOf()
    ) : OcrEngine {
        var invocationCount = 0
            private set
        val seenLanguages = mutableListOf<AppLanguage>()
        val seenDimensions = mutableListOf<Pair<Int, Int>>()

        override suspend fun recognizeText(bitmap: Bitmap, language: AppLanguage): Result<OcrResult> {
            invocationCount++
            seenLanguages += language
            seenDimensions += (bitmap.width to bitmap.height)
            return if (responses.isNotEmpty()) {
                responses.removeAt(0)
            } else {
                Result.success(
                    OcrResult(
                        text = "Scanned Clause: Either party may terminate upon 30 days written notice.",
                        averageConfidence = 0.91f,
                        blockCount = 1,
                        engineName = "Fake Test OCR"
                    )
                )
            }
        }
    }

    @Test
    fun `1_normalTextPdf extracts text accurately without invoking OCR`() = runTest {
        val pdfBytes = buildTextPdf(
            listOf(
                listOf(
                    "MASTER SERVICES AGREEMENT",
                    "Clause 1: Consultant shall indemnify Client against third party IP claims.",
                    "Clause 2: Governing law shall be the courts of Bengaluru, Karnataka."
                )
            )
        )
        val ocr = FakeOcrEngine()
        val extractor = DocumentTextExtractor(ocrEngine = ocr)

        val outcome = extractor.extractFromBytes(
            context = context,
            bytes = pdfBytes,
            fileName = "msa_digital.pdf",
            mimeType = "application/pdf",
            language = AppLanguage.EN
        )

        assertEquals(ExtractionStatus.COMPLETED, outcome.status)
        assertTrue(outcome.isUsableText)
        assertEquals("PDF", outcome.fileType)
        assertEquals(1, outcome.pageCount)
        assertFalse(outcome.ocrUsed)
        assertEquals(0, ocr.invocationCount)
        assertTrue(outcome.extractedText.contains("MASTER SERVICES AGREEMENT"))
        assertTrue(outcome.extractedText.contains("courts of Bengaluru"))
    }

    @Test
    fun `2_scannedImageOnlyPdf invokes OCR on rendered page bitmap and extracts text`() = runTest {
        val pdfBytes = buildImageOnlyPdf(pageCount = 1)
        val ocr = FakeOcrEngine(
            mutableListOf(
                Result.success(
                    OcrResult(
                        text = "Scanned Indemnity: Supplier assumes unlimited liability for breach.",
                        averageConfidence = 0.88f,
                        blockCount = 2,
                        engineName = "ML Kit Latin OCR"
                    )
                )
            )
        )
        val extractor = DocumentTextExtractor(ocrEngine = ocr)

        val outcome = extractor.extractFromBytes(
            context = context,
            bytes = pdfBytes,
            fileName = "scanned_contract.pdf",
            mimeType = "application/pdf"
        )

        assertEquals(ExtractionStatus.COMPLETED, outcome.status)
        assertTrue(outcome.isUsableText)
        assertEquals(1, outcome.pageCount)
        assertTrue(outcome.ocrUsed)
        assertEquals(1, ocr.invocationCount)
        assertTrue(ocr.seenDimensions.first().first > 100)
        assertTrue(outcome.extractedText.contains("unlimited liability"))
    }

    @Test
    fun `3_multiPagePdf preserves page order across digital and scanned pages`() = runTest {
        val pdfBytes = buildMixedMultiPagePdf()
        val ocr = FakeOcrEngine(
            mutableListOf(
                Result.success(
                    OcrResult(
                        text = "Page Two OCR Obligation: Late penalty fee of 5 percent applies.",
                        averageConfidence = 0.85f,
                        blockCount = 1,
                        engineName = "ML Kit Latin OCR"
                    )
                )
            )
        )
        val extractor = DocumentTextExtractor(ocrEngine = ocr)

        val outcome = extractor.extractFromBytes(
            context = context,
            bytes = pdfBytes,
            fileName = "multipage_mixed.pdf",
            mimeType = "application/pdf"
        )

        assertEquals(ExtractionStatus.COMPLETED, outcome.status)
        assertEquals(3, outcome.pageCount)
        assertTrue(outcome.ocrUsed)
        assertEquals(1, ocr.invocationCount)

        val idx1 = outcome.extractedText.indexOf("Page One Digital Preamble")
        val idx2 = outcome.extractedText.indexOf("Page Two OCR Obligation")
        val idx3 = outcome.extractedText.indexOf("Page Three Digital Governing Law")
        assertTrue("Expected Page 1 text present", idx1 >= 0)
        assertTrue("Expected Page 2 OCR text after Page 1", idx2 > idx1)
        assertTrue("Expected Page 3 digital text after Page 2", idx3 > idx2)
    }

    @Test
    fun `4_docxWithParagraphsHeadingsListsHeadersFooters extracts readable structured text`() = runTest {
        val headerXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:p><w:r><w:t>CONFIDENTIAL LEGAL DRAFT</w:t></w:r></w:p>
            </w:hdr>
        """.trimIndent()

        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>1. Scope of Services</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:t>Vendor shall deliver compliance software as agreed in Schedule A.</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr>
                  <w:r><w:t>Thirty days prior written notice required for termination.</w:t></w:r>
                </w:p>
              </w:body>
            </w:document>
        """.trimIndent()

        val footerXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:p><w:r><w:t>LexGuard Counsel Review Copy</w:t></w:r></w:p>
            </w:ftr>
        """.trimIndent()

        val docxBytes = buildDocxZip(
            mapOf(
                "word/header1.xml" to headerXml.toByteArray(),
                "word/document.xml" to documentXml.toByteArray(),
                "word/footer1.xml" to footerXml.toByteArray()
            )
        )
        val extractor = DocumentTextExtractor(ocrEngine = FakeOcrEngine())

        val outcome = extractor.extractFromBytes(
            context = context,
            bytes = docxBytes,
            fileName = "agreement.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )

        assertEquals(ExtractionStatus.COMPLETED, outcome.status)
        assertEquals("DOCX", outcome.fileType)
        assertTrue(outcome.extractedText.contains("CONFIDENTIAL LEGAL DRAFT"))
        assertTrue(outcome.extractedText.contains("1. Scope of Services"))
        assertTrue(outcome.extractedText.contains("Vendor shall deliver compliance software"))
        assertTrue(outcome.extractedText.contains("• Thirty days prior written notice"))
        assertTrue(outcome.extractedText.contains("LexGuard Counsel Review Copy"))
    }

    @Test
    fun `5_docxContainingTables extracts table rows and preserves cell boundaries`() = runTest {
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>Commercial Schedule</w:t></w:r></w:p>
                <w:tbl>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Milestone</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Liability Cap</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Phase 1 Delivery</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>INR 5,00,000</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent()

        val docxBytes = buildDocxZip(mapOf("word/document.xml" to documentXml.toByteArray()))
        val extractor = DocumentTextExtractor(ocrEngine = FakeOcrEngine())

        val outcome = extractor.extractFromBytes(
            context = context,
            bytes = docxBytes,
            fileName = "schedule.docx"
        )

        assertEquals(ExtractionStatus.COMPLETED, outcome.status)
        assertTrue(outcome.extractedText.contains("Milestone | Liability Cap"))
        assertTrue(outcome.extractedText.contains("Phase 1 Delivery | INR 5,00,000"))
    }

    @Test
    fun `6_docxWithEmbeddedImage invokes OCR on embedded media`() = runTest {
        val documentXml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p><w:r><w:t>Signed Addendum Attached Below.</w:t></w:r></w:p>
              </w:body>
            </w:document>
        """.trimIndent()
        val pngBytes = createTestBitmapPng()
        val docxBytes = buildDocxZip(
            mapOf(
                "word/document.xml" to documentXml.toByteArray(),
                "word/media/signature_scan.png" to pngBytes
            )
        )
        val ocr = FakeOcrEngine(
            mutableListOf(
                Result.success(
                    OcrResult(
                        text = "Addendum Clause: Auto-renewal disabled unless signed.",
                        averageConfidence = 0.90f,
                        blockCount = 1,
                        engineName = "Fake Test OCR"
                    )
                )
            )
        )
        val extractor = DocumentTextExtractor(ocrEngine = ocr)

        val outcome = extractor.extractFromBytes(
            context = context,
            bytes = docxBytes,
            fileName = "with_image.docx"
        )

        assertEquals(ExtractionStatus.COMPLETED, outcome.status)
        assertTrue(outcome.ocrUsed)
        assertEquals(1, ocr.invocationCount)
        assertTrue(outcome.extractedText.contains("Auto-renewal disabled"))
    }

    @Test
    fun `7_txtDocument extracts UTF8 contract text`() = runTest {
        val contractText = "NON-DISCLOSURE AGREEMENT\nConfidential information shall remain protected for five years."
        val extractor = DocumentTextExtractor(ocrEngine = FakeOcrEngine())

        val outcome = extractor.extractFromBytes(
            context = context,
            bytes = contractText.toByteArray(Charsets.UTF_8),
            fileName = "nda.txt",
            mimeType = "text/plain"
        )

        assertEquals(ExtractionStatus.COMPLETED, outcome.status)
        assertEquals("TXT", outcome.fileType)
        assertFalse(outcome.ocrUsed)
        assertEquals(contractText, outcome.extractedText)
    }

    @Test
    fun `8_imageWithText runs OCR for PNG and JPEG and captures low-confidence warnings`() = runTest {
        val pngBytes = createTestBitmapPng()
        val jpegBytes = createTestBitmapJpeg()
        val ocr = FakeOcrEngine(
            mutableListOf(
                Result.success(
                    OcrResult(
                        text = "Clause 7: Exclusive arbitration in Mumbai.",
                        averageConfidence = 0.92f,
                        blockCount = 1,
                        engineName = "ML Kit Latin OCR"
                    )
                ),
                Result.success(
                    OcrResult(
                        text = "Blurry clause text requiring review.",
                        averageConfidence = 0.52f,
                        blockCount = 1,
                        engineName = "ML Kit Latin OCR",
                        warning = "Low OCR confidence (52%). Please verify extracted text."
                    )
                )
            )
        )
        val extractor = DocumentTextExtractor(ocrEngine = ocr)

        val pngOutcome = extractor.extractFromBytes(context, pngBytes, "clause.png", "image/png")
        assertEquals(ExtractionStatus.COMPLETED, pngOutcome.status)
        assertEquals("IMAGE", pngOutcome.fileType)
        assertTrue(pngOutcome.ocrUsed)
        assertTrue(pngOutcome.extractedText.contains("Exclusive arbitration in Mumbai"))

        val jpgOutcome = extractor.extractFromBytes(context, jpegBytes, "blurry.jpg", "image/jpeg")
        assertEquals(ExtractionStatus.PARTIAL_SUCCESS, jpgOutcome.status)
        assertTrue(jpgOutcome.isUsableText)
        assertTrue(jpgOutcome.warnings.isNotEmpty())
        assertEquals(2, ocr.invocationCount)
    }

    @Test
    fun `9_emptyDocuments never report success`() = runTest {
        val ocrBlank = FakeOcrEngine(
            mutableListOf(
                Result.success(OcrResult(text = "   ", averageConfidence = null, blockCount = 0, engineName = "Fake OCR"))
            )
        )
        val extractor = DocumentTextExtractor(ocrEngine = ocrBlank)

        val zeroByteOutcome = extractor.extractFromBytes(context, ByteArray(0), "empty.pdf", "application/pdf")
        assertEquals(ExtractionStatus.EMPTY_DOCUMENT, zeroByteOutcome.status)
        assertFalse(zeroByteOutcome.isUsableText)

        val blankTxtOutcome = extractor.extractFromBytes(context, "   \n\t  ".toByteArray(), "blank.txt", "text/plain")
        assertEquals(ExtractionStatus.EMPTY_DOCUMENT, blankTxtOutcome.status)
        assertFalse(blankTxtOutcome.isUsableText)

        val blankPdfOutcome = extractor.extractFromBytes(context, buildImageOnlyPdf(1), "blank_scan.pdf", "application/pdf")
        assertEquals(ExtractionStatus.SCANNED_NO_TEXT, blankPdfOutcome.status)
        assertFalse(blankPdfOutcome.isUsableText)
        assertNotNull(blankPdfOutcome.errorMessage)

        val emptyDocxBytes = buildDocxZip(
            mapOf(
                "word/document.xml" to """<?xml version="1.0"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body/></w:document>""".toByteArray()
            )
        )
        val emptyDocxOutcome = extractor.extractFromBytes(context, emptyDocxBytes, "empty.docx")
        assertEquals(ExtractionStatus.EMPTY_DOCUMENT, emptyDocxOutcome.status)
        assertFalse(emptyDocxOutcome.isUsableText)
    }

    @Test
    fun `10_corruptedPdf returns CORRUPTED_FILE status`() = runTest {
        val extractor = DocumentTextExtractor(ocrEngine = FakeOcrEngine())
        val corruptBytes = "%PDF-1.7\nCORRUPT_BINARY_GARBAGE_WITHOUT_XREF_OR_PAGES".toByteArray()

        val outcome = extractor.extractFromBytes(
            context = context,
            bytes = corruptBytes,
            fileName = "broken.pdf",
            mimeType = "application/pdf"
        )

        assertEquals(ExtractionStatus.CORRUPTED_FILE, outcome.status)
        assertFalse(outcome.isUsableText)
        assertTrue(!outcome.errorMessage.isNullOrBlank())
    }

    @Test
    fun `11_corruptedDocx returns CORRUPTED_FILE for malformed zip or missing document xml`() = runTest {
        val extractor = DocumentTextExtractor(ocrEngine = FakeOcrEngine())

        val badZipOutcome = extractor.extractFromBytes(
            context = context,
            bytes = "not a zip archive at all".toByteArray(),
            fileName = "corrupt.docx"
        )
        assertEquals(ExtractionStatus.CORRUPTED_FILE, badZipOutcome.status)
        assertFalse(badZipOutcome.isUsableText)

        val missingDocXmlZip = buildDocxZip(mapOf("[Content_Types].xml" to "<Types/>".toByteArray()))
        val missingXmlOutcome = extractor.extractFromBytes(
            context = context,
            bytes = missingDocXmlZip,
            fileName = "incomplete.docx"
        )
        assertEquals(ExtractionStatus.CORRUPTED_FILE, missingXmlOutcome.status)
        assertTrue(missingXmlOutcome.errorMessage.orEmpty().contains("word/document.xml"))
    }

    @Test
    fun `12_ocrFailure reports OCR_FAILED and page specific error`() = runTest {
        val failingOcr = FakeOcrEngine(
            mutableListOf(
                Result.failure(IllegalStateException("Recognizer service unavailable")),
                Result.failure(IllegalStateException("Image decode error"))
            )
        )
        val extractor = DocumentTextExtractor(ocrEngine = failingOcr)

        val pdfOutcome = extractor.extractFromBytes(
            context = context,
            bytes = buildImageOnlyPdf(1),
            fileName = "failed_scan.pdf"
        )
        assertEquals(ExtractionStatus.OCR_FAILED, pdfOutcome.status)
        assertFalse(pdfOutcome.isUsableText)
        assertTrue(pdfOutcome.pageErrors.any { it.contains("Page 1 OCR failed") })

        val imgOutcome = extractor.extractFromBytes(
            context = context,
            bytes = createTestBitmapPng(),
            fileName = "failed_photo.png"
        )
        assertEquals(ExtractionStatus.OCR_FAILED, imgOutcome.status)
        assertFalse(imgOutcome.isUsableText)
        assertTrue(imgOutcome.pageErrors.isNotEmpty())
    }

    @Test
    fun `13_oversizedDocument rejects files larger than size limit`() = runTest {
        assertEquals(15L * 1024L * 1024L, DocumentTextExtractor.DEFAULT_MAX_FILE_BYTES)
        val extractor = DocumentTextExtractor(ocrEngine = FakeOcrEngine(), maxFileBytes = 512L)

        val bigText = "A".repeat(1024).toByteArray()
        val outcome = extractor.extractFromBytes(
            context = context,
            bytes = bigText,
            fileName = "oversized.txt",
            mimeType = "text/plain"
        )

        assertEquals(ExtractionStatus.SIZE_LIMIT_EXCEEDED, outcome.status)
        assertFalse(outcome.isUsableText)
        assertNotNull(outcome.errorMessage)
    }

    @Test
    fun `14_hybridOcrEngine handles English Hindi Devanagari and honestly warns for Kannada and Telugu offline`() = runTest {
        val prefs = SessionPreferences(context)
        prefs.setFastApiBaseUrl("")

        val recordedUseDevanagari = mutableListOf<Boolean>()
        val fakeMlKit = object : MlKitOcrRunner {
            override suspend fun recognize(bitmap: Bitmap, useDevanagari: Boolean): OcrResult {
                recordedUseDevanagari += useDevanagari
                return OcrResult(
                    text = "Recognized sample legal text",
                    averageConfidence = 0.9f,
                    blockCount = 1,
                    engineName = if (useDevanagari) "ML Kit Devanagari OCR" else "ML Kit Latin OCR"
                )
            }
        }
        val hybrid = HybridOcrEngine(preferences = prefs, mlKitRunner = fakeMlKit)
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        try {
            val enRes = hybrid.recognizeText(bmp, AppLanguage.EN).getOrThrow()
            assertNull(enRes.warning)

            val hiRes = hybrid.recognizeText(bmp, AppLanguage.HI).getOrThrow()
            assertNull(hiRes.warning)

            val knRes = hybrid.recognizeText(bmp, AppLanguage.KN).getOrThrow()
            assertTrue(knRes.warning.orEmpty().contains("Kannada"))
            assertTrue(knRes.warning.orEmpty().contains("FastAPI"))

            val teRes = hybrid.recognizeText(bmp, AppLanguage.TE).getOrThrow()
            assertTrue(teRes.warning.orEmpty().contains("Telugu"))

            assertEquals(listOf(false, true, false, false), recordedUseDevanagari)
        } finally {
            bmp.recycle()
        }
    }

    @Test
    fun `15_passwordProtectedPdf and encryptedDocx return PASSWORD_PROTECTED`() = runTest {
        val extractor = DocumentTextExtractor(ocrEngine = FakeOcrEngine())

        val encryptedPdfOut = ByteArrayOutputStream()
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 12f)
                cs.newLineAtOffset(50f, 760f)
                cs.showText("Confidential protected agreement clause.")
                cs.endText()
            }
            val policy = StandardProtectionPolicy("owner123", "user123", AccessPermission())
            policy.encryptionKeyLength = 128
            doc.protect(policy)
            doc.save(encryptedPdfOut)
        }

        val pdfOutcome = extractor.extractFromBytes(
            context = context,
            bytes = encryptedPdfOut.toByteArray(),
            fileName = "protected.pdf",
            mimeType = "application/pdf"
        )
        assertEquals(ExtractionStatus.PASSWORD_PROTECTED, pdfOutcome.status)
        assertFalse(pdfOutcome.isUsableText)
        assertTrue(pdfOutcome.errorMessage.orEmpty().contains("password", ignoreCase = true))

        // OLE2 Compound Binary header indicating an encrypted Office / DOCX container
        val ole2EncryptedDocx = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11.toByte(), 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A.toByte(), 0xE1.toByte(),
            0x00, 0x00, 0x00, 0x00
        )
        val docxOutcome = extractor.extractFromBytes(
            context = context,
            bytes = ole2EncryptedDocx,
            fileName = "protected.docx",
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
        assertEquals(ExtractionStatus.PASSWORD_PROTECTED, docxOutcome.status)
        assertFalse(docxOutcome.isUsableText)
        assertTrue(docxOutcome.errorMessage.orEmpty().contains("password", ignoreCase = true))
    }

    private fun buildTextPdf(pagesLines: List<List<String>>): ByteArray {
        val out = ByteArrayOutputStream()
        PDDocument().use { doc ->
            for (lines in pagesLines) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 12f)
                    cs.setLeading(16f)
                    cs.newLineAtOffset(50f, 760f)
                    for (line in lines) {
                        cs.showText(line)
                        cs.newLine()
                    }
                    cs.endText()
                }
            }
            doc.save(out)
        }
        return out.toByteArray()
    }

    private fun buildImageOnlyPdf(pageCount: Int): ByteArray {
        val png = createTestBitmapPng()
        val out = ByteArrayOutputStream()
        PDDocument().use { doc ->
            repeat(pageCount) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                val img = PDImageXObject.createFromByteArray(doc, png, "scan")
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(img, 50f, 500f, 300f, 200f)
                }
            }
            doc.save(out)
        }
        return out.toByteArray()
    }

    private fun buildMixedMultiPagePdf(): ByteArray {
        val png = createTestBitmapPng()
        val out = ByteArrayOutputStream()
        PDDocument().use { doc ->
            // Page 1: Digital text
            val p1 = PDPage(PDRectangle.A4)
            doc.addPage(p1)
            PDPageContentStream(doc, p1).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 12f)
                cs.newLineAtOffset(50f, 760f)
                cs.showText("Page One Digital Preamble for Multi Page Legal Agreement Verification.")
                cs.endText()
            }

            // Page 2: Scanned image-only page
            val p2 = PDPage(PDRectangle.A4)
            doc.addPage(p2)
            val img = PDImageXObject.createFromByteArray(doc, png, "p2_scan")
            PDPageContentStream(doc, p2).use { cs ->
                cs.drawImage(img, 50f, 480f, 320f, 220f)
            }

            // Page 3: Digital text
            val p3 = PDPage(PDRectangle.A4)
            doc.addPage(p3)
            PDPageContentStream(doc, p3).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA, 12f)
                cs.newLineAtOffset(50f, 760f)
                cs.showText("Page Three Digital Governing Law and Jurisdiction Clause in Chennai.")
                cs.endText()
            }

            doc.save(out)
        }
        return out.toByteArray()
    }

    private fun buildDocxZip(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zos ->
            entries.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content)
                zos.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun createTestBitmapPng(): ByteArray {
        val bmp = Bitmap.createBitmap(240, 120, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(Color.WHITE)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    private fun createTestBitmapJpeg(): ByteArray {
        val bmp = Bitmap.createBitmap(240, 120, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(Color.WHITE)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
        bmp.recycle()
        return out.toByteArray()
    }
}
