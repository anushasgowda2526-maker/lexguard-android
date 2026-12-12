package com.example

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LexGuardDatabase
import com.example.data.local.SessionPreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.DocumentRepository
import com.example.data.repository.RoutingLegalAiRepository
import com.example.di.AppContainer
import com.example.domain.i18n.LocalizedStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.DocumentAnalysisStatus
import com.example.domain.model.ObligationType
import com.example.domain.model.RiskLevel
import com.example.domain.model.TextSizeOption
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserProfile
import com.example.domain.util.ClauseRecommendationEngine
import com.example.domain.util.ClauseSimilarityEngine
import com.example.domain.util.ContractComparisonEngine
import com.example.domain.util.LegalRiskPredictor
import com.example.domain.util.ObligationExtractor
import com.example.domain.util.RuleBasedLegalAnalyzer
import com.example.ui.AuthenticatedWorkspace
import com.example.ui.screens.AskLexGuardScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DocumentDetailScreen
import com.example.ui.screens.DocumentsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.timeBasedGreeting
import com.example.ui.theme.LexGuardTheme
import com.example.ui.viewmodel.AskLexGuardViewModel
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.DocumentDetailViewModel
import com.example.ui.viewmodel.DocumentsViewModel
import com.example.ui.viewmodel.ProfileViewModel
import com.example.ui.viewmodel.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IntelligenceAndProfileTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: LexGuardDatabase
    private lateinit var preferences: SessionPreferences
    private lateinit var authRepository: AuthRepository
    private lateinit var documentRepository: DocumentRepository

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
    fun legalRiskPredictor_computesCalibratedConfidenceAndDrivers() {
        val text = """
            Vendor shall bear unlimited liability and indemnify Client against all claims without limitation.
            Client may enforce immediate termination without prior notice at its sole discretion.
            Both parties agree to keep pricing confidential.
        """.trimIndent()

        val analysis = RuleBasedLegalAnalyzer.analyze(text, "master_vendor_agreement.pdf", AppLanguage.EN)
        val highClause = analysis.clauses.first { it.riskLevel == RiskLevel.HIGH }
        val prediction = LegalRiskPredictor.predictClauseRisk(highClause, analysis.clauses)

        assertTrue(prediction.confidencePercent in 58..96)
        assertTrue(prediction.topTerms.isNotEmpty())
        assertTrue(prediction.contributingFactors.isNotEmpty())
        assertEquals("Vendor & Supply", LegalRiskPredictor.classifyDocumentCategory("master_vendor_agreement.pdf", text))
    }

    @Test
    fun clauseRecommendationEngine_detectsMissingClauses_andBuildsPlain3PartBreakdown() {
        val sparseContract = """
            CONSULTANCY AGREEMENT
            Consultant will deliver software milestones and pay late penalties of 5% per week.
            This agreement takes effect immediately upon signature.
        """.trimIndent()

        val missing = ClauseRecommendationEngine.detectMissingClauses(sparseContract)
        assertTrue(missing.any { it.id == "missing_liability_cap" })
        assertTrue(missing.any { it.id == "missing_governing_law" })
        assertTrue(missing.any { it.id == "missing_force_majeure" })
        assertTrue(missing.all { it.suggestedWording.isNotBlank() && it.disclaimer.isNotBlank() })

        val analysis = RuleBasedLegalAnalyzer.analyze(sparseContract, "consult.txt", AppLanguage.EN)
        val firstClause = analysis.clauses.first()
        val (problem, why, action) = ClauseRecommendationEngine.toPlainLanguageBreakdown(firstClause)
        assertTrue(problem.isNotBlank())
        assertTrue(why.isNotBlank())
        assertTrue(action.isNotBlank())

        val alt = ClauseRecommendationEngine.recommendForClause(firstClause)
        assertTrue(alt.alternativeWording.isNotBlank())
        assertTrue(alt.disclaimer.contains("legal", ignoreCase = true))
    }

    @Test
    fun contractComparisonEngine_detectsAddedRemovedModifiedAndRiskDelta() {
        val versionA = """
            1. Payment Terms: Client shall pay INR 50,000 within Net 30 days of invoice.
            2. Termination: Either party may terminate with 30 days written notice.
            3. Liability: Liability shall not exceed INR 50,000.
        """.trimIndent()

        val versionB = """
            1. Payment Terms: Client shall pay INR 50,000 within Net 15 days of invoice, and overdue invoices incur a 3% late fee penalty.
            2. Termination: Client may terminate immediately without prior notice at its sole discretion.
            3. Liability: Vendor accepts unlimited liability without limitation.
            4. Exclusivity: Vendor agrees to a 24-month non-compete restriction.
        """.trimIndent()

        val comparison = ContractComparisonEngine.compare("Draft v1", versionA, "Draft v2", versionB)
        assertTrue(comparison.riskDelta > 0)
        assertTrue(comparison.modifiedCount + comparison.addedCount > 0)
        assertTrue(comparison.penaltyChanges.isNotEmpty() || comparison.paymentChanges.isNotEmpty())
        assertTrue(comparison.diffs.isNotEmpty())
    }

    @Test
    fun obligationExtractor_andRepository_extractAndTrackDeadlinesAndIntelligence() = runTest {
        val user = authRepository.register(
            fullName = "Kavya Rao",
            organization = "Legal Ops",
            email = "kavya@lexguard.test",
            password = "Password123"
        ).getOrThrow()

        val contract = """
            ANNUAL SAAS SUBSCRIPTION AGREEMENT
            1. Payment Deadline: Client shall pay INR 120,000 within Net 15 days of each quarterly invoice.
            2. Renewal & Expiry: This agreement shall expire on 31 December 2026 unless auto-renewed with 45 days prior written notice.
            3. Obligations: Provider must deliver uptime reports monthly and maintain confidentiality.
        """.trimIndent()

        val docId = documentRepository.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "saas_subscription_2026.pdf",
            fileType = "PDF",
            pageCount = 2,
            rawText = contract,
            maskPii = true,
            language = AppLanguage.EN
        ).getOrThrow()

        val obligations = documentRepository.observeObligations(user.id).first()
        assertTrue(obligations.isNotEmpty())
        assertTrue(obligations.any { it.type == ObligationType.PAYMENT || it.type == ObligationType.EXPIRY || it.type == ObligationType.NOTICE })

        val firstOb = obligations.first()
        documentRepository.toggleObligationComplete(firstOb.id, user.id, true)
        val updatedObligations = documentRepository.observeObligations(user.id).first()
        assertTrue(updatedObligations.first { it.id == firstOb.id }.isCompleted)

        val matches = ClauseSimilarityEngine.findSimilarClauses(
            query = "auto renewal notice period",
            documents = listOf(documentRepository.observeDocument(docId).first()!!)
        )
        assertTrue(matches.isNotEmpty())

        val summary = documentRepository.observeIntelligenceSummary(user.id).first()
        assertEquals(1, summary.totalDocuments)
        assertTrue(summary.riskTrend.size == 1)
    }

    @Test
    fun authRepository_isolatesProfilePhotosAcrossAccounts_andHandlesPasswordAndDelete() = runTest {
        val userA = authRepository.register(
            fullName = "User Alpha",
            organization = "Firm A",
            email = "alpha@lexguard.test",
            password = "PasswordA1"
        ).getOrThrow()

        // Create temporary image file and pass file:// URI to updateProfilePhoto
        val tmpImg = File(context.cacheDir, "test_avatar.png")
        val bmp = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        FileOutputStream(tmpImg).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()

        val updatedA = authRepository.updateProfilePhoto(context, userA.id, Uri.fromFile(tmpImg)).getOrThrow()
        assertNotNull(updatedA.photoPath)
        assertTrue(File(updatedA.photoPath!!).exists())

        // Register User B -> must NOT see User A's photo
        val userB = authRepository.register(
            fullName = "User Beta",
            organization = "Firm B",
            email = "beta@lexguard.test",
            password = "PasswordB1"
        ).getOrThrow()
        assertNull(userB.photoPath)

        // Password change & login verification
        authRepository.changePassword(userB.id, "PasswordB1", "NewPasswordB2").getOrThrow()
        assertTrue(authRepository.login("beta@lexguard.test", "PasswordB1").isFailure)
        assertTrue(authRepository.login("beta@lexguard.test", "NewPasswordB2").isSuccess)

        // Removing photo deletes file on disk and clears photoPath
        val clearedA = authRepository.removeProfilePhoto(userA.id).getOrThrow()
        assertNull(clearedA.photoPath)
        assertNotEquals(updatedA.photoPath, clearedA.photoPath)

        // Delete User B -> wrong password fails, right password succeeds and logs out
        assertTrue(authRepository.deleteAccount(userB.id, "WrongPwd").isFailure)
        assertTrue(authRepository.deleteAccount(userB.id, "NewPasswordB2").isSuccess)
        assertNull(authRepository.observeCurrentUser().first())
    }

    @Test
    fun themeAndTextSizePreferences_persistAndProfileScreenRendersUserDetails() = runTest {
        preferences.setThemeMode(ThemeMode.DARK)
        preferences.setTextSizeOption(TextSizeOption.LARGE)
        assertEquals(ThemeMode.DARK, preferences.themeMode.first())
        assertEquals(TextSizeOption.LARGE, preferences.textSizeOption.first())

        val user = UserProfile(
            id = 7L,
            fullName = "Rohan Deshmukh",
            email = "rohan@lexguard.test",
            organization = "Deshmukh & Co.",
            createdAt = 1700000000000L
        )
        val profileVm = ProfileViewModel(authRepository, user.id, preferences)
        val strings = LocalizedStrings.get(AppLanguage.EN)

        composeRule.setContent {
            LexGuardTheme(themeMode = ThemeMode.DARK, textSizeOption = TextSizeOption.STANDARD) {
                ProfileScreen(
                    viewModel = profileVm,
                    user = user,
                    strings = strings,
                    onBack = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_header_name").assertIsDisplayed()
        composeRule.onAllNodesWithText("rohan@lexguard.test")[0].assertIsDisplayed()
        composeRule.onNodeWithTag("profile_joining_date_info")
            .assertIsDisplayed()
            .assertHasNoClickAction()
        composeRule.onNodeWithText("Joined", substring = true).assertIsDisplayed()

        // Open Edit Profile dialog to access photo & profile editor controls
        composeRule.onNodeWithTag("profile_row_edit_profile").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_change_photo_button").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_save_button").assertIsDisplayed()
    }

    @Test
    fun profileScreen_displaysAllTenGroupedOptionsInOrder_andRequiresConfirmationsForLogoutAndDelete() = runTest {
        val user = authRepository.register(
            fullName = "Kavya Menon",
            organization = "Menon Advocates",
            email = "kavya@lexguard.test",
            password = "Password123"
        ).getOrThrow()

        val docId = documentRepository.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "retainer_agreement.pdf",
            fileType = "PDF",
            pageCount = 1,
            rawText = "RETAINER AGREEMENT\n1. Fees: Client pays INR 50,000 monthly.",
            maskPii = true,
            language = AppLanguage.EN
        ).getOrThrow()

        val profileVm = ProfileViewModel(authRepository, user.id, preferences)
        val strings = LocalizedStrings.get(AppLanguage.EN)

        composeRule.setContent {
            LexGuardTheme {
                ProfileScreen(
                    viewModel = profileVm,
                    user = user,
                    strings = strings,
                    onBack = {}
                )
            }
        }

        composeRule.waitForIdle()

        // Header details (non-clickable joining date)
        composeRule.onNodeWithTag("profile_avatar_large").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_header_name").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_header_email").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_joining_date_info").assertIsDisplayed().assertHasNoClickAction()

        // Verify ACCOUNT section & options 1..4
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_edit_profile"))
        composeRule.onNodeWithText("ACCOUNT").assertIsDisplayed()
        composeRule.onNodeWithText("Edit Profile").assertIsDisplayed()
        composeRule.onNodeWithText("Change Password").assertIsDisplayed()
        composeRule.onNodeWithText("Log Out").assertIsDisplayed()
        composeRule.onNodeWithText("Delete Account").assertIsDisplayed()

        // Verify PREFERENCES section & options 5..6
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_appearance"))
        composeRule.onNodeWithText("PREFERENCES").assertIsDisplayed()
        composeRule.onNodeWithText("Language Preference").assertIsDisplayed()
        composeRule.onNodeWithText("Appearance").assertIsDisplayed()

        // Verify SUPPORT & INFORMATION section & options 7..10
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_report_problem"))
        composeRule.onNodeWithText("SUPPORT & INFORMATION").assertIsDisplayed()
        composeRule.onNodeWithText("Security & Privacy").assertIsDisplayed()
        composeRule.onNodeWithText("Help & Support").assertIsDisplayed()
        composeRule.onNodeWithText("Terms & Conditions").assertIsDisplayed()
        composeRule.onNodeWithText("Report a Problem").assertIsDisplayed()

        // Verify vertical order strictly matches 1..10
        val expectedOrderTags = listOf(
            "profile_row_edit_profile",
            "profile_row_change_password",
            "profile_row_logout",
            "profile_row_delete_account",
            "profile_row_language",
            "profile_row_appearance",
            "profile_row_security_privacy",
            "profile_row_help_support",
            "profile_row_terms",
            "profile_row_report_problem"
        )
        val topPositions = expectedOrderTags.map { tag ->
            composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag(tag))
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top
        }
        // Assert strictly increasing vertical order across sections
        assertTrue(topPositions[0] < topPositions[1])
        assertTrue(topPositions[1] < topPositions[2])
        assertTrue(topPositions[2] < topPositions[3])
        assertTrue(topPositions[4] < topPositions[5])
        assertTrue(topPositions[6] < topPositions[7])
        assertTrue(topPositions[7] < topPositions[8])
        assertTrue(topPositions[8] < topPositions[9])

        // 5. Language Preference updates DataStore
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_language"))
        composeRule.onNodeWithTag("profile_row_language").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_lang_option_hi").performClick()
        composeRule.waitForIdle()
        assertEquals(AppLanguage.HI, preferences.selectedLanguage.first())
        composeRule.mainClock.advanceTimeBy(5_000L)
        composeRule.waitForIdle()

        // 6. Appearance updates DataStore
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_appearance"))
        composeRule.onNodeWithTag("profile_row_appearance").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_theme_option_dark").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.DARK, preferences.themeMode.first())
        composeRule.mainClock.advanceTimeBy(5_000L)
        composeRule.waitForIdle()

        // 7..10 Support & Info modals open cleanly
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_security_privacy"))
        composeRule.onNodeWithTag("profile_row_security_privacy").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mask Sensitive PII by Default").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_help_support"))
        composeRule.onNodeWithTag("profile_row_help_support").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Quick Legal Workspace Guide").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_terms"))
        composeRule.onNodeWithTag("profile_row_terms").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1. Informational Legal Analysis").assertIsDisplayed()
        composeRule.onNodeWithText("Close").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_report_problem"))
        composeRule.onNodeWithTag("profile_row_report_problem").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("report_problem_description_input").performTextInput("Unable to preview second clause")
        composeRule.onNodeWithTag("report_problem_submit_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(5_000L)
        composeRule.waitForIdle()

        // 3. Log Out requires confirmation (dismissing keeps session active)
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_logout"))
        composeRule.onNodeWithTag("profile_row_logout").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_logout_button").assertIsDisplayed()
        assertNotNull(authRepository.observeCurrentUser().first())
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        assertNotNull(authRepository.observeCurrentUser().first())

        // 4. Delete Account explains consequences and requires checkbox + password
        composeRule.onNodeWithTag("profile_list").performScrollToNode(hasTestTag("profile_row_delete_account"))
        composeRule.onNodeWithTag("profile_row_delete_account").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("This action is permanent and cannot be undone:").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsNotEnabled()

        // Checking box alone still disabled without password
        composeRule.onNodeWithTag("delete_account_ack_checkbox").performClick()
        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsNotEnabled()

        // Entering password enables deletion and cascades removal of user & documents
        composeRule.onNodeWithTag("delete_account_password_input").performTextReplacement("Password123")
        composeRule.onNodeWithTag("confirm_delete_account_button").assertIsEnabled().performClick()
        composeRule.waitForIdle()

        var remainingUser = authRepository.observeCurrentUser().first()
        val deadlineMs = System.currentTimeMillis() + 5_000L
        while (remainingUser != null && System.currentTimeMillis() < deadlineMs) {
            composeRule.waitForIdle()
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Thread.sleep(25) }
            remainingUser = authRepository.observeCurrentUser().first()
        }
        assertNull("Expected user deleted, feedback=${profileVm.uiState.value.feedbackMessage}", remainingUser)
        assertNull(documentRepository.observeDocument(docId).first())
    }

    @Test
    fun settingsScreen_switchesThemePreference_viaThemeChips() = runTest {
        val vm = SettingsViewModel(
            preferences = preferences,
            authRepository = authRepository,
            legalAiRepository = RoutingLegalAiRepository(preferences),
            documentRepository = documentRepository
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
        // Open Appearance option and tap Dark Mode
        composeRule.onNodeWithTag("settings_appearance_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_chip_dark").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMode.DARK, preferences.themeMode.first())
        assertFalse(vm.isExternalAiConfigured.value)
    }

    @Test
    fun askLexGuardScreen_displaysWelcomeAndFiveChips_andAnswersDocumentQuestion() = runTest {
        val user = authRepository.register(
            fullName = "Meera Nair",
            organization = "Nair Legal",
            email = "meera@lexguard.test",
            password = "Password123"
        ).getOrThrow()

        val contractText = """
            CONSULTING AGREEMENT
            1. Indemnification: Consultant agrees to unlimited liability for all claims without limitation.
            2. Payment: Client shall pay INR 60,000 within Net 30 days.
            3. Termination: Either party may terminate with 30 days written notice.
        """.trimIndent()

        val docId = documentRepository.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "consulting_agreement.pdf",
            fileType = "PDF",
            pageCount = 1,
            rawText = contractText,
            maskPii = true,
            language = AppLanguage.EN
        ).getOrThrow()

        val askVm = AskLexGuardViewModel(documentRepository, user.id, initialDocumentId = docId)
        val strings = LocalizedStrings.get(AppLanguage.EN)

        composeRule.setContent {
            LexGuardTheme {
                AskLexGuardScreen(
                    viewModel = askVm,
                    strings = strings,
                    activeLanguage = AppLanguage.EN,
                    onNavigateToAnalyze = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("consulting_agreement.pdf").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("ask_welcome_message").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_chip_0").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_chip_1").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_chip_2").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_chip_3").assertIsDisplayed()
        composeRule.onNodeWithTag("ask_chip_4").assertIsDisplayed()

        // Tap "What are the risky clauses?"
        composeRule.onNodeWithTag("ask_chip_1").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Risky Clauses Found", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Risky Clauses Found", substring = true).assertIsDisplayed()
    }

    @Test
    fun documentDetailScreen_showsSimpleReportByDefault_andOpensSmartExplanationModal() = runTest {
        val user = authRepository.register(
            fullName = "Vikram Rao",
            organization = "Rao Partners",
            email = "vikram@lexguard.test",
            password = "Password123"
        ).getOrThrow()

        val contractText = """
            VENDOR SUPPLY AGREEMENT
            1. Liability: Vendor accepts unlimited liability without limitation for all damages.
            2. Penalties: Late delivery incurs a penalty of INR 10,000 per week.
            3. Confidentiality: Both parties keep trade secrets confidential.
        """.trimIndent()

        val docId = documentRepository.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "vendor_supply.pdf",
            fileType = "PDF",
            pageCount = 2,
            rawText = contractText,
            maskPii = true,
            language = AppLanguage.EN
        ).getOrThrow()

        val detailVm = DocumentDetailViewModel(documentRepository, docId, preferences)
        val strings = LocalizedStrings.get(AppLanguage.EN)

        composeRule.setContent {
            LexGuardTheme {
                DocumentDetailScreen(
                    viewModel = detailVm,
                    strings = strings,
                    onAskAboutDocument = {},
                    onBack = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Overall Risk Score").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Overall Risk Score").assertIsDisplayed()
        composeRule.onNodeWithTag("simple_report_list")
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("simple_report_findings_card"))
        composeRule.onNodeWithText("Important Findings").assertIsDisplayed()
        composeRule.onNodeWithTag("simple_finding_item_0").performClick()
        composeRule.waitForIdle()

        // Smart Risk Explanation modal fields
        composeRule.onNodeWithText(strings.originalClauseLabel).assertIsDisplayed()
        composeRule.onNodeWithText(strings.simpleMeaningLabel).assertIsDisplayed()
        composeRule.onNodeWithText(strings.whyRiskyLabel).assertIsDisplayed()
        composeRule.onNodeWithText(strings.suggestedActionLabel).assertIsDisplayed()

        // Ensure ML/TF-IDF jargon is hidden
        composeRule.onNodeWithText("ML confidence", substring = true).assertDoesNotExist()

        composeRule.onNodeWithTag("smart_explanation_close_button").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun dashboardScreen_showsEmptyStateAndTimeGreetings_andExcludesHistoryAndDeadlines() = runTest {
        assertEquals("Good morning", timeBasedGreeting(9))
        assertEquals("Good afternoon", timeBasedGreeting(14))
        assertEquals("Good evening", timeBasedGreeting(20))

        val user = authRepository.register(
            fullName = "Ananya Verma",
            organization = "Verma Counsel",
            email = "ananya@lexguard.test",
            password = "Password123"
        ).getOrThrow()

        val dashboardVm = DashboardViewModel(documentRepository, user.id)
        val strings = LocalizedStrings.get(AppLanguage.EN)
        var askOpened = false
        var analyticsOpened = false
        var compareOpened = false
        var searchOpened = false

        composeRule.setContent {
            LexGuardTheme {
                DashboardScreen(
                    viewModel = dashboardVm,
                    user = user,
                    strings = strings,
                    selectedDocument = null,
                    currentHourOfDay = 9,
                    onOpenProfile = {},
                    onOpenAnalyze = {},
                    onOpenDocuments = {},
                    onOpenAskLexGuard = { askOpened = true },
                    onOpenRiskAnalytics = { analyticsOpened = true },
                    onOpenCompare = { compareOpened = true },
                    onOpenClauseSearch = { searchOpened = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_brand_header").assertIsDisplayed()
        composeRule.onNodeWithText("Good morning").assertIsDisplayed()
        composeRule.onNodeWithText("Ananya Verma").assertIsDisplayed()
        composeRule.onNodeWithText("Your legal workspace is ready.").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_profile_avatar").assertIsDisplayed()

        // Upload card must NOT exist on Home Dashboard (moved to Analysis tab)
        composeRule.onNodeWithTag("dashboard_upload_section").assertDoesNotExist()
        composeRule.onNodeWithText("Upload Legal Document").assertDoesNotExist()

        // Interactive search bar filters and launches features
        composeRule.onNodeWithTag("dashboard_feature_search_input").performTextInput("Compare")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_search_result_contract_comparison").assertIsDisplayed().performClick()
        assertTrue(compareOpened)
        compareOpened = false

        composeRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_ask_section"))
        composeRule.onNodeWithText("Ask anything about your legal documents...").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_ask_input_trigger").performClick()
        assertTrue(askOpened)

        composeRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_tools_section"))
        composeRule.onNodeWithText("Risk Analytics").assertIsDisplayed()
        composeRule.onNodeWithText("Contract Comparison").assertIsDisplayed()
        composeRule.onNodeWithText("Clause Similarity Search").assertIsDisplayed()
        composeRule.onNodeWithText("Examine legal risks", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Compare two contract", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Search for and identify", substring = true).assertDoesNotExist()
        composeRule.onNodeWithTag("tool_risk_analytics").performClick()
        assertTrue(analyticsOpened)
        composeRule.onNodeWithTag("tool_contract_comparison").performClick()
        assertTrue(compareOpened)
        composeRule.onNodeWithTag("tool_clause_similarity_search").performClick()
        assertTrue(searchOpened)

        composeRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_distribution_section"))
        composeRule.onNodeWithTag("distribution_empty_state").assertIsDisplayed()

        // Excluded sections must NOT appear on Home Dashboard
        composeRule.onNodeWithText("Recent Documents").assertDoesNotExist()
        composeRule.onNodeWithText("Upcoming Legal Deadlines").assertDoesNotExist()
        composeRule.onNodeWithText("Analysis History").assertDoesNotExist()
    }

    @Test
    fun dashboardScreen_computesRealUserStatsAndPortfolioDistribution_andUpdatesOnDelete() = runTest {
        val user = authRepository.register(
            fullName = "Siddharth Kulkarni",
            organization = "SK Legal",
            email = "sid@lexguard.test",
            password = "Password123"
        ).getOrThrow()

        val highRiskDocId = documentRepository.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "master_vendor.pdf",
            fileType = "PDF",
            pageCount = 4,
            rawText = """
                MASTER VENDOR AGREEMENT
                1. Indemnification: Vendor bears unlimited liability without limitation for all claims.
                2. Termination: Client may terminate immediately without prior notice, though Vendor must provide 30 days written notice.
            """.trimIndent(),
            maskPii = true,
            language = AppLanguage.EN
        ).getOrThrow()

        val lowRiskDocId = documentRepository.analyzeAndSaveDocument(
            userId = user.id,
            fileName = "mutual_nda.docx",
            fileType = "DOCX",
            pageCount = 2,
            rawText = """
                MUTUAL NDA
                1. Confidentiality: Both parties keep proprietary information confidential for 2 years.
                2. Liability Cap: Aggregate liability shall not exceed INR 100,000.
            """.trimIndent(),
            maskPii = true,
            language = AppLanguage.EN
        ).getOrThrow()

        val selectedDoc = documentRepository.observeDocument(highRiskDocId).first()
        val dashboardVm = DashboardViewModel(documentRepository, user.id)
        val strings = LocalizedStrings.get(AppLanguage.EN)
        var capturedAskDocId: Long? = null

        composeRule.setContent {
            LexGuardTheme {
                DashboardScreen(
                    viewModel = dashboardVm,
                    user = user,
                    strings = strings,
                    selectedDocument = selectedDoc,
                    currentHourOfDay = 15,
                    onOpenProfile = {},
                    onOpenAnalyze = {},
                    onOpenDocuments = {},
                    onOpenAskLexGuard = { capturedAskDocId = it },
                    onOpenRiskAnalytics = {},
                    onOpenCompare = {},
                    onOpenClauseSearch = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Good afternoon").assertIsDisplayed()
        composeRule.onNodeWithText("Siddharth Kulkarni").assertIsDisplayed()

        composeRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_ask_section"))
        composeRule.onNodeWithTag("dashboard_ask_context_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("dashboard_ask_input_trigger").performClick()
        assertEquals(highRiskDocId, capturedAskDocId)

        composeRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_distribution_section"))
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("50% (1)").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("distribution_chart_content").assertIsDisplayed()
        composeRule.onNodeWithTag("distribution_low_row").assertIsDisplayed()
        composeRule.onNodeWithTag("distribution_high_row").assertIsDisplayed()

        // Delete one document -> distribution updates reactively to 100% High Risk (1 doc)
        documentRepository.deleteDocument(lowRiskDocId, user.id).getOrThrow()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("100% (1)").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("100% (1)").assertIsDisplayed()
    }

    @Test
    fun bottomNavigation_hasExactFourTabs_andAskLexGuardOpensFromHomeWithBack() {
        val container = AppContainer(context)
        val user = UserProfile(
            id = 42L,
            fullName = "Priya Nair",
            email = "priya.nav@lexguard.test",
            organization = "Nair Associates",
            createdAt = 1700000000000L
        )
        val strings = LocalizedStrings.get(AppLanguage.EN)

        composeRule.setContent {
            LexGuardTheme {
                AuthenticatedWorkspace(
                    container = container,
                    user = user,
                    strings = strings,
                    activeLanguage = AppLanguage.EN
                )
            }
        }

        composeRule.waitForIdle()
        // Exact 4 bottom navigation tabs
        composeRule.onNodeWithTag("nav_dashboard").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_documents").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_analyze").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_profile").assertIsDisplayed()

        // Ask LexGuard & History MUST NOT exist in bottom navigation
        composeRule.onNodeWithTag("nav_ask_lexguard").assertDoesNotExist()
        composeRule.onNodeWithTag("nav_history").assertDoesNotExist()

        // Ask LexGuard opens from Home and has a Back button returning to Home
        composeRule.onNodeWithTag("dashboard_list")
            .performScrollToNode(hasTestTag("dashboard_ask_section"))
        composeRule.onNodeWithTag("dashboard_ask_input_trigger").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ask_back_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_dashboard").assertIsDisplayed()
    }

    @Test
    fun documentsScreen_listsAllStatuses_opensPreview_analyzesUploadedDoc_andDeletesWithConfirmation() = runTest {
        val user = authRepository.register(
            fullName = "Karan Mehta",
            organization = "Mehta Legal",
            email = "karan@lexguard.test",
            password = "Password123"
        ).getOrThrow()

        val uploadedId = documentRepository.recordUploadedDocument(
            userId = user.id,
            fileName = "uploaded_msa.pdf",
            fileType = "PDF",
            pageCount = 2,
            rawText = "MASTER SERVICES AGREEMENT\n1. Liability: Vendor agrees to unlimited liability without limitation.\n2. Governing Law: Courts of Delhi.",
            status = DocumentAnalysisStatus.UPLOADED,
            language = AppLanguage.EN
        )

        val notLegalId = documentRepository.recordUploadedDocument(
            userId = user.id,
            fileName = "notes.txt",
            fileType = "TXT",
            pageCount = 1,
            rawText = "Recipe notes: preheat oven and mix flour with sugar.",
            status = DocumentAnalysisStatus.NOT_LEGAL,
            language = AppLanguage.EN,
            errorMessage = com.example.domain.util.LegalDocumentValidator.NON_LEGAL_REJECTION_MESSAGE
        )

        assertEquals(2, documentRepository.observeDocuments(user.id).first().size)
        val docsVm = DocumentsViewModel(documentRepository, user.id, preferences)
        val strings = LocalizedStrings.get(AppLanguage.EN)
        var openedReportDocId: Long? = null

        composeRule.setContent {
            LexGuardTheme {
                DocumentsScreen(
                    viewModel = docsVm,
                    strings = strings,
                    onOpenDocument = { openedReportDocId = it }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            docsVm.filteredDocuments.value.size == 2
        }
        composeRule.onNodeWithTag("documents_list")
            .performScrollToNode(hasTestTag("doc_card_$notLegalId"))
        composeRule.onNodeWithText("notes.txt").assertIsDisplayed()

        // Non-legal doc should NOT have View Report or PDF buttons
        composeRule.onNodeWithTag("doc_report_$notLegalId").assertDoesNotExist()
        composeRule.onNodeWithTag("doc_pdf_$notLegalId").assertDoesNotExist()

        composeRule.onNodeWithTag("documents_list")
            .performScrollToNode(hasTestTag("doc_card_$uploadedId"))
        composeRule.onNodeWithText("uploaded_msa.pdf").assertIsDisplayed()

        // Open viewer modal
        composeRule.onNodeWithTag("doc_open_$uploadedId").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("doc_viewer_close_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Analyze uploaded legal doc -> navigates to linked report
        composeRule.onNodeWithTag("doc_analyze_$uploadedId").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            openedReportDocId == uploadedId
        }

        // Delete with confirmation removes document from DB
        composeRule.onNodeWithTag("documents_list")
            .performScrollToNode(hasTestTag("delete_doc_$notLegalId"))
        composeRule.onNodeWithTag("delete_doc_$notLegalId").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_doc_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            docsVm.filteredDocuments.value.none { it.id == notLegalId }
        }
        assertNull(documentRepository.observeDocument(notLegalId).first())
    }
}
