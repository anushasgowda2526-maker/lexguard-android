package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LexGuardDatabase
import com.example.data.local.SessionPreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.DocumentRepository
import com.example.data.repository.RoutingLegalAiRepository
import com.example.domain.i18n.LocalizedStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.RiskLevel
import com.example.domain.util.MultilingualReportTranslator
import com.example.domain.util.PdfReportGenerator
import com.example.domain.util.UnicodeFontProvider
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.theme.LexGuardTheme
import com.example.ui.viewmodel.DocumentDetailViewModel
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MultilingualAndPdfExportTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: LexGuardDatabase
    private lateinit var preferences: SessionPreferences
    private lateinit var authRepository: AuthRepository
    private lateinit var documentRepository: DocumentRepository

    private val sampleContract = """
        MASTER SERVICES & VENDOR AGREEMENT
        1. Indemnification & Liability: Vendor shall bear unlimited liability and indemnify Client against all claims without limitation.
        2. Termination: Client may enforce immediate termination without prior notice at its sole discretion. Meanwhile, Vendor must provide 30 days notice before termination.
        3. Penalties: Delay beyond milestones incurs a daily penalty of INR 5,000 per day and forfeiture of milestone fees.
        4. Governing Law: Disputes shall be subject to the exclusive jurisdiction of Bengaluru courts. Any arbitration shall be seated in Mumbai courts.
        5. Confidentiality: Both parties agree to treat proprietary designs and pricing as confidential.
    """.trimIndent()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, LexGuardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = SessionPreferences(context)
        authRepository = AuthRepository(db.userDao(), preferences)
        documentRepository = DocumentRepository(
            documentDao = db.documentDao(),
            obligationDao = db.obligationDao(),
            legalAiRepository = RoutingLegalAiRepository(preferences),
            preferences = preferences
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun unicodeFonts_loadSuccessfullyForAllFourLanguages() {
        AppLanguage.entries.forEach { lang ->
            val regular = UnicodeFontProvider.getReportTypeface(context, lang, bold = false)
            val bold = UnicodeFontProvider.getReportTypeface(context, lang, bold = true)
            assertTrue("Expected distinct bold typeface for $lang", regular.isBold.not() && bold.isBold)
        }
    }

    @Test
    fun multilingualTranslator_translatesCompleteAnalysisAcrossAllFourLanguages_preservingFindingsAndExcerpts() = runTest {
        val user = authRepository.register("Priya Nair", "Nair Legal", "priya@lexguard.test", "Password123").getOrThrow()
        val docId = documentRepository.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "master_vendor_agreement.pdf",
            fileType = "PDF",
            pageCount = 4,
            rawText = sampleContract,
            maskPii = true,
            language = AppLanguage.EN
        ).getOrThrow()

        val doc = documentRepository.observeDocument(docId).first()!!
        val english = MultilingualReportTranslator.translate(doc, AppLanguage.EN)

        listOf(AppLanguage.KN, AppLanguage.HI, AppLanguage.TE).forEach { targetLang ->
            val translated = MultilingualReportTranslator.translate(doc, targetLang)
            assertEquals(english.riskScore, translated.riskScore)
            assertEquals(english.overallRiskLevel, translated.overallRiskLevel)
            assertEquals(english.findings.size, translated.findings.size)
            assertEquals(english.contradictions.size, translated.contradictions.size)
            assertEquals(english.missingClauses.size, translated.missingClauses.size)

            assertFalse("Summary must be populated in $targetLang", translated.localizedSummary.isBlank())
            assertFalse("Replacement glyph found in $targetLang summary", translated.localizedSummary.contains('\uFFFD'))
            assertTrue("Practical recommendations must not be empty in $targetLang", translated.practicalRecommendations.isNotEmpty())

            // Script-specific verification ensuring summary and score explanation aren't stuck in English
            when (targetLang) {
                AppLanguage.KN -> assertTrue(translated.localizedSummary.any { it in '\u0C80'..'\u0CFF' })
                AppLanguage.HI -> assertTrue(translated.localizedSummary.any { it in '\u0900'..'\u097F' })
                AppLanguage.TE -> assertTrue(translated.localizedSummary.any { it in '\u0C00'..'\u0C7F' })
                else -> {}
            }

            // Original legal excerpts remain intact alongside translated explanations
            translated.findings.forEachIndexed { idx, finding ->
                assertEquals(english.findings[idx].originalExcerpt, finding.originalExcerpt)
                assertEquals(english.findings[idx].sourceClause.riskLevel, finding.sourceClause.riskLevel)
                assertTrue(finding.localizedExplanation.isNotBlank())
                assertTrue(finding.localizedRecommendation.isNotBlank())
            }
            translated.contradictions.forEachIndexed { idx, conflict ->
                assertEquals(english.contradictions[idx].originalClauseA, conflict.originalClauseA)
                assertEquals(english.contradictions[idx].originalClauseB, conflict.originalClauseB)
            }
        }
    }

    @Test
    fun pdfReportGenerator_generatesAndVerifiesValidA4Pdf_inAllFourLanguages() = runTest {
        val user = authRepository.register("Arjun Rao", "Rao Law", "arjun@lexguard.test", "Password123").getOrThrow()
        val longContract = buildString {
            appendLine(sampleContract)
            repeat(8) { idx ->
                appendLine("Section ${idx + 6}. Additional Service Covenant: Provider shall maintain records for 30 days and settle undisputed invoices within 45 days. Penalty of INR 2,500 applies for breach.")
            }
        }
        val docId = documentRepository.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "long_vendor_contract.pdf",
            fileType = "PDF",
            pageCount = 6,
            rawText = longContract,
            maskPii = true,
            language = AppLanguage.EN
        ).getOrThrow()

        val doc = documentRepository.observeDocument(docId).first()!!

        AppLanguage.entries.forEach { lang ->
            val result = PdfReportGenerator.generateAndVerifyReport(
                context = context,
                analysis = doc,
                language = lang,
                includeRecommendations = true,
                includePiiAudit = true
            )
            assertTrue("Expected verified PDF generation to succeed for $lang: ${result.exceptionOrNull()}", result.isSuccess)
            val verified = result.getOrThrow()
            assertEquals(lang, verified.language)
            assertTrue("Expected multi-page or valid PDF (${verified.pageCount})", verified.pageCount >= 1)
            assertTrue("Expected substantial PDF size (${verified.sizeBytes})", verified.sizeBytes > 1000L)
            assertTrue(verified.fileName.endsWith("_${lang.code.uppercase()}.pdf"))

            // Parse with PDFBox directly to confirm real A4 integrity
            PDDocument.load(verified.bytes.inputStream()).use { parsed ->
                assertEquals(verified.pageCount, parsed.numberOfPages)
                val firstPageBox = parsed.getPage(0).mediaBox
                assertEquals(595f, firstPageBox.width, 2f)
                assertEquals(842f, firstPageBox.height, 2f)
            }
        }
    }

    @Test
    fun pdfVerification_rejectsEmptyOrCorruptedPdfPayloads() = runTest {
        val user = authRepository.register("Meera Dev", "Dev Legal", "meera@lexguard.test", "Password123").getOrThrow()
        val docId = documentRepository.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "verify_test.pdf",
            fileType = "PDF",
            pageCount = 1,
            rawText = sampleContract,
            maskPii = false,
            language = AppLanguage.EN
        ).getOrThrow()

        val doc = documentRepository.observeDocument(docId).first()!!
        val report = MultilingualReportTranslator.translate(doc, AppLanguage.EN)

        // 1. Empty bytes rejected
        val emptyCheck = runCatching {
            PdfReportGenerator.verifyPdfBytes(context, ByteArray(0), 1, report)
        }
        assertTrue(emptyCheck.isFailure)

        // 2. Non-PDF header rejected
        val badHeaderCheck = runCatching {
            PdfReportGenerator.verifyPdfBytes(context, "NOT_A_PDF".repeat(40).toByteArray(), 1, report)
        }
        assertTrue(badHeaderCheck.isFailure)

        // 3. Truncated PDF missing %%EOF rejected
        val validA4 = ByteArrayOutputStream().also { out ->
            PDDocument().use { p ->
                p.addPage(PDPage(PDRectangle.A4))
                p.save(out)
            }
        }.toByteArray()
        val truncated = validA4.copyOfRange(0, (validA4.size - 20).coerceAtLeast(10))
        val truncatedCheck = runCatching {
            PdfReportGenerator.verifyPdfBytes(context, truncated, 1, report)
        }
        assertTrue(truncatedCheck.isFailure)

        // 4. Page count mismatch rejected
        val mismatchCheck = runCatching {
            PdfReportGenerator.verifyPdfBytes(context, validA4, 3, report)
        }
        assertTrue(mismatchCheck.isFailure)
    }

    @Test
    fun documentDetailScreen_switchesAllFourLanguagesAndVerifiesPdfBeforeDownload() = runTest {
        val user = authRepository.register("Kavya S", "Kavya Legal", "kavya@lexguard.test", "Password123").getOrThrow()
        val docId = documentRepository.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "vendor_nda.pdf",
            fileType = "PDF",
            pageCount = 2,
            rawText = sampleContract,
            maskPii = true,
            language = AppLanguage.EN
        ).getOrThrow()

        val detailVm = DocumentDetailViewModel(documentRepository, docId, preferences)
        val enStrings = LocalizedStrings.get(AppLanguage.EN)

        composeRule.setContent {
            LexGuardTheme {
                DocumentDetailScreen(
                    viewModel = detailVm,
                    strings = enStrings,
                    onAskAboutDocument = {},
                    onBack = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(enStrings.overallRiskScoreLabel).fetchSemanticsNodes().isNotEmpty()
        }

        // 4-language selector & Download PDF Report button are visible
        composeRule.onNodeWithTag("detail_language_selector").assertIsDisplayed()
        composeRule.onNodeWithTag("report_lang_en").assertIsDisplayed()
        composeRule.onNodeWithTag("report_lang_kn").assertIsDisplayed()
        composeRule.onNodeWithTag("report_lang_hi").assertIsDisplayed()
        composeRule.onNodeWithTag("report_lang_te").assertIsDisplayed()
        composeRule.onNodeWithTag("detail_download_pdf_button").assertIsDisplayed()

        // Switch to Kannada
        val knStrings = LocalizedStrings.get(AppLanguage.KN)
        composeRule.onNodeWithTag("report_lang_kn").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(knStrings.overallRiskScoreLabel).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("simple_report_list")
            .performScrollToNode(hasTestTag("detail_download_pdf_button"))
        composeRule.onNodeWithText(knStrings.downloadPdfReportButton).assertIsDisplayed()
        composeRule.onNodeWithTag("simple_report_list")
            .performScrollToNode(hasTestTag("simple_report_findings_card"))
        composeRule.onNodeWithText(knStrings.importantFindingsTitle).assertIsDisplayed()

        // Switch to Hindi
        val hiStrings = LocalizedStrings.get(AppLanguage.HI)
        composeRule.onNodeWithTag("report_lang_hi").performClick()
        composeRule.onNodeWithTag("simple_report_list")
            .performScrollToNode(hasTestTag("simple_report_risk_card"))
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(hiStrings.overallRiskScoreLabel).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("simple_report_list")
            .performScrollToNode(hasTestTag("detail_download_pdf_button"))
        composeRule.onNodeWithText(hiStrings.downloadPdfReportButton).assertIsDisplayed()

        // Switch to Telugu
        val teStrings = LocalizedStrings.get(AppLanguage.TE)
        composeRule.onNodeWithTag("report_lang_te").performClick()
        composeRule.onNodeWithTag("simple_report_list")
            .performScrollToNode(hasTestTag("simple_report_risk_card"))
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText(teStrings.overallRiskScoreLabel).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("simple_report_list")
            .performScrollToNode(hasTestTag("detail_download_pdf_button"))
        composeRule.onNodeWithText(teStrings.downloadPdfReportButton).assertIsDisplayed()

        // Trigger Download PDF Report -> verifies A4 PDF and sets verified badge
        composeRule.onNodeWithTag("detail_download_pdf_button").performClick()
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithText(teStrings.pdfVerifiedBadge).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("simple_report_list")
            .performScrollToNode(hasTestTag("pdf_verified_badge"))
        composeRule.onNodeWithTag("pdf_verified_badge").assertIsDisplayed()
    }
}
