package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
import com.example.domain.model.DocumentAnalysisStatus
import com.example.domain.model.QaMessage
import com.example.domain.model.RiskLevel
import com.example.domain.model.UserProfile
import com.example.domain.util.LegalDocumentValidator
import com.example.domain.util.RuleBasedLegalAnalyzer
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.LexGuardTheme
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LegalAnalysisAndSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: LexGuardDatabase
    private lateinit var preferences: SessionPreferences
    private lateinit var authRepository: AuthRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, LexGuardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        preferences = SessionPreferences(context)
        authRepository = AuthRepository(db.userDao(), preferences)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun differentDocuments_produceDistinctGroundedAnalyses() {
        val highRiskContract = """
            MASTER VENDOR AGREEMENT
            1. Indemnification: Supplier agrees to unlimited liability and shall indemnify Client against all claims and losses without limitation.
            2. Termination: Client may terminate at any time without prior notice at its sole discretion, though Supplier must provide 30 days written notice.
            3. Penalties: Delayed delivery incurs a penalty of INR 25,000 per week.
            4. Governing Law: Disputes shall be subject to the courts of Bengaluru.
        """.trimIndent()

        val lowRiskNda = """
            MUTUAL NON-DISCLOSURE AGREEMENT
            1. Confidentiality: Both parties agree to keep proprietary information confidential for a period of 2 years.
            2. Liability Cap: Aggregate liability shall not exceed INR 100,000.
            3. Dispute Resolution: Arbitration shall take place in Mumbai.
        """.trimIndent()

        val analysisA = RuleBasedLegalAnalyzer.analyze(highRiskContract, "vendor.pdf", AppLanguage.EN)
        val analysisB = RuleBasedLegalAnalyzer.analyze(lowRiskNda, "nda.docx", AppLanguage.EN)

        assertEquals(RiskLevel.HIGH, analysisA.overallRiskLevel)
        assertTrue(analysisA.riskScore > analysisB.riskScore)
        assertTrue(analysisA.clauses.any { it.clauseExcerpt.contains("unlimited liability") })
        assertTrue(analysisA.contradictions.isNotEmpty())
        assertTrue(analysisA.summary.contains("vendor.pdf"))

        assertEquals(RiskLevel.LOW, analysisB.overallRiskLevel)
        assertTrue(analysisB.clauses.any { it.clauseExcerpt.contains("Arbitration shall take place in Mumbai") })
        assertTrue(analysisB.contradictions.isEmpty())
        assertTrue(analysisB.summary.contains("nda.docx"))
        assertNotEquals(analysisA.summary, analysisB.summary)

        // Verify highlight offsets match actual text slices
        analysisA.clauses.forEach { clause ->
            val slice = highRiskContract.substring(clause.startOffset, clause.endOffset)
            assertTrue(slice.startsWith(clause.clauseExcerpt.take(30)))
        }
    }

    @Test
    fun differentQuestions_produceSpecificDistinctAnswers_andHonestNotFound() {
        val contractText = """
            SERVICE AGREEMENT
            Payment Terms: Client shall pay monthly retainer fee of INR 75,000 within Net 15 days of invoice.
            Late Penalty: Overdue invoices attract a late fee penalty of 2% per month after a 5 days cure deadline.
            Termination: Either party may terminate this agreement with 45 days written notice.
            Jurisdiction: Exclusive jurisdiction lies with the courts of Hyderabad.
        """.trimIndent()

        val analysis = RuleBasedLegalAnalyzer.analyze(contractText, "service_agreement.pdf", AppLanguage.EN)

        val paymentAnswer = RuleBasedLegalAnalyzer.answerQuestion(
            fileName = "service_agreement.pdf",
            maskedText = contractText,
            summary = analysis.summary,
            clauses = analysis.clauses,
            contradictions = analysis.contradictions,
            conversationHistory = emptyList(),
            question = "What are the payment terms and fees?",
            language = AppLanguage.EN
        )
        assertTrue(paymentAnswer.contains("INR 75,000"))
        assertFalse(paymentAnswer.contains("courts of Hyderabad"))

        val penaltyAnswer = RuleBasedLegalAnalyzer.answerQuestion(
            fileName = "service_agreement.pdf",
            maskedText = contractText,
            summary = analysis.summary,
            clauses = analysis.clauses,
            contradictions = analysis.contradictions,
            conversationHistory = emptyList(),
            question = "What is the penalty for late payment?",
            language = AppLanguage.EN
        )
        assertTrue(penaltyAnswer.contains("2%"))
        assertFalse(penaltyAnswer.contains("45 days written notice"))

        val terminationAnswer = RuleBasedLegalAnalyzer.answerQuestion(
            fileName = "service_agreement.pdf",
            maskedText = contractText,
            summary = analysis.summary,
            clauses = analysis.clauses,
            contradictions = analysis.contradictions,
            conversationHistory = emptyList(),
            question = "How many days termination notice is required?",
            language = AppLanguage.EN
        )
        assertTrue(terminationAnswer.contains("45 days"))

        val notFoundAnswer = RuleBasedLegalAnalyzer.answerQuestion(
            fileName = "service_agreement.pdf",
            maskedText = contractText,
            summary = analysis.summary,
            clauses = analysis.clauses,
            contradictions = analysis.contradictions,
            conversationHistory = emptyList(),
            question = "Does it mention cryptocurrency escrow?",
            language = AppLanguage.EN
        )
        assertTrue(notFoundAnswer.contains("not found", ignoreCase = true))
        assertFalse(notFoundAnswer.contains("INR 75,000"))
    }

    @Test
    fun multiTurnConversationContext_resolvesFollowUp_withoutLeakingAcrossDocuments() {
        val docAText = """
            Penalties: Vendor shall pay a liquidated damages penalty of INR 10,000 if milestone delivery slips past 15 December 2026.
            Confidentiality: Information remains protected for 3 years.
        """.trimIndent()
        val analysisA = RuleBasedLegalAnalyzer.analyze(docAText, "doc_a.pdf", AppLanguage.EN)

        val historyA = listOf(
            QaMessage(id = 1, documentId = 1, text = "What are the penalties?", isUserMessage = true, language = AppLanguage.EN),
            QaMessage(id = 2, documentId = 1, text = "Liquidated damages penalty of INR 10,000.", isUserMessage = false, language = AppLanguage.EN)
        )

        val followUpA = RuleBasedLegalAnalyzer.answerQuestion(
            fileName = "doc_a.pdf",
            maskedText = docAText,
            summary = analysisA.summary,
            clauses = analysisA.clauses,
            contradictions = analysisA.contradictions,
            conversationHistory = historyA,
            question = "What is the deadline for it?",
            language = AppLanguage.EN
        )
        assertTrue(followUpA.contains("15 December 2026"))

        // Document B has NO penalty clause -> must NOT leak Doc A's penalty
        val docBText = "Advisory Agreement: Consultant provides strategic reviews on a quarterly schedule in Delhi."
        val analysisB = RuleBasedLegalAnalyzer.analyze(docBText, "doc_b.pdf", AppLanguage.EN)
        val answerB = RuleBasedLegalAnalyzer.answerQuestion(
            fileName = "doc_b.pdf",
            maskedText = docBText,
            summary = analysisB.summary,
            clauses = analysisB.clauses,
            contradictions = analysisB.contradictions,
            conversationHistory = emptyList(),
            question = "What are the penalties?",
            language = AppLanguage.EN
        )
        assertTrue(answerB.contains("not found", ignoreCase = true))
        assertFalse(answerB.contains("10,000"))
    }

    @Test
    fun authRepository_updatesUserProfile_andPreferencesPersistNotifications() = runTest {
        val created = authRepository.register(
            fullName = "Anusha Gowda",
            organization = "Legal Desk",
            email = "anusha@lexguard.test",
            password = "Password123"
        ).getOrThrow()

        val updated = authRepository.updateProfile(
            userId = created.id,
            fullName = "Anusha S. Gowda",
            organization = "LexGuard Counsel LLP"
        ).getOrThrow()

        assertEquals("Anusha S. Gowda", updated.fullName)
        assertEquals("LexGuard Counsel LLP", updated.organization)

        preferences.setNotifyHighRisk(false)
        preferences.setNotifyWeeklyDigest(true)
        assertFalse(preferences.notifyHighRisk.first())
        assertTrue(preferences.notifyWeeklyDigest.first())
    }

    @Test
    fun settingsScreen_hidesDeveloperUrlsAndApis_andShowsProfessionalSections() {
        val vm = SettingsViewModel(
            preferences = preferences,
            authRepository = authRepository,
            legalAiRepository = RoutingLegalAiRepository(preferences)
        )
        val user = UserProfile(
            id = 1L,
            fullName = "Anusha Gowda",
            email = "anusha@lexguard.test",
            organization = "LexGuard Legal",
            createdAt = 1700000000000L
        )
        val strings = LocalizedStrings.get(AppLanguage.EN)

        composeRule.setContent {
            LexGuardTheme {
                SettingsScreen(
                    viewModel = vm,
                    user = user,
                    strings = strings,
                    onOpenDeveloperSettings = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Settings").assertIsDisplayed()

        // Ensure ONLY the 7 clean options are present
        composeRule.onNodeWithTag("settings_edit_profile_row").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_language_row").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_appearance_row").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_notifications_row").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_privacy_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_about_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_logout_row").performScrollTo().assertIsDisplayed()

        // Ensure developer / API / Python / removed clutter are NOT visible in Settings
        composeRule.onNodeWithTag("settings_fastapi_url_input").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_ping_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_biometric_switch").assertDoesNotExist()
        composeRule.onNodeWithText("FastAPI", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("/health", substring = true, ignoreCase = true).assertDoesNotExist()
        composeRule.onNodeWithText("Local Vault Storage").assertDoesNotExist()

        // Tap Privacy row and verify dialog opens and closes cleanly
        composeRule.onNodeWithTag("settings_privacy_row").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Close").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun nonLegalDocument_isRejectedWithoutFakeRisksOrDashboardPollution() = runTest {
        val nonLegalEssay = """
            How to bake a chocolate cake at home.
            Preheat oven to 180 degrees Celsius and mix two cups of flour with sugar and cocoa powder.
            Bake for thirty minutes and serve warm with vanilla ice cream.
        """.trimIndent()

        val result = RuleBasedLegalAnalyzer.analyze(nonLegalEssay, "cake_recipe.pdf", AppLanguage.EN)
        assertFalse(result.isValidLegalDocument)
        assertEquals(-1, result.riskScore)
        assertTrue(result.clauses.isEmpty())
        assertEquals(LegalDocumentValidator.NON_LEGAL_REJECTION_MESSAGE, result.validationMessage)

        val user = authRepository.register("Non Legal Tester", "Test", "nonlegal@lexguard.test", "Password123").getOrThrow()
        val repo = DocumentRepository(
            documentDao = db.documentDao(),
            obligationDao = db.obligationDao(),
            legalAiRepository = RoutingLegalAiRepository(preferences),
            preferences = preferences
        )

        val saveResult = repo.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "cake_recipe.pdf",
            fileType = "PDF",
            pageCount = 1,
            rawText = nonLegalEssay,
            maskPii = true,
            language = AppLanguage.EN,
            storedFilePath = "/tmp/cake_recipe.pdf"
        )
        assertTrue(saveResult.isFailure)
        assertEquals(LegalDocumentValidator.NON_LEGAL_REJECTION_MESSAGE, saveResult.exceptionOrNull()?.message)

        // Saved as NOT_LEGAL in Documents but Dashboard stats remain 0
        val docs = repo.observeDocuments(user.id).first()
        assertEquals(1, docs.size)
        assertEquals(DocumentAnalysisStatus.NOT_LEGAL, docs.first().analysisStatus)
        val stats = repo.observeDashboardStats(user.id).first()
        assertEquals(0, stats.totalDocuments)
    }

    @Test
    fun zeroRiskValidLegalDoc_indeterminateDoc_andPageSectionCitationsWorkTruthfully() {
        val cleanNda = """
            MEMORANDUM OF UNDERSTANDING
            Section 1. Purpose: Both entities enter into this collaboration agreement to evaluate a civic research project in Bengaluru.
            Section 2. Liaisons: Each party designates a liaison for coordination meetings and returns shared reference binders upon written request.
            Section 3. Mutual Dealing: Both parties acknowledge reciprocal good faith dealing and written confirmation of delivery schedules across the project term.
        """.trimIndent()

        val zeroRiskOutput = RuleBasedLegalAnalyzer.analyze(cleanNda, "clean_mou.pdf", AppLanguage.EN)
        assertTrue(zeroRiskOutput.isValidLegalDocument)
        assertFalse(zeroRiskOutput.isIndeterminate)
        assertEquals(0, zeroRiskOutput.clauses.size)
        assertTrue(zeroRiskOutput.summary.contains(LegalDocumentValidator.ZERO_RISKS_NOTICE))

        // Sparse ambiguous snippet -> Unable to determine (-1)
        val sparseLegal = "This agreement binds the parties under general legal terms."
        val indeterminateOutput = RuleBasedLegalAnalyzer.analyze(sparseLegal, "snippet.txt", AppLanguage.EN)
        assertTrue(indeterminateOutput.isValidLegalDocument)
        assertTrue(indeterminateOutput.isIndeterminate)
        assertEquals(-1, indeterminateOutput.riskScore)
        assertEquals(LegalDocumentValidator.UNABLE_TO_DETERMINE, indeterminateOutput.documentType)

        // Multi-page contract preserves Page 2 & Section citation
        val multiPage = """
            --- Page 1 ---
            MASTER VENDOR AGREEMENT
            1. Scope: Vendor supplies enterprise hardware as outlined in this Master Vendor Agreement.
            --- Page 2 ---
            3. Liability: Vendor accepts unlimited liability without limitation for all claims and losses.
            4. Governing Law: Courts of Bengaluru have exclusive jurisdiction.
        """.trimIndent()
        val multiOut = RuleBasedLegalAnalyzer.analyze(multiPage, "vendor_multipage.pdf", AppLanguage.EN)
        val liabilityClause = multiOut.clauses.first { it.clauseExcerpt.contains("unlimited liability") }
        assertEquals(2, liabilityClause.pageNumber)
        assertTrue(liabilityClause.sectionRef.orEmpty().contains("3. Liability"))

        val qa = RuleBasedLegalAnalyzer.answerQuestion(
            fileName = "vendor_multipage.pdf",
            maskedText = multiPage,
            summary = multiOut.summary,
            clauses = multiOut.clauses,
            contradictions = multiOut.contradictions,
            conversationHistory = emptyList(),
            question = "What is the liability clause?",
            language = AppLanguage.EN
        )
        assertTrue(qa.contains("Page 2"))
    }
}
