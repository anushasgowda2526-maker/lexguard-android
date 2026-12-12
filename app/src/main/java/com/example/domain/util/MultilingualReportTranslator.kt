package com.example.domain.util

import com.example.domain.i18n.LocalizedStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.Contradiction
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.MissingClause
import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel

data class TranslatedRiskFinding(
    val sourceClause: RiskClause,
    val localizedTitle: String,
    val localizedCategory: String,
    val localizedRiskLabel: String,
    val confidencePercent: Int,
    val originalExcerpt: String,
    val localizedExplanation: String,
    val simpleMeaning: String,
    val whyItMatters: String,
    val localizedRecommendation: String,
    val recommendationTitle: String,
    val recommendationSummary: String,
    val alternativeWording: String,
    val alternativeWordingSummary: String,
    val disclaimer: String,
    val pageReference: String? = null
)

data class TranslatedMissingClause(
    val source: MissingClause,
    val localizedTitle: String,
    val localizedCategory: String,
    val localizedImportanceLabel: String,
    val localizedProblem: String,
    val localizedWhyItMatters: String,
    val localizedAction: String,
    val suggestedWording: String,
    val localizedDisclaimer: String
)

data class TranslatedContradiction(
    val source: Contradiction,
    val localizedSeverityLabel: String,
    val localizedDescription: String,
    val originalClauseA: String,
    val originalClauseB: String
)

data class TranslatedAnalysisReport(
    val sourceDocumentId: Long,
    val fileName: String,
    val fileType: String,
    val pageCount: Int,
    val analyzedAtMillis: Long,
    val reportLanguage: AppLanguage,
    val riskScore: Int,
    val overallRiskLevel: RiskLevel,
    val localizedRiskLevelLabel: String,
    val localizedDocumentCategory: String,
    val localizedScoreExplanation: String,
    val localizedSummary: String,
    val findings: List<TranslatedRiskFinding>,
    val missingClauses: List<TranslatedMissingClause>,
    val contradictions: List<TranslatedContradiction>,
    val practicalRecommendations: List<String>,
    val piiTotalMasked: Int,
    val aadhaarCount: Int,
    val panCount: Int,
    val phoneCount: Int,
    val emailCount: Int,
    val isRuleBased: Boolean,
    val localizedEngineLabel: String
)

/**
 * Translates complete document analysis reports (findings, explanations, plain-language breakdowns,
 * missing clauses, contradictions, practical recommendations, and document summaries) into
 * English, Kannada, Hindi, and Telugu while preserving original risk classifications and verbatim
 * contract clause excerpts.
 */
object MultilingualReportTranslator {

    private val durationRegex = Regex(
        """\b\d{1,4}\s*(?:calendar|business|working)?\s*(?:days?|weeks?|months?|years?|hours?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val dateRegex = Regex(
        """\b(?:\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+\d{1,2}(?:st|nd|rd|th)?,?\s+\d{4})\b""",
        RegexOption.IGNORE_CASE
    )
    private val moneyOrPercentRegex = Regex(
        """(?:(?:INR|Rs\.?|USD|EUR|GBP)\s*[\d,]+(?:\.\d+)?|[₹$€£]\s*[\d,]+(?:\.\d+)?|\b\d+(?:\.\d+)?%)""",
        RegexOption.IGNORE_CASE
    )

    fun translate(doc: DocumentAnalysis, targetLanguage: AppLanguage): TranslatedAnalysisReport {
        val strings = LocalizedStrings.get(targetLanguage)
        val activeText = if (doc.piiMaskingEnabled) doc.maskedText else doc.originalText
        val isIndeterminate = doc.riskScore < 0 || doc.analysisStatus == com.example.domain.model.DocumentAnalysisStatus.UNDETERMINED
        val rawCategory = doc.documentType.ifBlank {
            LegalRiskPredictor.classifyDocumentCategory(doc.fileName, activeText)
        }
        val localizedCategory = translateDocumentCategory(rawCategory, targetLanguage)

        val translatedFindings = doc.clauses.map { clause ->
            translateClause(clause, doc.clauses, targetLanguage, strings.riskLabel(clause.riskLevel))
        }

        val detectedMissing = if (isIndeterminate || !doc.isValidLegalDocument) {
            emptyList()
        } else {
            ClauseRecommendationEngine.detectMissingClauses(activeText, rawCategory)
        }
        val translatedMissing = detectedMissing.map { missing ->
            translateMissingClause(missing, targetLanguage, strings.riskLabel(missing.importance))
        }

        val translatedContradictions = doc.contradictions.map { conflict ->
            translateContradiction(conflict, targetLanguage, strings.riskLabel(conflict.severity))
        }

        val localizedSummary = buildLocalizedSummary(
            doc = doc,
            activeText = activeText,
            findings = translatedFindings,
            language = targetLanguage
        )

        val practicalRecommendations = buildPracticalRecommendations(
            findings = translatedFindings,
            missing = translatedMissing,
            contradictions = translatedContradictions,
            language = targetLanguage
        )

        val localizedEngineLabel = if (doc.isSampleAi) {
            strings.ruleBasedModeValue
        } else {
            strings.cloudAiModeValue
        }

        val localizedRiskLabel = if (isIndeterminate) {
            localizedUnableToDetermine(targetLanguage)
        } else {
            strings.riskLabel(doc.overallRiskLevel)
        }

        return TranslatedAnalysisReport(
            sourceDocumentId = doc.id,
            fileName = doc.fileName,
            fileType = doc.fileType,
            pageCount = doc.pageCount,
            analyzedAtMillis = doc.createdAt,
            reportLanguage = targetLanguage,
            riskScore = doc.riskScore,
            overallRiskLevel = doc.overallRiskLevel,
            localizedRiskLevelLabel = localizedRiskLabel,
            localizedDocumentCategory = localizedCategory,
            localizedScoreExplanation = scoreExplanation(
                level = doc.overallRiskLevel,
                isZeroFindings = translatedFindings.isEmpty() && translatedContradictions.isEmpty(),
                isIndeterminate = isIndeterminate,
                language = targetLanguage
            ),
            localizedSummary = localizedSummary,
            findings = translatedFindings,
            missingClauses = translatedMissing,
            contradictions = translatedContradictions,
            practicalRecommendations = practicalRecommendations,
            piiTotalMasked = doc.totalPiiMasked,
            aadhaarCount = doc.aadhaarCount,
            panCount = doc.panCount,
            phoneCount = doc.phoneCount,
            emailCount = doc.emailCount,
            isRuleBased = doc.isSampleAi,
            localizedEngineLabel = localizedEngineLabel
        )
    }

    fun translateCategory(category: String, language: AppLanguage): String {
        return when (category.trim().lowercase()) {
            "liability" -> when (language) {
                AppLanguage.EN -> "Liability"
                AppLanguage.KN -> "ಹೊಣೆಗಾರಿಕೆ"
                AppLanguage.HI -> "देयता"
                AppLanguage.TE -> "బాధ్యత"
            }
            "termination" -> when (language) {
                AppLanguage.EN -> "Termination"
                AppLanguage.KN -> "ಒಪ್ಪಂದ ರದ್ದತಿ"
                AppLanguage.HI -> "समाप्ति"
                AppLanguage.TE -> "రద్దు నిబంధన"
            }
            "penalties" -> when (language) {
                AppLanguage.EN -> "Penalties"
                AppLanguage.KN -> "ದಂಡಗಳು"
                AppLanguage.HI -> "जुर्माना"
                AppLanguage.TE -> "జరిమానాలు"
            }
            "ip rights" -> when (language) {
                AppLanguage.EN -> "IP Rights"
                AppLanguage.KN -> "ಬೌದ್ಧಿಕ ಆಸ್ತಿ ಹಕ್ಕುಗಳು"
                AppLanguage.HI -> "बौद्धिक संपदा अधिकार"
                AppLanguage.TE -> "మేధో సంపత్తి హక్కులు"
            }
            "deadlines & renewal" -> when (language) {
                AppLanguage.EN -> "Deadlines & Renewal"
                AppLanguage.KN -> "ಗಡುವು ಮತ್ತು ನವೀಕರಣ"
                AppLanguage.HI -> "समय-सीमा और नवीनीकरण"
                AppLanguage.TE -> "గడువులు మరియు పునరుద్ధరణ"
            }
            "restrictive covenant" -> when (language) {
                AppLanguage.EN -> "Restrictive Covenant"
                AppLanguage.KN -> "ನಿರ್ಬಂಧಿತ ಒಪ್ಪಂದ"
                AppLanguage.HI -> "प्रतिबंधात्मक शर्त"
                AppLanguage.TE -> "నియంత్రణ నిబంధన"
            }
            "financial" -> when (language) {
                AppLanguage.EN -> "Financial"
                AppLanguage.KN -> "ಆರ್ಥಿಕ ನಿಯಮಗಳು"
                AppLanguage.HI -> "वित्तीय शर्तें"
                AppLanguage.TE -> "ఆర్థిక నిబంధనలు"
            }
            "privacy" -> when (language) {
                AppLanguage.EN -> "Privacy"
                AppLanguage.KN -> "ಗೌಪ್ಯತೆ"
                AppLanguage.HI -> "गोपनीयता"
                AppLanguage.TE -> "గోప్యత"
            }
            "jurisdiction" -> when (language) {
                AppLanguage.EN -> "Jurisdiction"
                AppLanguage.KN -> "ನ್ಯಾಯವ್ಯಾಪ್ತಿ"
                AppLanguage.HI -> "अधिकार क्षेत्र"
                AppLanguage.TE -> "అధికార పరిధి"
            }
            "obligation" -> when (language) {
                AppLanguage.EN -> "Obligation"
                AppLanguage.KN -> "ಬಾಧ್ಯತೆ"
                AppLanguage.HI -> "दायित्व"
                AppLanguage.TE -> "బాధ్యత"
            }
            else -> category
        }
    }

    fun translateDocumentCategory(rawCategory: String, language: AppLanguage): String {
        return when (rawCategory) {
            "NDA & Confidentiality" -> when (language) {
                AppLanguage.EN -> "NDA & Confidentiality"
                AppLanguage.KN -> "ಗೌಪ್ಯತಾ ಒಪ್ಪಂದ (NDA)"
                AppLanguage.HI -> "गोपनीयता समझौता (NDA)"
                AppLanguage.TE -> "గోప్యతా ఒప్పందం (NDA)"
            }
            "Employment & HR" -> when (language) {
                AppLanguage.EN -> "Employment & HR"
                AppLanguage.KN -> "ಉದ್ಯೋಗ ಮತ್ತು ಮಾನವ ಸಂಪನ್ಮೂಲ"
                AppLanguage.HI -> "रोज़गार और मानव संसाधन"
                AppLanguage.TE -> "ఉద్యోగం మరియు మానవ వనరులు"
            }
            "Lease & Property" -> when (language) {
                AppLanguage.EN -> "Lease & Property"
                AppLanguage.KN -> "ಬಾಡಿಗೆ ಮತ್ತು ಆಸ್ತಿ ಒಪ್ಪಂದ"
                AppLanguage.HI -> "पट्टा और संपत्ति समझौता"
                AppLanguage.TE -> "లీజు మరియు ఆస్తి ఒప్పందం"
            }
            "Vendor & Supply" -> when (language) {
                AppLanguage.EN -> "Vendor & Supply"
                AppLanguage.KN -> "ಮಾರಾಟಗಾರ ಮತ್ತು ಪೂರೈಕೆ ಒಪ್ಪಂದ"
                AppLanguage.HI -> "विक्रेता और आपूर्ति समझौता"
                AppLanguage.TE -> "విక్రేత మరియు సరఫరా ఒప్పందం"
            }
            "Service Agreement" -> when (language) {
                AppLanguage.EN -> "Service Agreement"
                AppLanguage.KN -> "ಸೇವಾ ಒಪ್ಪಂದ"
                AppLanguage.HI -> "सेवा समझौता"
                AppLanguage.TE -> "సేవా ఒప్పందం"
            }
            "Software & IP License" -> when (language) {
                AppLanguage.EN -> "Software & IP License"
                AppLanguage.KN -> "ಸಾಫ್ಟ್‌ವೇರ್ ಮತ್ತು ಬೌದ್ಧಿಕ ಆಸ್ತಿ ಪರವಾನಗಿ"
                AppLanguage.HI -> "सॉफ्टवेयर और बौद्धिक संपदा लाइसेंस"
                AppLanguage.TE -> "సాఫ్ట్‌వేర్ మరియు మేధో సంపత్తి లైసెన్స్"
            }
            "Loan & Financial" -> when (language) {
                AppLanguage.EN -> "Loan & Financial"
                AppLanguage.KN -> "ಸಾಲ ಮತ್ತು ಹಣಕಾಸು ಒಪ್ಪಂದ"
                AppLanguage.HI -> "ऋण और वित्तीय समझौता"
                AppLanguage.TE -> "రుణం మరియు ఆర్థిక ఒప్పందం"
            }
            LegalDocumentValidator.UNABLE_TO_DETERMINE -> localizedUnableToDetermine(language)
            else -> when (language) {
                AppLanguage.EN -> "General Legal Agreement"
                AppLanguage.KN -> "ಸಾಮಾನ್ಯ ಕಾನೂನು ಒಪ್ಪಂದ"
                AppLanguage.HI -> "सामान्य कानूनी समझौता"
                AppLanguage.TE -> "సాధారణ న్యాయ ఒప్పందం"
            }
        }
    }

    fun localizedUnableToDetermine(language: AppLanguage): String = when (language) {
        AppLanguage.EN -> LegalDocumentValidator.UNABLE_TO_DETERMINE
        AppLanguage.KN -> "ನಿರ್ಧರಿಸಲು ಸಾಧ್ಯವಾಗುತ್ತಿಲ್ಲ"
        AppLanguage.HI -> "निर्धारित करने में असमर्थ"
        AppLanguage.TE -> "నిర్ధారించడం సాధ్యం కాలేదు"
    }

    private fun scoreExplanation(
        level: RiskLevel,
        isZeroFindings: Boolean,
        isIndeterminate: Boolean,
        language: AppLanguage
    ): String = when {
        isIndeterminate -> when (language) {
            AppLanguage.EN -> "Unable to determine a reliable risk score from the available text. Upload the complete legal document for a thorough review."
            AppLanguage.KN -> "ಲಭ್ಯವಿರುವ ಪಠ್ಯದಿಂದ ನಿಖರವಾದ ಅಪಾಯದ ಅಂಕವನ್ನು ನಿರ್ಧರಿಸಲು ಸಾಧ್ಯವಾಗಲಿಲ್ಲ. ಸಂಪೂರ್ಣ ಕಾನೂನು ದಾಖಲೆಯನ್ನು ಅಪ್‌ಲೋಡ್ ಮಾಡಿ."
            AppLanguage.HI -> "उपलब्ध पाठ से विश्वसनीय जोखिम स्कोर निर्धारित करने में असमर्थ। संपूर्ण कानूनी दस्तावेज़ अपलोड करें।"
            AppLanguage.TE -> "అందుబాటులో ఉన్న పాఠ్యం నుండి ఖచ్చితమైన ప్రమాద స్కోర్‌ను నిర్ధారించడం సాధ్యం కాలేదు. పూర్తి న్యాయ పత్రాన్ని అప్‌లోడ్ చేయండి."
        }
        level == RiskLevel.LOW && isZeroFindings -> when (language) {
            AppLanguage.EN -> "${LegalDocumentValidator.ZERO_RISKS_NOTICE} Review key dates and party obligations carefully with qualified legal counsel before relying on it."
            AppLanguage.KN -> "ವಿಶ್ಲೇಷಿಸಿದ ಪಠ್ಯದಲ್ಲಿ ಯಾವುದೇ ನಿರ್ದಿಷ್ಟ ಅಪಾಯಗಳು ಗುರುತಿಸಲ್ಪಟ್ಟಿಲ್ಲ. ಮುಖ್ಯ ದಿನಾಂಕಗಳು ಮತ್ತು ನಿಯಮಗಳನ್ನು ಅರ್ಹ ವಕೀಲರೊಂದಿಗೆ ಪರಿಶೀಲಿಸಿ."
            AppLanguage.HI -> "विश्लेषित सामग्री में कोई विशिष्ट जोखिम नहीं पाया गया। मुख्य तिथियों और शर्तों की पुष्टि योग्य कानूनी सलाहकार से करें।"
            AppLanguage.TE -> "విశ్లేషించిన పాఠ్యంలో నిర్దిష్ట ప్రమాదాలు ఏవీ గుర్తించబడలేదు. ముఖ్య తేదీలు మరియు నిబంధనలను అర్హత గల న్యాయ సలహాదారుతో ధృవీకరించండి."
        }
        level == RiskLevel.HIGH -> when (language) {
            AppLanguage.EN -> "High risk detected — review the flagged clauses below and negotiate safer limits before signing."
            AppLanguage.KN -> "ಹೆಚ್ಚಿನ ಅಪಾಯ ಕಂಡುಬಂದಿದೆ — ಸಹಿ ಮಾಡುವ ಮೊದಲು ಕೆಳಗಿನ ಅಪಾಯಕಾರಿ ಷರತ್ತುಗಳನ್ನು ಪರಿಶೀಲಿಸಿ ಸುರಕ್ಷಿತ ಮಿತಿಗಳನ್ನು ನಿಗದಿಪಡಿಸಿ."
            AppLanguage.HI -> "उच्च जोखिम पाया गया — हस्ताक्षर करने से पहले नीचे चिह्नित खंडों की समीक्षा करें और सुरक्षित सीमाओं पर बातचीत करें।"
            AppLanguage.TE -> "అధిక ప్రమాదం గుర్తించబడింది — సంతకం చేసే ముందు దిగువ గుర్తించిన నిబంధనలను సమీక్షించి సురక్షిత పరిమితులను చర్చించండి."
        }
        level == RiskLevel.MEDIUM -> when (language) {
            AppLanguage.EN -> "Moderate risk — a few terms need clarification or tighter deadlines before you sign."
            AppLanguage.KN -> "ಮಧ್ಯಮ ಅಪಾಯ — ಸಹಿ ಮಾಡುವ ಮೊದಲು ಕೆಲವು ನಿಯಮಗಳಿಗೆ ಸ್ಪಷ್ಟನೆ ಅಥವಾ ಸಮತೋಲಿತ ಗಡುವು ಅಗತ್ಯವಿದೆ."
            AppLanguage.HI -> "मध्यम जोखिम — हस्ताक्षर करने से पहले कुछ शर्तों में स्पष्टता या संतुलित समय-सीमा की आवश्यकता है।"
            AppLanguage.TE -> "మధ్యస్థ ప్రమాదం — సంతకం చేసే ముందు కొన్ని నిబంధనలకు స్పష్టత లేదా సమతుల్య గడువులు అవసరం."
        }
        else -> when (language) {
            AppLanguage.EN -> "Low risk — only standard or minor obligations were noted in the analysed text."
            AppLanguage.KN -> "ಕಡಿಮೆ ಅಪಾಯ — ವಿಶ್ಲೇಷಿಸಿದ ಪಠ್ಯದಲ್ಲಿ ಸಾಮಾನ್ಯ ಅಥವಾ ಸಣ್ಣ ಬಾಧ್ಯತೆಗಳು ಮಾತ್ರ ಕಂಡುಬಂದಿವೆ."
            AppLanguage.HI -> "कम जोखिम — विश्लेषित पाठ में केवल सामान्य या हल्के दायित्व चिह्नित किए गए हैं।"
            AppLanguage.TE -> "తక్కువ ప్రమాదం — విశ్లేషించిన పాఠ్యంలో సాధారణ లేదా స్వల్ప బాధ్యతలు మాత్రమే గుర్తించబడ్డాయి."
        }
    }

    private enum class ClauseKind {
        LIABILITY,
        TERMINATION,
        PENALTY,
        IP,
        RENEWAL_DEADLINE,
        NON_COMPETE,
        PAYMENT,
        CONFIDENTIALITY,
        JURISDICTION,
        OBLIGATION
    }

    private fun resolveClauseKind(clause: RiskClause): ClauseKind {
        val cat = clause.category.lowercase()
        val title = clause.clauseTitle.lowercase()
        return when {
            cat.contains("liability") || title.contains("indemnif") || title.contains("liability") -> ClauseKind.LIABILITY
            cat.contains("termination") || title.contains("termination") -> ClauseKind.TERMINATION
            cat.contains("penalt") || title.contains("penalt") || title.contains("late fee") -> ClauseKind.PENALTY
            cat.contains("ip") || title.contains("intellectual property") -> ClauseKind.IP
            cat.contains("deadline") || cat.contains("renewal") || title.contains("renewal") -> ClauseKind.RENEWAL_DEADLINE
            cat.contains("restrictive") || title.contains("non-compete") || title.contains("exclusivity") -> ClauseKind.NON_COMPETE
            cat.contains("financial") || title.contains("payment") -> ClauseKind.PAYMENT
            cat.contains("privacy") || title.contains("confidential") -> ClauseKind.CONFIDENTIALITY
            cat.contains("jurisdiction") || title.contains("governing law") -> ClauseKind.JURISDICTION
            else -> ClauseKind.OBLIGATION
        }
    }

    private fun translateClause(
        clause: RiskClause,
        allClauses: List<RiskClause>,
        language: AppLanguage,
        localizedRiskLabel: String
    ): TranslatedRiskFinding {
        val kind = resolveClauseKind(clause)
        val lower = clause.clauseExcerpt.lowercase()
        val evidence = extractEvidenceTokens(clause.clauseExcerpt)
        val confidence = LegalRiskPredictor.predictClauseRisk(clause, allClauses).confidencePercent
        val localizedCategory = translateCategory(clause.category, language)
        val recommendation = ClauseRecommendationEngine.recommendForClause(clause)

        val localizedTitle = translateClauseTitle(kind, clause.clauseTitle, language)
        val localizedExplanation = translateClauseExplanation(kind, lower, evidence, clause, language)
        val simpleMeaning = translateSimpleMeaning(kind, lower, clause, language)
        val whyItMatters = translateWhyItMatters(clause.riskLevel, language)
        val localizedRec = translateClauseRecommendationText(kind, clause.recommendation, language)
        val (recTitle, recSummary, altWordingNote, disclaimer) = translateRecommendationDetail(
            kind = kind,
            fallback = recommendation,
            language = language
        )

        val pageWord = LocalizedStrings.get(language).pdfPageWord
        val refParts = listOfNotNull(
            clause.pageNumber?.let { "$pageWord $it" },
            clause.sectionRef
        )
        val pageRefText = refParts.joinToString(", ").ifBlank { null }

        return TranslatedRiskFinding(
            sourceClause = clause,
            localizedTitle = localizedTitle,
            localizedCategory = localizedCategory,
            localizedRiskLabel = localizedRiskLabel,
            confidencePercent = confidence,
            originalExcerpt = clause.clauseExcerpt,
            localizedExplanation = localizedExplanation,
            simpleMeaning = simpleMeaning,
            whyItMatters = whyItMatters,
            localizedRecommendation = localizedRec,
            recommendationTitle = recTitle,
            recommendationSummary = recSummary,
            alternativeWording = recommendation.alternativeWording,
            alternativeWordingSummary = altWordingNote,
            disclaimer = disclaimer,
            pageReference = pageRefText
        )
    }

    private fun translateClauseTitle(kind: ClauseKind, originalTitle: String, language: AppLanguage): String {
        return when (kind) {
            ClauseKind.LIABILITY -> when (language) {
                AppLanguage.EN -> "Indemnification & Liability Exposure"
                AppLanguage.KN -> "ನಷ್ಟಪರಿಹಾರ ಮತ್ತು ಹೊಣೆಗಾರಿಕೆ ಅಪಾಯ"
                AppLanguage.HI -> "क्षतिपूर्ति और देयता जोखिम"
                AppLanguage.TE -> "నష్టపరిహారం మరియు బాధ్యత ప్రమాదం"
            }
            ClauseKind.TERMINATION -> when (language) {
                AppLanguage.EN -> "Termination & Notice Conditions"
                AppLanguage.KN -> "ಒಪ್ಪಂದ ರದ್ದತಿ ಮತ್ತು ನೋಟಿಸ್ ನಿಯಮಗಳು"
                AppLanguage.HI -> "समाप्ति और नोटिस शर्तें"
                AppLanguage.TE -> "ఒప్పంద రద్దు మరియు నోటీసు నిబంధనలు"
            }
            ClauseKind.PENALTY -> when (language) {
                AppLanguage.EN -> "Penalties, Late Fees & Liquidated Damages"
                AppLanguage.KN -> "ದಂಡಗಳು, ವಿಳಂಬ ಶುಲ್ಕ ಮತ್ತು ನಷ್ಟದ ಮೊತ್ತ"
                AppLanguage.HI -> "जुर्माना, विलंब शुल्क और हर्जाना"
                AppLanguage.TE -> "జరిమానాలు, ఆలస్య రుసుము మరియు నష్టపరిహారం"
            }
            ClauseKind.IP -> when (language) {
                AppLanguage.EN -> "Intellectual Property Assignment & Licensing"
                AppLanguage.KN -> "ಬೌದ್ಧಿಕ ಆಸ್ತಿ ಹಕ್ಕು ವರ್ಗಾವಣೆ ಮತ್ತು ಪರವಾನಗಿ"
                AppLanguage.HI -> "बौद्धिक संपदा हस्तांतरण और लाइसेंसिंग"
                AppLanguage.TE -> "మేధో సంపత్తి బదిలీ మరియు లైసెన్సింగ్"
            }
            ClauseKind.RENEWAL_DEADLINE -> when (language) {
                AppLanguage.EN -> "Deadlines, Lock-In & Renewal Schedule"
                AppLanguage.KN -> "ಗಡುವುಗಳು, ಲಾಕ್-ಇನ್ ಮತ್ತು ನವೀಕರಣ ವೇಳಾಪಟ್ಟಿ"
                AppLanguage.HI -> "समय-सीमा, लॉक-इन और नवीनीकरण अनुसूची"
                AppLanguage.TE -> "గడువులు, లాక్-ఇన్ మరియు పునరుద్ధరణ షెడ్యూల్"
            }
            ClauseKind.NON_COMPETE -> when (language) {
                AppLanguage.EN -> "Non-Compete & Exclusivity Covenant"
                AppLanguage.KN -> "ಸ್ಪರ್ಧಾ-ನಿಷೇಧ ಮತ್ತು ವಿಶೇಷ ಒಪ್ಪಂದ"
                AppLanguage.HI -> "गैर-प्रतिस्पर्धा और विशिष्टता शर्त"
                AppLanguage.TE -> "నాన్-కంపీట్ మరియు ప్రత్యేకత నిబంధన"
            }
            ClauseKind.PAYMENT -> when (language) {
                AppLanguage.EN -> "Payment & Financial Obligations"
                AppLanguage.KN -> "ಪಾವತಿ ಮತ್ತು ಆರ್ಥಿಕ ಬಾಧ್ಯತೆಗಳು"
                AppLanguage.HI -> "भुगतान और वित्तीय दायित्व"
                AppLanguage.TE -> "చెల్లింపు మరియు ఆర్థిక బాధ్యతలు"
            }
            ClauseKind.CONFIDENTIALITY -> when (language) {
                AppLanguage.EN -> "Confidentiality & Data Protection"
                AppLanguage.KN -> "ಗೌಪ್ಯತೆ ಮತ್ತು ದತ್ತಾಂಶ ರಕ್ಷಣೆ"
                AppLanguage.HI -> "गोपनीयता और डेटा सुरक्षा"
                AppLanguage.TE -> "గోప్యత మరియు డేటా రక్షణ"
            }
            ClauseKind.JURISDICTION -> when (language) {
                AppLanguage.EN -> "Governing Law & Dispute Resolution"
                AppLanguage.KN -> "ಅನ್ವಯವಾಗುವ ಕಾನೂನು ಮತ್ತು ವಿವಾದ ಇತ್ಯರ್ಥ"
                AppLanguage.HI -> "लागू कानून और विवाद समाधान"
                AppLanguage.TE -> "వర్తించే చట్టం మరియు వివాద పరిష్కారం"
            }
            ClauseKind.OBLIGATION -> when (language) {
                AppLanguage.EN -> if (originalTitle.isNotBlank()) originalTitle else "Contractual Obligation"
                AppLanguage.KN -> "ಒಪ್ಪಂದದ ಬದ್ಧತೆ"
                AppLanguage.HI -> "संविदात्मक दायित्व"
                AppLanguage.TE -> "ఒప్పంద బాధ్యత"
            }
        }
    }

    private fun translateClauseExplanation(
        kind: ClauseKind,
        excerptLower: String,
        evidence: List<String>,
        clause: RiskClause,
        language: AppLanguage
    ): String {
        val figures = evidence.joinToString(", ")
        val isUnlimited = excerptLower.contains("unlimited") || excerptLower.contains("uncapped") ||
            excerptLower.contains("without limitation") || excerptLower.contains("all claims") ||
            excerptLower.contains("consequential")
        val isCapped = excerptLower.contains("shall not exceed") || excerptLower.contains("limited to") ||
            excerptLower.contains("liability cap") || excerptLower.contains("capped at")
        val isImmediate = excerptLower.contains("immediate") || excerptLower.contains("without prior notice") ||
            excerptLower.contains("without cause") || excerptLower.contains("sole discretion")
        val hasNoticeCure = excerptLower.contains("30 days") || excerptLower.contains("60 days") ||
            excerptLower.contains("90 days") || excerptLower.contains("cure period")

        return when (kind) {
            ClauseKind.LIABILITY -> {
                val base = when {
                    isUnlimited -> when (language) {
                        AppLanguage.EN -> "Detected uncapped or broad indemnification language exposing a party to disproportionate financial liability."
                        AppLanguage.KN -> "ಮಿತಿರಹಿತ ಅಥವಾ ಅತಿಯಾದ ನಷ್ಟಪರಿಹಾರ ಭಾಷೆ ಕಂಡುಬಂದಿದ್ದು, ಇದು ಅಸಮತೋಲಿತ ಆರ್ಥಿಕ ಹೊಣೆಗಾರಿಕೆಗೆ ಕಾರಣವಾಗಬಹುದು."
                        AppLanguage.HI -> "असीमित या व्यापक क्षतिपूर्ति की भाषा पाई गई है, जिससे एक पक्ष पर अत्यधिक वित्तीय देयता का जोखिम आ सकता है।"
                        AppLanguage.TE -> "అపరిమిత లేదా విస్తృతమైన నష్టపరిహార నిబంధన గుర్తించబడింది, ఇది అధిక ఆర్థిక బాధ్యతకు దారితీయవచ్చు."
                    }
                    isCapped -> when (language) {
                        AppLanguage.EN -> "Liability or indemnity clause includes an explicit cap or limitation wording; confirm mutual carve-outs."
                        AppLanguage.KN -> "ಹೊಣೆಗಾರಿಕೆ ಷರತ್ತಿನಲ್ಲಿ ಸ್ಪಷ್ಟ ಮಿತಿ ನಿಗದಿಪಡಿಸಲಾಗಿದೆ; ಪರಸ್ಪರ ವಿನಾಯಿತಿಗಳನ್ನು ದೃಢೀಕರಿಸಿ."
                        AppLanguage.HI -> "देयता खंड में स्पष्ट सीमा निर्धारित की गई है; कृपया पारस्परिक अपवादों की पुष्टि करें।"
                        AppLanguage.TE -> "బాధ్యత నిబంధనలో స్పష్టమైన పరిమితి ఉంది; పరస్పర మినహాయింపులను నిర్ధారించండి."
                    }
                    else -> when (language) {
                        AppLanguage.EN -> "Imposes indemnification or liability responsibility on a party; confirm aggregate caps and exclusion of indirect damages."
                        AppLanguage.KN -> "ಒಬ್ಬ ಪಕ್ಷದ ಮೇಲೆ ನಷ್ಟಪರಿಹಾರ ಅಥವಾ ಹೊಣೆಗಾರಿಕೆಯನ್ನು ವಿಧಿಸುತ್ತದೆ; ಗರಿಷ್ಠ ಮಿತಿ ಮತ್ತು ಪರೋಕ್ಷ ನಷ್ಟದ ವಿನಾಯಿತಿಯನ್ನು ಪರಿಶೀಲಿಸಿ."
                        AppLanguage.HI -> "एक पक्ष पर क्षतिपूर्ति या देयता का दायित्व लागू करता है; कुल सीमा और अप्रत्यक्ष नुकसान के अपवाद की पुष्टि करें।"
                        AppLanguage.TE -> "ఒక పక్షంపై నష్టపరిహారం లేదా బాధ్యతను విధిస్తుంది; గరిష్ట పరిమితి మరియు పరోక్ష నష్టాల మినహాయింపును తనిఖీ చేయండి."
                    }
                }
                appendEvidenceSuffix(base, figures, language)
            }

            ClauseKind.TERMINATION -> {
                val base = when {
                    isImmediate -> when (language) {
                        AppLanguage.EN -> "Allows unilateral or immediate termination with minimal or zero advance notice, creating high continuity risk."
                        AppLanguage.KN -> "ಕನಿಷ್ಠ ಅಥವಾ ಯಾವುದೇ ಮುಂಚಿತ ನೋಟಿಸ್ ಇಲ್ಲದೆ ಏಕಪಕ್ಷೀಯವಾಗಿ ತಕ್ಷಣ ಒಪ್ಪಂದವನ್ನು ರದ್ದುಗೊಳಿಸಲು ಅವಕಾಶ ನೀಡುತ್ತದೆ."
                        AppLanguage.HI -> "कम या बिना पूर्व सूचना के एकतरफा या तत्काल समाप्ति की अनुमति देता है, जिससे कार्य की निरंतरता पर उच्च जोखिम आता है।"
                        AppLanguage.TE -> "ముందస్తు నోటీసు లేకుండా లేదా ఏకపక్షంగా తక్షణమే ఒప్పందాన్ని రద్దు చేసే అవకాశం కల్పిస్తుంది, ఇది అధిక అంతరాయ ప్రమాదం."
                    }
                    hasNoticeCure -> when (language) {
                        AppLanguage.EN -> "Termination clause defines notice or cure mechanics; verify balanced exit rights and payment for completed milestones."
                        AppLanguage.KN -> "ಒಪ್ಪಂದ ರದ್ದತಿ ಷರತ್ತು ನೋಟಿಸ್ ಮತ್ತು ತಿದ್ದುಪಡಿ ಅವಧಿಯನ್ನು ವಿವರಿಸುತ್ತದೆ; ಸಮತೋಲಿತ ಹಕ್ಕುಗಳು ಮತ್ತು ಪೂರ್ಣಗೊಂಡ ಕೆಲಸದ ಪಾವತಿಯನ್ನು ಖಚಿತಪಡಿಸಿ."
                        AppLanguage.HI -> "समाप्ति खंड में नोटिस या सुधार अवधि परिभाषित है; संतुलित अधिकारों और पूर्ण कार्य के भुगतान की पुष्टि करें।"
                        AppLanguage.TE -> "రద్దు నిబంధన నోటీసు మరియు సవరణ వ్యవధిని పేర్కొంటుంది; సమతుల్య హక్కులు మరియు పూర్తయిన పనికి చెల్లింపును నిర్ధారించండి."
                    }
                    else -> when (language) {
                        AppLanguage.EN -> "Establishes termination conditions and exit rights; confirm symmetrical notice periods and milestone settlement."
                        AppLanguage.KN -> "ಒಪ್ಪಂದ ರದ್ದತಿ ನಿಯಮಗಳು ಮತ್ತು ನಿರ್ಗಮನ ಹಕ್ಕುಗಳನ್ನು ನಿಗದಿಪಡಿಸುತ್ತದೆ; ಸಮಾನ ನೋಟಿಸ್ ಅವಧಿಯನ್ನು ಪರಿಶೀಲಿಸಿ."
                        AppLanguage.HI -> "समाप्ति शर्तें और निकास अधिकार तय करता है; समान नोटिस अवधि और बकाया भुगतान की पुष्टि करें।"
                        AppLanguage.TE -> "రద్దు షరతులు మరియు నిష్క్రమణ హక్కులను నిర్దేశిస్తుంది; సమాన నోటీసు వ్యవధిని తనిఖీ చేయండి."
                    }
                }
                appendEvidenceSuffix(base, figures, language)
            }

            ClauseKind.PENALTY -> {
                val severe = excerptLower.contains("forfeit") || excerptLower.contains("compound") ||
                    excerptLower.contains("daily penalty") || excerptLower.contains("100%")
                val base = if (severe) {
                    when (language) {
                        AppLanguage.EN -> "Contains severe forfeiture or compounding financial penalty terms upon delay or default."
                        AppLanguage.KN -> "ವಿಳಂಬ ಅಥವಾ ಲೋಪದ ಸಂದರ್ಭದಲ್ಲಿ ಕಠಿಣ ಜಪ್ತಿ ಅಥವಾ ಸಂಚಿತ ಆರ್ಥಿಕ ದಂಡದ ನಿಯಮಗಳನ್ನು ಒಳಗೊಂಡಿದೆ."
                        AppLanguage.HI -> "देरी या चूक होने पर कठोर जब्ती या चक्रवृद्धि वित्तीय जुर्माने की शर्तें शामिल हैं।"
                        AppLanguage.TE -> "ఆలస్యం లేదా లోపం జరిగితే కఠిన జప్తు లేదా పెరిగే ఆర్థిక జరిమానా నిబంధనలను కలిగి ఉంది."
                    }
                } else {
                    when (language) {
                        AppLanguage.EN -> "Specifies financial penalties, late interest, or liquidated damages for non-performance or delayed payment."
                        AppLanguage.KN -> "ಕಾರ್ಯವಿಳಂಬ ಅಥವಾ ತಡವಾದ ಪಾವತಿಗೆ ಆರ್ಥಿಕ ದಂಡ, ಬಡ್ಡಿ ಅಥವಾ ನಿಗದಿತ ನಷ್ಟಪರಿಹಾರವನ್ನು ವಿಧಿಸುತ್ತದೆ."
                        AppLanguage.HI -> "देरी या भुगतान में विलंब के लिए वित्तीय जुर्माना, ब्याज या पूर्व-निर्धारित हर्जाना तय करता है।"
                        AppLanguage.TE -> "ఆలస్యం లేదా చెల్లింపు ఆలస్యానికి ఆర్థిక జరిమానా, వడ్డీ లేదా నష్టపరిహారాన్ని పేర్కొంటుంది."
                    }
                }
                appendEvidenceSuffix(base, figures, language)
            }

            ClauseKind.IP -> {
                val broadIp = excerptLower.contains("irrevocable") || excerptLower.contains("all intellectual property") ||
                    excerptLower.contains("work made for hire") || excerptLower.contains("perpetual worldwide")
                val hasCarveout = excerptLower.contains("pre-existing ip") || excerptLower.contains("background ip") ||
                    excerptLower.contains("upon full payment")
                when {
                    broadIp && !hasCarveout -> when (language) {
                        AppLanguage.EN -> "Transfers broad or perpetual intellectual property ownership without carving out pre-existing tools or conditioning transfer on full payment."
                        AppLanguage.KN -> "ಪೂರ್ವ-ಅಸ್ತಿತ್ವದ ಪರಿಕರಗಳನ್ನು ಹೊರತುಪಡಿಸದೆ ಅಥವಾ ಪೂರ್ಣ ಪಾವತಿಗೆ ಒಳಪಡಿಸದೆ ವ್ಯಾಪಕ ಅಥವಾ ಶಾಶ್ವತ ಬೌದ್ಧಿಕ ಆಸ್ತಿ ಹಕ್ಕುಗಳನ್ನು ವರ್ಗಾಯಿಸುತ್ತದೆ."
                        AppLanguage.HI -> "पहले से मौजूद टूल्स को अलग रखे बिना या पूर्ण भुगतान की शर्त के बिना व्यापक या स्थायी बौद्धिक संपदा स्वामित्व हस्तांतरित करता है।"
                        AppLanguage.TE -> "ముందుగా ఉన్న సాధనాలను మినహాయించకుండా లేదా పూర్తి చెల్లింపు షరతు లేకుండా విస్తృత మేధో సంపత్తి హక్కులను బదిలీ చేస్తుంది."
                    }
                    hasCarveout -> when (language) {
                        AppLanguage.EN -> "Addresses intellectual property ownership with background IP carve-outs or payment conditions; confirm licensing scope."
                        AppLanguage.KN -> "ಪೂರ್ವ-ಅಸ್ತಿತ್ವದ IP ರಕ್ಷಣೆ ಅಥವಾ ಪಾವತಿ ಷರತ್ತುಗಳೊಂದಿಗೆ ಬೌದ್ಧಿಕ ಆಸ್ತಿ ಮಾಲೀಕತ್ವವನ್ನು ವಿವರಿಸುತ್ತದೆ; ಪರವಾನಗಿ ವ್ಯಾಪ್ತಿಯನ್ನು ಖಚಿತಪಡಿಸಿ."
                        AppLanguage.HI -> "पृष्ठभूमि IP अपवादों या भुगतान शर्तों के साथ बौद्धिक संपदा स्वामित्व को परिभाषित करता है; लाइसेंस दायरे की पुष्टि करें।"
                        AppLanguage.TE -> "ప్రీ-ఎగ్జిస్టింగ్ IP మినహాయింపు లేదా చెల్లింపు షరతులతో మేధో సంపత్తి యాజమాన్యాన్ని పేర్కొంటుంది; లైసెన్స్ పరిధిని తనిఖీ చేయండి."
                    }
                    else -> when (language) {
                        AppLanguage.EN -> "Defines intellectual property ownership or licensing obligations between the parties."
                        AppLanguage.KN -> "ಪಕ್ಷಗಳ ನಡುವಿನ ಬೌದ್ಧಿಕ ಆಸ್ತಿ ಮಾಲೀಕತ್ವ ಅಥವಾ ಪರವಾನಗಿ ಬಾಧ್ಯತೆಗಳನ್ನು ವ್ಯಾಖ್ಯಾನಿಸುತ್ತದೆ."
                        AppLanguage.HI -> "पक्षों के बीच बौद्धिक संपदा स्वामित्व या लाइसेंसिंग दायित्वों को परिभाषित करता है।"
                        AppLanguage.TE -> "పక్షాల మధ్య మేధో సంపత్తి యాజమాన్యం లేదా లైసెన్సింగ్ బాధ్యతలను నిర్వచిస్తుంది."
                    }
                }
            }

            ClauseKind.RENEWAL_DEADLINE -> {
                val lockIn = excerptLower.contains("non-cancellable") || excerptLower.contains("evergreen") || excerptLower.contains("lock-in")
                val base = when {
                    lockIn -> when (language) {
                        AppLanguage.EN -> "Imposes a strict lock-in or non-cancellable automatic renewal commitment."
                        AppLanguage.KN -> "ಕಠಿಣ ಲಾಕ್-ಇನ್ ಅವಧಿ ಅಥವಾ ರದ್ದುಗೊಳಿಸಲಾಗದ ಸ್ವಯಂ-ನವೀಕರಣ ಬದ್ಧತೆಯನ್ನು ವಿಧಿಸುತ್ತದೆ."
                        AppLanguage.HI -> "कठोर लॉक-इन या गैर-रद्द करने योग्य स्वचालित नवीनीकरण प्रतिबद्धता लागू करता है।"
                        AppLanguage.TE -> "కఠినమైన లాక్-ఇన్ లేదా రద్దు చేయలేని ఆటోమేటిక్ పునరుద్ధరణ నిబంధనను విధిస్తుంది."
                    }
                    excerptLower.contains("renew") -> when (language) {
                        AppLanguage.EN -> "Contains automatic or fixed renewal timing; ensure cancellation notice windows are calendared."
                        AppLanguage.KN -> "ಸ್ವಯಂಚಾಲಿತ ಅಥವಾ ನಿಗದಿತ ನವೀಕರಣ ಸಮಯವನ್ನು ಒಳಗೊಂಡಿದೆ; ರದ್ದತಿ ನೋಟಿಸ್ ಗಡುವನ್ನು ಗಮನದಲ್ಲಿರಿಸಿ."
                        AppLanguage.HI -> "स्वचालित या निश्चित नवीनीकरण समय शामिल है; रद्दीकरण नोटिस की समय-सीमा का ध्यान रखें।"
                        AppLanguage.TE -> "ఆటోమేటిక్ లేదా నిర్ణీత పునరుద్ధరణ సమయాన్ని కలిగి ఉంది; రద్దు నోటీసు గడువును గుర్తుంచుకోండి."
                    }
                    else -> when (language) {
                        AppLanguage.EN -> "Specifies binding performance deadlines or statutory timeframes."
                        AppLanguage.KN -> "ಬದ್ಧವಾಗಿರುವ ಕಾರ್ಯನಿರ್ವಹಣಾ ಗಡುವುಗಳು ಅಥವಾ ಕಾಲಾವಧಿಗಳನ್ನು ನಿಗದಿಪಡಿಸುತ್ತದೆ."
                        AppLanguage.HI -> "बाध्यकारी कार्य समय-सीमा या वैधानिक अवधि निर्धारित करता है।"
                        AppLanguage.TE -> "బాధ్యతాయుతమైన పని గడువులు లేదా కాలపరిమితులను నిర్దేశిస్తుంది."
                    }
                }
                appendEvidenceSuffix(base, figures, language)
            }

            ClauseKind.NON_COMPETE -> {
                val broad = excerptLower.contains("worldwide") || excerptLower.contains("perpetual") || excerptLower.contains("any competing")
                val base = if (broad) {
                    when (language) {
                        AppLanguage.EN -> "Broad exclusivity or non-compete covenant that may overly restrict future commercial work."
                        AppLanguage.KN -> "ಭವಿಷ್ಯದ ವಾಣಿಜ್ಯ ಅವಕಾಶಗಳನ್ನು ಅತಿಯಾಗಿ ನಿರ್ಬಂಧಿಸಬಹುದಾದ ವ್ಯಾಪಕ ಸ್ಪರ್ಧಾ-ನಿಷೇಧ ಷರತ್ತಾಗಿದೆ."
                        AppLanguage.HI -> "व्यापक विशिष्टता या गैर-प्रतिस्पर्धा शर्त है जो भविष्य के व्यावसायिक कार्यों को अत्यधिक सीमित कर सकती है।"
                        AppLanguage.TE -> "భవిష్యత్ వ్యాపార అవకాశాలను అతిగా పరిమితం చేయగల విస్తృత నాన్-కంపీట్ లేదా ప్రత్యేకత నిబంధన."
                    }
                } else {
                    when (language) {
                        AppLanguage.EN -> "Restricts competing engagements or client solicitation for a defined scope or period; verify enforceability."
                        AppLanguage.KN -> "ನಿರ್ದಿಷ್ಟ ಅವಧಿ ಅಥವಾ ವ್ಯಾಪ್ತಿಗೆ ಸ್ಪರ್ಧಾತ್ಮಕ ಕೆಲಸವನ್ನು ನಿರ್ಬಂಧಿಸುತ್ತದೆ; ಕಾನೂನು ಮಾನ್ಯತೆಯನ್ನು ಪರಿಶೀಲಿಸಿ."
                        AppLanguage.HI -> "निर्धारित अवधि या दायरे के लिए प्रतिस्पर्धी कार्यों पर रोक लगाता है; कानूनी वैधता की जांच करें।"
                        AppLanguage.TE -> "నిర్ణీత కాలానికి పోటీ పనులను నియంత్రిస్తుంది; చట్టపరమైన అమలు సామర్థ్యాన్ని తనిఖీ చేయండి."
                    }
                }
                appendEvidenceSuffix(base, figures, language)
            }

            ClauseKind.PAYMENT -> {
                val unfair = excerptLower.contains("non-refundable") || excerptLower.contains("withhold")
                val base = if (unfair) {
                    when (language) {
                        AppLanguage.EN -> "Contains potentially one-sided payment withholding or non-refundable fee terms."
                        AppLanguage.KN -> "ಏಕಪಕ್ಷೀಯ ಪಾವತಿ ತಡೆಹಿಡಿಯುವಿಕೆ ಅಥವಾ ಮರುಪಾವತಿಸಲಾಗದ ಶುಲ್ಕದ ನಿಯಮಗಳನ್ನು ಒಳಗೊಂಡಿರಬಹುದು."
                        AppLanguage.HI -> "इसमें एकतरफा भुगतान रोकने या गैर-वापसी योग्य शुल्क की शर्तें हो सकती हैं।"
                        AppLanguage.TE -> "ఏకపక్ష చెల్లింపు నిలిపివేత లేదా తిరిగి చెల్లించబడని రుసుము నిబంధనలు కలిగి ఉండవచ్చు."
                    }
                } else {
                    when (language) {
                        AppLanguage.EN -> "Defines payment schedule, fee amounts, or invoicing obligations."
                        AppLanguage.KN -> "ಪಾವತಿ ವೇಳಾಪಟ್ಟಿ, ಶುಲ್ಕದ ಮೊತ್ತ ಮತ್ತು ಬಿಲ್ಲಿಂಗ್ ನಿಯಮಗಳನ್ನು ವಿವರಿಸುತ್ತದೆ."
                        AppLanguage.HI -> "भुगतान अनुसूची, शुल्क राशि और बिलिंग दायित्वों को परिभाषित करता है।"
                        AppLanguage.TE -> "చెల్లింపు షెడ్యూల్, రుసుము మొత్తాలు మరియు బిల్లింగ్ బాధ్యతలను నిర్వచిస్తుంది."
                    }
                }
                appendEvidenceSuffix(base, figures, language)
            }

            ClauseKind.CONFIDENTIALITY -> {
                val perpetual = excerptLower.contains("in perpetuity") || excerptLower.contains("perpetual confidentiality")
                val base = if (perpetual) {
                    when (language) {
                        AppLanguage.EN -> "Imposes perpetual confidentiality obligations without a defined sunset period."
                        AppLanguage.KN -> "ನಿರ್ದಿಷ್ಟ ಮುಕ್ತಾಯ ಅವಧಿಯಿಲ್ಲದೆ ಶಾಶ್ವತ ಗೌಪ್ಯತಾ ಬಾಧ್ಯತೆಯನ್ನು ವಿಧಿಸುತ್ತದೆ."
                        AppLanguage.HI -> "बिना किसी समाप्ति अवधि के स्थायी गोपनीयता दायित्व लागू करता है।"
                        AppLanguage.TE -> "నిర్ణీత గడువు లేకుండా శాశ్వత గోప్యతా బాధ్యతను విధిస్తుంది."
                    }
                } else {
                    when (language) {
                        AppLanguage.EN -> "Establishes confidentiality and data protection obligations; verify PII protection and public-domain exceptions."
                        AppLanguage.KN -> "ಗೌಪ್ಯತೆ ಮತ್ತು ದತ್ತಾಂಶ ರಕ್ಷಣಾ ನಿಯಮಗಳನ್ನು ಸ್ಥಾಪಿಸುತ್ತದೆ; PII ರಕ್ಷಣೆ ಮತ್ತು ಸಾರ್ವಜನಿಕ-ಡೊಮೇನ್ ವಿನಾಯಿತಿಗಳನ್ನು ಪರಿಶೀಲಿಸಿ."
                        AppLanguage.HI -> "गोपनीयता और डेटा सुरक्षा दायित्व तय करता है; PII सुरक्षा और सामान्य अपवादों की पुष्टि करें।"
                        AppLanguage.TE -> "గోప్యత మరియు డేటా రక్షణ బాధ్యతలను ఏర్పరుస్తుంది; PII రక్షణ మరియు మినహాయింపులను తనిఖీ చేయండి."
                    }
                }
                appendEvidenceSuffix(base, figures, language)
            }

            ClauseKind.JURISDICTION -> when (language) {
                AppLanguage.EN -> "Specifies the governing law, court venue, or arbitration forum for resolving disputes under this document."
                AppLanguage.KN -> "ಈ ಒಪ್ಪಂದದ ಅಡಿಯಲ್ಲಿನ ವಿವಾದಗಳನ್ನು ಬಗೆಹರಿಸಲು ಅನ್ವಯವಾಗುವ ಕಾನೂನು, ನ್ಯಾಯಾಲಯ ಅಥವಾ ಮಧ್ಯಸ್ಥಿಕೆ ಸ್ಥಳವನ್ನು ನಿಗದಿಪಡಿಸುತ್ತದೆ."
                AppLanguage.HI -> "इस दस्तावेज़ से जुड़े विवादों के समाधान के लिए लागू कानून, न्यायालय या मध्यस्थता स्थान निर्धारित करता है।"
                AppLanguage.TE -> "ఈ పత్రం కింద వివాదాలను పరిష్కరించడానికి వర్తించే చట్టం, కోర్టు వేదిక లేదా మధ్యవర్తిత్వ స్థానాన్ని నిర్దేశిస్తుంది."
            }

            ClauseKind.OBLIGATION -> {
                val base = when (language) {
                    AppLanguage.EN -> "Binding contractual obligation detected in document text."
                    AppLanguage.KN -> "ದಾಖಲೆಯ ಪಠ್ಯದಲ್ಲಿ ಬದ್ಧವಾಗಿರುವ ಒಪ್ಪಂದದ ಜವಾಬ್ದಾರಿ ಪತ್ತೆಯಾಗಿದೆ."
                    AppLanguage.HI -> "दस्तावेज़ पाठ में बाध्यकारी संविदात्मक दायित्व पाया गया है।"
                    AppLanguage.TE -> "పత్రం పాఠ్యంలో బాధ్యతాయుతమైన ఒప్పంద కర్తవ్యం గుర్తించబడింది."
                }
                appendEvidenceSuffix(base, figures, language)
            }
        }
    }

    private fun translateSimpleMeaning(
        kind: ClauseKind,
        excerptLower: String,
        clause: RiskClause,
        language: AppLanguage
    ): String {
        return when {
            kind == ClauseKind.LIABILITY && (excerptLower.contains("unlimited") || excerptLower.contains("uncapped") || excerptLower.contains("all claims")) ->
                when (language) {
                    AppLanguage.EN -> "This clause has no upper financial limit on how much you might have to pay if a claim arises."
                    AppLanguage.KN -> "ಯಾವುದೇ ದಾವೆ ಅಥವಾ ನಷ್ಟ ಸಂಭವಿಸಿದರೆ ನೀವು ಪಾವತಿಸಬೇಕಾದ ಗರಿಷ್ಠ ಹಣದ ಮಿತಿ ಇಲ್ಲಿ ನಿಗದಿಯಾಗಿಲ್ಲ."
                    AppLanguage.HI -> "यदि कोई दावा उठता है तो आपको अधिकतम कितना भुगतान करना होगा, इसकी कोई ऊपरी वित्तीय सीमा तय नहीं है।"
                    AppLanguage.TE -> "ఏదైనా క్లెయిమ్ వస్తే మీరు చెల్లించాల్సిన గరిష్ట ఆర్థిక పరిమితి ఇక్కడ నిర్దేశించబడలేదు."
                }
            kind == ClauseKind.LIABILITY ->
                when (language) {
                    AppLanguage.EN -> "This clause shifts legal or financial responsibility for claims onto one party."
                    AppLanguage.KN -> "ಈ ಷರತ್ತು ದಾವೆಗಳ ಕಾನೂನು ಅಥವಾ ಆರ್ಥಿಕ ಜವಾಬ್ದಾರಿಯನ್ನು ಒಂದು ಪಕ್ಷದ ಮೇಲೆ ಹೊರಿಸುತ್ತದೆ."
                    AppLanguage.HI -> "यह खंड दावों की कानूनी या वित्तीय जिम्मेदारी एक पक्ष पर डालता है।"
                    AppLanguage.TE -> "ఈ నిబంధన క్లెయిమ్‌ల న్యాయ లేదా ఆర్థిక బాధ్యతను ఒక పక్షంపై ఉంచుతుంది."
                }
            kind == ClauseKind.TERMINATION && (excerptLower.contains("without prior notice") || excerptLower.contains("immediate") || excerptLower.contains("sole discretion")) ->
                when (language) {
                    AppLanguage.EN -> "The other party can cancel this agreement immediately or without giving advance notice."
                    AppLanguage.KN -> "ಇನ್ನೊಂದು ಪಕ್ಷವು ಮುಂಚಿತ ಸೂಚನೆ ನೀಡದೆ ತಕ್ಷಣವೇ ಈ ಒಪ್ಪಂದವನ್ನು ರದ್ದುಗೊಳಿಸಬಹುದು."
                    AppLanguage.HI -> "दूसरा पक्ष बिना किसी पूर्व सूचना के तुरंत इस समझौते को रद्द कर सकता है।"
                    AppLanguage.TE -> "మరో పక్షం ముందస్తు నోటీసు ఇవ్వకుండానే ఈ ఒప్పందాన్ని వెంటనే రద్దు చేయగలదు."
                }
            kind == ClauseKind.TERMINATION ->
                when (language) {
                    AppLanguage.EN -> "This section sets the rules and notice days required to end the agreement."
                    AppLanguage.KN -> "ಒಪ್ಪಂದವನ್ನು ಕೊನೆಗೊಳಿಸಲು ಬೇಕಾದ ನಿಯಮಗಳು ಮತ್ತು ನೋಟಿಸ್ ದಿನಗಳನ್ನು ಈ ವಿಭಾಗವು ತಿಳಿಸುತ್ತದೆ."
                    AppLanguage.HI -> "यह अनुभाग समझौते को समाप्त करने के लिए आवश्यक नियम और नोटिस दिन निर्धारित करता है।"
                    AppLanguage.TE -> "ఒప్పందాన్ని ముగించడానికి అవసరమైన నియమాలు మరియు నోటీసు రోజులను ఈ విభాగం వివరిస్తుంది."
                }
            kind == ClauseKind.PENALTY ->
                when (language) {
                    AppLanguage.EN -> "Financial penalties, late fees, or forfeiture apply if deadlines or payments slip."
                    AppLanguage.KN -> "ಗಡುವು ಅಥವಾ ಪಾವತಿ ವಿಳಂಬವಾದರೆ ಆರ್ಥಿಕ ದಂಡ, ವಿಳಂಬ ಶುಲ್ಕ ಅಥವಾ ಜಪ್ತಿ ಅನ್ವಯವಾಗುತ್ತದೆ."
                    AppLanguage.HI -> "यदि समय-सीमा या भुगतान में देरी होती है तो वित्तीय जुर्माना, विलंब शुल्क या जब्ती लागू होती है।"
                    AppLanguage.TE -> "గడువులు లేదా చెల్లింపులు ఆలస్యమైతే ఆర్థిక జరిమానాలు, ఆలస్య రుసుము లేదా జప్తు వర్తిస్తుంది."
                }
            kind == ClauseKind.IP ->
                when (language) {
                    AppLanguage.EN -> "Ownership rights to work, code, or creative deliverables are transferred under broad terms."
                    AppLanguage.KN -> "ಕೆಲಸ, ಕೋಡ್ ಅಥವಾ ಸೃಜನಾತ್ಮಕ ಉತ್ಪನ್ನಗಳ ಮಾಲೀಕತ್ವದ ಹಕ್ಕುಗಳು ವ್ಯಾಪಕ ನಿಯಮಗಳಡಿ ವರ್ಗಾವಣೆಯಾಗುತ್ತವೆ."
                    AppLanguage.HI -> "कार्य, कोड या रचनात्मक डिलिवरेबल्स के स्वामित्व अधिकार व्यापक शर्तों के तहत हस्तांतरित होते हैं।"
                    AppLanguage.TE -> "పని, కోడ్ లేదా సృజనాత్మక అవుట్‌పుట్‌ల యాజమాన్య హక్కులు విస్తృత నిబంధనల కింద బదిలీ చేయబడతాయి."
                }
            kind == ClauseKind.RENEWAL_DEADLINE ->
                when (language) {
                    AppLanguage.EN -> "This clause sets strict deadlines or automatic renewal commitments."
                    AppLanguage.KN -> "ಈ ಷರತ್ತು ಕಠಿಣ ಗಡುವುಗಳು ಅಥವಾ ಸ್ವಯಂಚಾಲಿತ ನವೀಕರಣ ಬದ್ಧತೆಗಳನ್ನು ನಿಗದಿಪಡಿಸುತ್ತದೆ."
                    AppLanguage.HI -> "यह खंड सख्त समय-सीमा या स्वचालित नवीनीकरण प्रतिबद्धता तय करता है।"
                    AppLanguage.TE -> "ఈ నిబంధన కఠినమైన గడువులు లేదా ఆటోమేటిక్ పునరుద్ధరణ బాధ్యతలను నిర్దేశిస్తుంది."
                }
            kind == ClauseKind.NON_COMPETE ->
                when (language) {
                    AppLanguage.EN -> "This restricts working with competing businesses or similar clients."
                    AppLanguage.KN -> "ಇದು ಪ್ರತಿಸ್ಪರ್ಧಿ ಸಂಸ್ಥೆಗಳು ಅಥವಾ ಅಂತಹುದೇ ಗ್ರಾಹಕರೊಂದಿಗೆ ಕೆಲಸ ಮಾಡುವುದನ್ನು ನಿರ್ಬಂಧಿಸುತ್ತದೆ."
                    AppLanguage.HI -> "यह प्रतिस्पर्धी व्यवसायों या समान ग्राहकों के साथ काम करने पर रोक लगाता है।"
                    AppLanguage.TE -> "ఇది పోటీ వ్యాపారాలు లేదా అలాంటి క్లయింట్లతో పనిచేయడాన్ని నియంత్రిస్తుంది."
                }
            kind == ClauseKind.PAYMENT ->
                when (language) {
                    AppLanguage.EN -> "This defines payment amounts, billing timelines, or refund conditions."
                    AppLanguage.KN -> "ಇದು ಪಾವತಿ ಮೊತ್ತ, ಬಿಲ್ಲಿಂಗ್ ಗಡುವು ಅಥವಾ ಮರುಪಾವತಿ ನಿಯಮಗಳನ್ನು ವ್ಯಾಖ್ಯಾನಿಸುತ್ತದೆ."
                    AppLanguage.HI -> "यह भुगतान राशि, बिलिंग समय-सीमा या रिफंड शर्तों को परिभाषित करता है।"
                    AppLanguage.TE -> "ఇది చెల్లింపు మొత్తాలు, బిల్లింగ్ గడువులు లేదా రీఫండ్ నిబంధనలను నిర్వచిస్తుంది."
                }
            kind == ClauseKind.CONFIDENTIALITY ->
                when (language) {
                    AppLanguage.EN -> "This governs how sensitive, proprietary, or personal data must be kept secret."
                    AppLanguage.KN -> "ಸೂಕ್ಷ್ಮ, ಸ್ವಾಮ್ಯದ ಅಥವಾ ವೈಯಕ್ತಿಕ ಮಾಹಿತಿಯನ್ನು ಹೇಗೆ ಗೌಪ್ಯವಾಗಿಡಬೇಕು ಎಂಬುದನ್ನು ಇದು ನಿಯಂತ್ರಿಸುತ್ತದೆ."
                    AppLanguage.HI -> "यह तय करता है कि संवेदनशील, स्वामित्व या व्यक्तिगत जानकारी को कैसे गोपनीय रखा जाना चाहिए।"
                    AppLanguage.TE -> "సున్నితమైన, యాజమాన్య లేదా వ్యక్తిగత డేటాను ఎలా రహస్యంగా ఉంచాలో ఇది నిర్దేశిస్తుంది."
                }
            kind == ClauseKind.JURISDICTION ->
                when (language) {
                    AppLanguage.EN -> "This selects which city's courts or arbitration rules decide any dispute."
                    AppLanguage.KN -> "ಯಾವುದೇ ವಿವಾದವನ್ನು ಯಾವ ನಗರದ ನ್ಯಾಯಾಲಯ ಅಥವಾ ಮಧ್ಯಸ್ಥಿಕೆ ನಿಯಮಗಳು ನಿರ್ಧರಿಸುತ್ತವೆ ಎಂಬುದನ್ನು ಇದು ಆಯ್ಕೆಮಾಡುತ್ತದೆ."
                    AppLanguage.HI -> "यह तय करता है कि किसी भी विवाद का निर्णय किस शहर के न्यायालय या मध्यस्थता नियमों के तहत होगा।"
                    AppLanguage.TE -> "ఏదైనా వివాదాన్ని ఏ నగర కోర్టులు లేదా మధ్యవర్తిత్వ నియమాలు నిర్ణయిస్తాయో ఇది ఎంపిక చేస్తుంది."
                }
            else -> when (language) {
                AppLanguage.EN -> clause.explanation
                AppLanguage.KN -> "ಈ ಷರತ್ತು ನಿಮ್ಮ ಒಪ್ಪಂದದ ನಿರ್ದಿಷ್ಟ ಕರ್ತವ್ಯ ಮತ್ತು ಪಾಲನಾ ನಿಯಮಗಳನ್ನು ವಿವರಿಸುತ್ತದೆ."
                AppLanguage.HI -> "यह खंड आपके समझौते के विशिष्ट दायित्व और अनुपालन शर्तों को स्पष्ट करता है।"
                AppLanguage.TE -> "ఈ నిబంధన మీ ఒప్పందంలోని నిర్దిష్ట బాధ్యత మరియు సమ్మతి నియమాలను వివరిస్తుంది."
            }
        }
    }

    private fun translateWhyItMatters(level: RiskLevel, language: AppLanguage): String = when (level) {
        RiskLevel.HIGH -> when (language) {
            AppLanguage.EN -> "High financial or operational impact: if something goes wrong, you could face unexpected losses, abrupt termination, or blocked rights."
            AppLanguage.KN -> "ಹೆಚ್ಚಿನ ಆರ್ಥಿಕ ಅಥವಾ ಕಾರ್ಯಾಚರಣಾ ಪರಿಣಾಮ: ಏನಾದರೂ ತೊಂದರೆಯಾದರೆ ಅನಿರೀಕ್ಷಿತ ನಷ್ಟ, ಹಠಾತ್ ರದ್ದತಿ ಅಥವಾ ಹಕ್ಕುಗಳ ನಿರ್ಬಂಧ ಎದುರಾಗಬಹುದು."
            AppLanguage.HI -> "उच्च वित्तीय या परिचालन प्रभाव: कोई समस्या होने पर अप्रत्याशित नुकसान, अचानक समाप्ति या अधिकारों पर रोक लग सकती है।"
            AppLanguage.TE -> "అధిక ఆర్థిక లేదా కార్యాచరణ ప్రభావం: ఏదైనా సమస్య వస్తే ఊహించని నష్టాలు, ఆకస్మిక రద్దు లేదా హక్కుల అడ్డంకి ఎదురుకావచ్చు."
        }
        RiskLevel.MEDIUM -> when (language) {
            AppLanguage.EN -> "Moderate risk: strict timelines or one-sided terms could cost extra fees or limit your flexibility later."
            AppLanguage.KN -> "ಮಧ್ಯಮ ಅಪಾಯ: ಕಠಿಣ ಗಡುವುಗಳು ಅಥವಾ ಏಕಪಕ್ಷೀಯ ನಿಯಮಗಳು ಮುಂದೆ ಹೆಚ್ಚುವರಿ ಶುಲ್ಕಗಳಿಗೆ ಅಥವಾ ನಮ್ಯತೆಯ ಕೊರತೆಗೆ ಕಾರಣವಾಗಬಹುದು."
            AppLanguage.HI -> "मध्यम जोखिम: सख्त समय-सीमा या एकतरफा शर्तें बाद में अतिरिक्त शुल्क या कार्य लचीलेपन में कमी ला सकती हैं।"
            AppLanguage.TE -> "మధ్యస్థ ప్రమాదం: కఠినమైన గడువులు లేదా ఏకపక్ష నిబంధనలు అదనపు రుసుములకు లేదా వెసులుబాటు తగ్గడానికి దారితీయవచ్చు."
        }
        RiskLevel.LOW -> when (language) {
            AppLanguage.EN -> "Standard term to keep track of so you meet your deadlines and protect your routine rights."
            AppLanguage.KN -> "ನಿಮ್ಮ ಗಡುವುಗಳನ್ನು ಪಾಲಿಸಲು ಮತ್ತು ಸಾಮಾನ್ಯ ಹಕ್ಕುಗಳನ್ನು ಕಾಪಾಡಿಕೊಳ್ಳಲು ಗಮನಿಸಬೇಕಾದ ಪ್ರಮಾಣಿತ ನಿಯಮ."
            AppLanguage.HI -> "अपनी समय-सीमा पूरी करने और नियमित अधिकारों की रक्षा के लिए ध्यान रखने योग्य मानक शर्त।"
            AppLanguage.TE -> "మీ గడువులను చేరుకోవడానికి మరియు సాధారణ హక్కులను కాపాడుకోవడానికి గుర్తుంచుకోవాల్సిన ప్రామాణిక నిబంధన."
        }
    }

    private fun translateClauseRecommendationText(
        kind: ClauseKind,
        originalRec: String,
        language: AppLanguage
    ): String {
        return when (kind) {
            ClauseKind.LIABILITY -> when (language) {
                AppLanguage.EN -> "Cap total aggregate liability to fees paid in the preceding 12 months, make indemnities mutual, and exclude indirect or consequential damages."
                AppLanguage.KN -> "ಒಟ್ಟು ಹೊಣೆಗಾರಿಕೆಯನ್ನು ಕಳೆದ 12 ತಿಂಗಳ ಶುಲ್ಕಕ್ಕೆ ಮಿತಿಗೊಳಿಸಿ, ನಷ್ಟಪರಿಹಾರವನ್ನು ಪರಸ್ಪರಗೊಳಿಸಿ ಮತ್ತು ಪರೋಕ್ಷ ನಷ್ಟಗಳನ್ನು ಹೊರತುಪಡಿಸಿ."
                AppLanguage.HI -> "कुल देयता को पिछले 12 महीनों के शुल्क तक सीमित करें, क्षतिपूर्ति को पारस्परिक बनाएं और अप्रत्यक्ष नुकसान को बाहर रखें।"
                AppLanguage.TE -> "మొత్తం బాధ్యతను గత 12 నెలల రుసుములకు పరిమితం చేయండి, నష్టపరిహారాన్ని పరస్పరం చేసి పరోక్ష నష్టాలను మినహాయించండి."
            }
            ClauseKind.TERMINATION -> when (language) {
                AppLanguage.EN -> "Require mutual 30-to-60 day written notice, a written cure period for curable breaches, and pro-rata payment for work completed."
                AppLanguage.KN -> "ಪರಸ್ಪರ 30-60 ದಿನಗಳ ಲಿಖಿತ ನೋಟಿಸ್, ತಿದ್ದುಪಡಿ ಅವಧಿ ಮತ್ತು ಪೂರ್ಣಗೊಂಡ ಕೆಲಸಕ್ಕೆ ಅನುಗುಣವಾದ ಪಾವತಿಯನ್ನು ಸೇರಿಸಿ."
                AppLanguage.HI -> "दोनों पक्षों के लिए 30-60 दिनों का लिखित नोटिस, सुधार अवधि और पूर्ण कार्य के लिए आनुपातिक भुगतान अनिवार्य करें।"
                AppLanguage.TE -> "ఇరు పక్షాలకు 30-60 రోజుల లిఖిత నోటీసు, సవరణ వ్యవధి మరియు పూర్తయిన పనికి అనుపాత చెల్లింపును చేర్చండి."
            }
            ClauseKind.PENALTY -> when (language) {
                AppLanguage.EN -> "Add a 10-business-day written cure period before penalties accrue and cap liquidated damages to a reasonable percentage."
                AppLanguage.KN -> "ದಂಡ ವಿಧಿಸುವ ಮೊದಲು 10 ವ್ಯವಹಾರ ದಿನಗಳ ಲಿಖಿತ ತಿದ್ದುಪಡಿ ಅವಧಿಯನ್ನು ಸೇರಿಸಿ ಮತ್ತು ದಂಡದ ಮೊತ್ತಕ್ಕೆ ಸಮಂಜಸ ಮಿತಿ ನಿಗದಿಪಡಿಸಿ."
                AppLanguage.HI -> "जुर्माना लागू होने से पहले 10 कार्यदिवसों की लिखित सुधार अवधि जोड़ें और हर्जाने की उचित सीमा तय करें।"
                AppLanguage.TE -> "జరిమానాలు విధించే ముందు 10 పనిదినాల లిఖిత సవరణ వ్యవధిని చేర్చండి మరియు నష్టపరిహారానికి తగిన పరిమితి పెట్టండి."
            }
            ClauseKind.IP -> when (language) {
                AppLanguage.EN -> "Restrict IP assignment strictly to custom deliverables upon full payment and explicitly retain pre-existing background IP."
                AppLanguage.KN -> "ಪೂರ್ಣ ಪಾವತಿಯ ನಂತರ ಕೇವಲ ಕಸ್ಟಮ್ ಕೆಲಸಗಳಿಗೆ ಮಾತ್ರ IP ವರ್ಗಾವಣೆಯನ್ನು ಸೀಮಿತಗೊಳಿಸಿ ಮತ್ತು ನಿಮ್ಮ ಪೂರ್ವ-ಅಸ್ತಿತ್ವದ IP ಹಕ್ಕುಗಳನ್ನು ಉಳಿಸಿಕೊಳ್ಳಿ."
                AppLanguage.HI -> "पूर्ण भुगतान के बाद ही कस्टम डिलिवरेबल्स तक IP हस्तांतरण सीमित रखें और अपनी पूर्व-निर्मित बैकग्राउंड IP सुरक्षित रखें।"
                AppLanguage.TE -> "పూర్తి చెల్లింపు తర్వాతే కస్టమ్ అవుట్‌పుట్‌లకు IP బదిలీని పరిమితం చేసి, మీ ముందుగా ఉన్న బ్యాక్‌గ్రౌండ్ IP ని నిలుపుకోండి."
            }
            ClauseKind.RENEWAL_DEADLINE -> when (language) {
                AppLanguage.EN -> "Replace silent auto-renewal with written confirmation or require 30-day advance renewal reminders."
                AppLanguage.KN -> "ಮೌನ ಸ್ವಯಂ-ನವೀಕರಣದ ಬದಲಾಗಿ ಲಿಖಿತ ದೃಢೀಕರಣ ಅಥವಾ 30 ದಿನಗಳ ಮುಂಚಿತ ನವೀಕರಣ ಜ್ಞಾಪನೆಯನ್ನು ಸೇರಿಸಿ."
                AppLanguage.HI -> "चुपचाप स्वतः नवीनीकरण के बजाय लिखित पुष्टि या कम से कम 30 दिन पहले नवीनीकरण अनुस्मारक की शर्त रखें।"
                AppLanguage.TE -> "మౌన ఆటో-పునరుద్ధరణకు బదులుగా లిఖిత నిర్ధారణ లేదా 30 రోజుల ముందస్తు పునరుద్ధరణ రిమైండర్‌ను చేర్చండి."
            }
            ClauseKind.NON_COMPETE -> when (language) {
                AppLanguage.EN -> "Narrow non-compete or exclusivity scope strictly to direct project conflicts during the active term only."
                AppLanguage.KN -> "ಸ್ಪರ್ಧಾ-ನಿಷೇಧ ವ್ಯಾಪ್ತಿಯನ್ನು ಸಕ್ರಿಯ ಒಪ್ಪಂದದ ಅವಧಿಯಲ್ಲಿ ನೇರ ಯೋಜನಾ ಸಂಘರ್ಷಗಳಿಗೆ ಮಾತ್ರ ಸೀಮಿತಗೊಳಿಸಿ."
                AppLanguage.HI -> "गैर-प्रतिस्पर्धा दायरे को केवल सक्रिय अवधि के दौरान प्रत्यक्ष प्रोजेक्ट टकराव तक सीमित करें।"
                AppLanguage.TE -> "నాన్-కంపీట్ పరిధిని క్రియాశీల ఒప్పంద కాలంలో ప్రత్యక్ష ప్రాజెక్ట్ సంఘర్షణలకు మాత్రమే పరిమితం చేయండి."
            }
            ClauseKind.PAYMENT -> when (language) {
                AppLanguage.EN -> "Ensure undisputed invoice portions are paid on schedule and dispute procedures for contested line items are clearly stated."
                AppLanguage.KN -> "ವಿವಾದರಹಿತ ಬಿಲ್ ಭಾಗಗಳನ್ನು ಸಮಯಕ್ಕೆ ಪಾವತಿಸುವುದನ್ನು ಖಚಿತಪಡಿಸಿ ಮತ್ತು ವಿವಾದ ಪರಿಹಾರ ಪ್ರಕ್ರಿಯೆಯನ್ನು ಸ್ಪಷ್ಟವಾಗಿ ನಮೂದಿಸಿ."
                AppLanguage.HI -> "निविर्वाद चालान राशि का समय पर भुगतान सुनिश्चित करें और विवादित मदों के समाधान की प्रक्रिया स्पष्ट करें।"
                AppLanguage.TE -> "వివాదం లేని ఇన్‌వాయిస్ మొత్తాలను గడువులోపు చెల్లించేలా చూడండి మరియు వివాద పరిష్కార విధానాన్ని స్పష్టంగా పేర్కొనండి."
            }
            ClauseKind.CONFIDENTIALITY -> when (language) {
                AppLanguage.EN -> "Include standard carve-outs for publicly available information, prior knowledge, and legally compelled disclosures."
                AppLanguage.KN -> "ಸಾರ್ವಜನಿಕ ಮಾಹಿತಿ, ಪೂರ್ವ ಜ್ಞಾನ ಮತ್ತು ಕಾನೂನುಬದ್ಧ ಬಹಿರಂಗಪಡಿಸುವಿಕೆಗಳಿಗೆ ಪ್ರಮಾಣಿತ ವಿನಾಯಿತಿಗಳನ್ನು ಸೇರಿಸಿ."
                AppLanguage.HI -> "सार्वजनिक जानकारी, पूर्व ज्ञान और कानूनी रूप से अनिवार्य खुलासों के लिए मानक अपवाद शामिल करें।"
                AppLanguage.TE -> "బహిరంగ సమాచారం, ముందస్తు జ్ఞానం మరియు చట్టపరంగా అవసరమైన బహిర్గతాలకు ప్రామాణిక మినహాయింపులను చేర్చండి."
            }
            ClauseKind.JURISDICTION -> when (language) {
                AppLanguage.EN -> "Confirm a mutually accessible seat of arbitration or court venue and a pre-dispute executive escalation window."
                AppLanguage.KN -> "ಇಬ್ಬರಿಗೂ ಅನುಕೂಲಕರವಾದ ನ್ಯಾಯಾಲಯ ಅಥವಾ ಮಧ್ಯಸ್ಥಿಕೆ ಸ್ಥಳ ಮತ್ತು ಪೂರ್ವ-ವಿವಾದ ಮಾತುಕತೆ ಅವಧಿಯನ್ನು ದೃಢೀಕರಿಸಿ."
                AppLanguage.HI -> "दोनों पक्षों के लिए सुलभ न्यायालय या मध्यस्थता स्थान और विवाद-पूर्व वार्ता अवधि की पुष्टि करें।"
                AppLanguage.TE -> "ఇరు పక్షాలకు అనుకూలమైన కోర్టు లేదా మధ్యవర్తిత్వ వేదిక మరియు వివాద-పూర్వ చర్చల వ్యవధిని నిర్ధారించండి."
            }
            ClauseKind.OBLIGATION -> when (language) {
                AppLanguage.EN -> originalRec
                AppLanguage.KN -> "ಸಲ್ಲಿಕೆಗಳು, ಸ್ವೀಕಾರ ಮಾನದಂಡಗಳು ಮತ್ತು ಪಾಲನಾ ಗಡುವುಗಳು ನಿಮ್ಮ ಕಾರ್ಯಸಾಮರ್ಥ್ಯಕ್ಕೆ ಹೊಂದಿಕೆಯಾಗುತ್ತವೆಯೇ ಎಂದು ಪರಿಶೀಲಿಸಿ."
                AppLanguage.HI -> "सुनिश्चित करें कि कार्य डिलिवरेबल्स, स्वीकृति मानदंड और अनुपालन समय-सीमा आपकी क्षमता के अनुरूप हों।"
                AppLanguage.TE -> "డెలివరబుల్స్, ఆమోద ప్రమాణాలు మరియు సమ్మతి గడువులు మీ కార్యనిర్వహణ సామర్థ్యానికి సరిపోతాయో తనిఖీ చేయండి."
            }
        }
    }

    private data class LocalizedRecDetail(
        val title: String,
        val summary: String,
        val altWordingNote: String,
        val disclaimer: String
    )

    private fun translateRecommendationDetail(
        kind: ClauseKind,
        fallback: com.example.domain.model.ClauseRecommendation,
        language: AppLanguage
    ): LocalizedRecDetail {
        val disclaimer = when (language) {
            AppLanguage.EN -> "Suggested wording requires legal review and is not formal legal advice."
            AppLanguage.KN -> "ಸೂಚಿಸಿದ ಪದಬಳಕೆಗೆ ಕಾನೂನು ಪರಿಶೀಲನೆ ಅಗತ್ಯವಿದ್ದು ಇದು ಔಪಚಾರಿಕ ಕಾನೂನು ಸಲಹೆಯಲ್ಲ."
            AppLanguage.HI -> "सुझाई गई शब्दावली की कानूनी समीक्षा आवश्यक है और यह औपचारिक कानूनी सलाह नहीं है।"
            AppLanguage.TE -> "సూచించిన పదజాలానికి న్యాయ సమీక్ష అవసరం; ఇది అధికారిక న్యాయ సలహా కాదు."
        }
        val altNote = when (language) {
            AppLanguage.EN -> "Balanced English contract wording you can copy for review:"
            AppLanguage.KN -> "ಪರಿಶೀಲನೆಗಾಗಿ ನಕಲಿಸಬಹುದಾದ ಸಮತೋಲಿತ ಒಪ್ಪಂದ ಪಠ್ಯ:"
            AppLanguage.HI -> "समीक्षा के लिए कॉपी करने योग्य संतुलित अनुबंध शब्दावली:"
            AppLanguage.TE -> "సమీక్ష కోసం కాపీ చేయగల సమతుల్య ఒప్పంద పదజాలం:"
        }

        val (title, summary) = when (kind) {
            ClauseKind.LIABILITY -> when (language) {
                AppLanguage.EN -> fallback.title to fallback.issueSummary
                AppLanguage.KN -> "ಹೊಣೆಗಾರಿಕೆ ಮಿತಿ ಮತ್ತು ಪರಸ್ಪರ ನಷ್ಟಪರಿಹಾರ" to "ಈ ಷರತ್ತು ಒಂದು ಪಕ್ಷವನ್ನು ಮಿತಿರಹಿತ ಆರ್ಥಿಕ ದಾವೆಗಳಿಗೆ ಒಡ್ಡುತ್ತದೆ."
                AppLanguage.HI -> "देयता सीमा और पारस्परिक क्षतिपूर्ति" to "यह खंड एक पक्ष को असीमित या एकतरफा वित्तीय दावों के जोखिम में डालता है।"
                AppLanguage.TE -> "బాధ్యత పరిమితి మరియు పరస్పర నష్టపరిహారం" to "ఈ నిబంధన ఒక పక్షాన్ని అపరిమిత లేదా ఏకపక్ష ఆర్థిక క్లెయిమ్‌లకు గురిచేస్తుంది."
            }
            ClauseKind.TERMINATION -> when (language) {
                AppLanguage.EN -> fallback.title to fallback.issueSummary
                AppLanguage.KN -> "ಸಮತೋಲಿತ ನೋಟಿಸ್ ಮತ್ತು ತಿದ್ದುಪಡಿ ಹಕ್ಕುಗಳು" to "ಏಕಪಕ್ಷೀಯ ಅಥವಾ ತಕ್ಷಣದ ರದ್ದತಿಯು ಹಠಾತ್ ಆದಾಯ ಅಥವಾ ಸೇವಾ ವ್ಯತ್ಯಯಕ್ಕೆ ಕಾರಣವಾಗುತ್ತದೆ."
                AppLanguage.HI -> "संतुलित नोटिस और सुधार अधिकार" to "एकतरफा या बिना नोटिस समाप्ति से अचानक आय या सेवा में बाधा आ सकती है।"
                AppLanguage.TE -> "సమతుల్య నోటీసు మరియు సవరణ హక్కులు" to "ఏకపక్ష లేదా నోటీసు లేని రద్దు ఆకస్మిక ఆదాయం లేదా సేవా అంతరాయానికి దారితీస్తుంది."
            }
            ClauseKind.PENALTY -> when (language) {
                AppLanguage.EN -> fallback.title to fallback.issueSummary
                AppLanguage.KN -> "ವಿಳಂಬ ಶುಲ್ಕ ಮಿತಿ ಮತ್ತು ರಿಯಾಯಿತಿ ಅವಧಿ" to "ಮಿತಿರಹಿತ ದಂಡಗಳು ಅಥವಾ ಜಪ್ತಿಯು ಸಣ್ಣ ವಿಳಂಬವನ್ನು ದೊಡ್ಡ ವೆಚ್ಚವನ್ನಾಗಿ ಮಾಡಬಹುದು."
                AppLanguage.HI -> "विलंब शुल्क सीमा और छूट अवधि" to "खुले जुर्माने या तत्काल जब्ती से छोटी देरी भी भारी लागत में बदल सकती है।"
                AppLanguage.TE -> "ఆలస్య రుసుము పరిమితి మరియు గ్రేస్ వ్యవధి" to "పరిమితి లేని జరిమానాలు లేదా జప్తు చిన్న ఆలస్యాన్ని పెద్ద ఖర్చుగా మార్చగలదు."
            }
            ClauseKind.IP -> when (language) {
                AppLanguage.EN -> fallback.title to fallback.issueSummary
                AppLanguage.KN -> "ಪೂರ್ವ IP ರಕ್ಷಣೆ ಮತ್ತು ಪಾವತಿ-ಆಧಾರಿತ ವರ್ಗಾವಣೆ" to "ವ್ಯಾಪಕ IP ವರ್ಗಾವಣೆಯು ಪೂರ್ವ-ಅಸ್ತಿತ್ವದ ಪರಿಕರಗಳನ್ನು ಸಹ ಕಳೆದುಕೊಳ್ಳುವ ಅಪಾಯ ತರುತ್ತದೆ."
                AppLanguage.HI -> "बैकग्राउंड IP सुरक्षा और भुगतान-आधारित हस्तांतरण" to "व्यापक IP हस्तांतरण से भुगतान से पहले ही आपके पूर्व-निर्मित टूल्स का स्वामित्व जा सकता है।"
                AppLanguage.TE -> "బ్యాక్‌గ్రౌండ్ IP రక్షణ మరియు చెల్లింపు-ఆధారిత బదిలీ" to "విస్తృత IP బదిలీ మీ ముందుగా ఉన్న సాధనాల యాజమాన్యాన్ని కూడా కోల్పోయేలా చేయవచ్చు."
            }
            ClauseKind.RENEWAL_DEADLINE -> when (language) {
                AppLanguage.EN -> fallback.title to fallback.issueSummary
                AppLanguage.KN -> "ನವೀಕರಣ ಜ್ಞಾಪನೆ ಮತ್ತು ಹೊರಬರುವ ಅವಕಾಶ" to "ಮೌನ ಸ್ವಯಂ-ನವೀಕರಣವು ನಿಮ್ಮನ್ನು ಮತ್ತೊಂದು ಅವಧಿಗೆ ಅರಿವಿಲ್ಲದೆ ಬಂಧಿಸಬಹುದು."
                AppLanguage.HI -> "नवीनीकरण अनुस्मारक और बाहर निकलने का विकल्प" to "चुपचाप स्वतः नवीनीकरण आपको अनचाहे रूप से अगले चक्र में बांध सकता है।"
                AppLanguage.TE -> "పునరుద్ధరణ రిమైండర్ మరియు నిష్క్రమణ అవకాశం" to "మౌన ఆటో-పునరుద్ధరణ మిమ్మల్ని అనుకోకుండా మరో గడువులో బంధించగలదు."
            }
            ClauseKind.NON_COMPETE -> when (language) {
                AppLanguage.EN -> fallback.title to fallback.issueSummary
                AppLanguage.KN -> "ನೇರ ಯೋಜನಾ ಸಂಘರ್ಷಕ್ಕೆ ಮಾತ್ರ ಸೀಮಿತಗೊಳಿಸಿ" to "ಅತಿ ವಿಶಾಲ ಸ್ಪರ್ಧಾ-ನಿಷೇಧವು ಭವಿಷ್ಯದ ಇತರ ಗ್ರಾಹಕರೊಂದಿಗಿನ ಕೆಲಸಕ್ಕೆ ಅಡ್ಡಿಯಾಗಬಹುದು."
                AppLanguage.HI -> "गैर-प्रतिस्पर्धा को प्रत्यक्ष टकराव तक सीमित करें" to "अत्यधिक व्यापक गैर-प्रतिस्पर्धा शर्त भविष्य के अन्य अवसरों को रोक सकती है।"
                AppLanguage.TE -> "ప్రత్యక్ష సంఘర్షణలకు మాత్రమే పరిమితం చేయండి" to "అతి విస్తృత నాన్-కంపీట్ నిబంధన భవిష్యత్ ఇతర క్లయింట్ పనులను అడ్డుకోగలదు."
            }
            ClauseKind.CONFIDENTIALITY -> when (language) {
                AppLanguage.EN -> fallback.title to fallback.issueSummary
                AppLanguage.KN -> "ಗೌಪ್ಯತಾ ಅವಧಿ ಮತ್ತು ವಿನಾಯಿತಿಗಳನ್ನು ನಿಗದಿಪಡಿಸಿ" to "ವಿನಾಯಿತಿಗಳಿಲ್ಲದ ಶಾಶ್ವತ ಗೌಪ್ಯತಾ ನಿಯಮಗಳು ನಿರಂತರ ಅನುಸರಣಾ ಅಪಾಯ ಉಂಟುಮಾಡಬಹುದು."
                AppLanguage.HI -> "गोपनीयता अवधि और अपवाद तय करें" to "बिना अपवाद के स्थायी गोपनीयता दायित्व निरंतर अनुपालन जोखिम पैदा कर सकते हैं।"
                AppLanguage.TE -> "గోప్యతా వ్యవధి మరియు మినహాయింపులను నిర్ణయించండి" to "మినహాయింపులు లేని శాశ్వత గోప్యతా నిబంధనలు నిరంతర సమ్మతి ప్రమాదాన్ని కలిగిస్తాయి."
            }
            else -> when (language) {
                AppLanguage.EN -> fallback.title to fallback.issueSummary
                AppLanguage.KN -> "ಸ್ವೀಕಾರ ಮಾನದಂಡ ಮತ್ತು ಗಡುವು ಸ್ಪಷ್ಟಪಡಿಸಿ" to "ಅಸ್ಪಷ್ಟ ಬಾಧ್ಯತೆಗಳು ಕೆಲಸದ ವ್ಯಾಪ್ತಿ ಅಥವಾ ಪೂರ್ಣಗೊಳ್ಳುವ ದಿನಾಂಕದ ಬಗ್ಗೆ ಭಿನ್ನಾಭಿಪ್ರಾಯ ತರಬಹುದು."
                AppLanguage.HI -> "स्वीकृति मानदंड और समय-सीमा स्पष्ट करें" to "अस्पष्ट दायित्व कार्य के दायरे या पूर्ण होने की तारीख पर विवाद पैदा कर सकते हैं।"
                AppLanguage.TE -> "ఆమోద ప్రమాణాలు మరియు గడువును స్పష్టం చేయండి" to "అస్పష్ట బాధ్యతలు పని పరిధి లేదా పూర్తి తేదీపై విభేదాలకు దారితీయవచ్చు."
            }
        }
        return LocalizedRecDetail(title, summary, altNote, disclaimer)
    }

    private fun translateMissingClause(
        missing: MissingClause,
        language: AppLanguage,
        importanceLabel: String
    ): TranslatedMissingClause {
        val localizedCat = translateCategory(missing.category, language)
        val disclaimer = when (language) {
            AppLanguage.EN -> missing.disclaimer
            AppLanguage.KN -> "ಇದು ಮಾಹಿತಿಗಾಗಿ ಮಾತ್ರ — ಒಪ್ಪಂದದಲ್ಲಿ ಸೇರಿಸುವ ಮೊದಲು ಅರ್ಹ ವಕೀಲರೊಂದಿಗೆ ದೃಢೀಕರಿಸಿ."
            AppLanguage.HI -> "यह केवल जानकारी के लिए है — अनुबंध में जोड़ने से पहले योग्य कानूनी सलाहकार से पुष्टि करें।"
            AppLanguage.TE -> "ఇది సమాచారం కోసం మాత్రమే — ఒప్పందంలో చేర్చే ముందు అర్హత కలిగిన న్యాయ సలహాదారుతో నిర్ధారించండి."
        }

        val (title, problem, why, action) = when (missing.id) {
            "missing_liability_cap" -> when (language) {
                AppLanguage.EN -> listOf(missing.title, missing.problem, missing.whyItMatters, missing.actionToTake)
                AppLanguage.KN -> listOf(
                    "ಹೊಣೆಗಾರಿಕೆ ಮಿತಿ (Liability Cap) ಕಾಣೆಯಾಗಿದೆ",
                    "ಆರ್ಥಿಕ ಹೊಣೆಗಾರಿಕೆಯ ಮೇಲೆ ಗರಿಷ್ಠ ರೂಪಾಯಿ ಅಥವಾ ಶೇಕಡಾವಾರು ಮಿತಿಯನ್ನು ಒಪ್ಪಂದದಲ್ಲಿ ನಮೂದಿಸಲಾಗಿಲ್ಲ.",
                    "ಮಿತಿ ಇಲ್ಲದಿದ್ದರೆ, ಒಂದು ಸಣ್ಣ ತಪ್ಪು ಅಥವಾ ವಿವಾದವು ಒಪ್ಪಂದದ ಮೌಲ್ಯಕ್ಕಿಂತ ಹೆಚ್ಚಿನ ಆರ್ಥಿಕ ನಷ್ಟಕ್ಕೆ ಕಾರಣವಾಗಬಹುದು.",
                    "ಒಟ್ಟು ಹೊಣೆಗಾರಿಕೆ ಮಿತಿಯನ್ನು (ಉದಾಹರಣೆಗೆ 12 ತಿಂಗಳ ಶುಲ್ಕ) ಸೇರಿಸಲು ಮತ್ತು ಪರೋಕ್ಷ ನಷ್ಟಗಳನ್ನು ಹೊರತುಪಡಿಸಲು ಕೇಳಿ."
                )
                AppLanguage.HI -> listOf(
                    "देयता सीमा (Liability Cap) अनुपस्थित",
                    "अनुबंध में वित्तीय देयता पर अधिकतम राशि या प्रतिशत सीमा का उल्लेख नहीं है।",
                    "बिना सीमा के, एक छोटी गलती या विवाद आपको अनुबंध के मूल्य से कहीं बड़े दावों के जोखिम में डाल सकता है।",
                    "कुल देयता सीमा (जैसे पिछले 12 महीनों का शुल्क) जोड़ने और अप्रत्यक्ष नुकसान को बाहर रखने का अनुरोध करें।"
                )
                AppLanguage.TE -> listOf(
                    "బాధ్యత పరిమితి (Liability Cap) లేదు",
                    "ఆర్థిక బాధ్యతపై గరిష్ట మొత్తం లేదా శాతం పరిమితిని ఒప్పందంలో పేర్కొనలేదు.",
                    "పరిమితి లేకపోతే, ఒక చిన్న పొరపాటు లేదా వివాదం ఒప్పంద విలువ కంటే చాలా పెద్ద ఆర్థిక నష్టాలకు దారితీయవచ్చు.",
                    "మొత్తం బాధ్యత పరిమితిని (ఉదాహరణకు 12 నెలల రుసుము) చేర్చమని మరియు పరోక్ష నష్టాలను మినహాయించమని అడగండి."
                )
            }
            "missing_termination_notice" -> when (language) {
                AppLanguage.EN -> listOf(missing.title, missing.problem, missing.whyItMatters, missing.actionToTake)
                AppLanguage.KN -> listOf(
                    "ಪರಸ್ಪರ ರದ್ದತಿ ನೋಟಿಸ್ ಅವಧಿ ಕಾಣೆಯಾಗಿದೆ",
                    "ಒಪ್ಪಂದವನ್ನು ಕೊನೆಗೊಳಿಸಲು ಸ್ಪಷ್ಟ ಮುಂಚಿತ ಲಿಖಿತ ನೋಟಿಸ್ ಅವಧಿಯನ್ನು ನಿಗದಿಪಡಿಸಲಾಗಿಲ್ಲ.",
                    "ಅಸ್ಪಷ್ಟ ನಿರ್ಗಮನ ನಿಯಮಗಳು ನಿಮ್ಮನ್ನು ಅನಪೇಕ್ಷಿತ ಒಪ್ಪಂದದಲ್ಲಿ ಸಿಲುಕಿಸಬಹುದು ಅಥವಾ ಹಠಾತ್ ರದ್ದತಿಗೆ ದಾರಿ ಮಾಡಬಹುದು.",
                    "ಸಮತೋಲಿತ 30-60 ದಿನಗಳ ಲಿಖಿತ ನೋಟಿಸ್ ಅವಧಿಯನ್ನು ಸೇರಿಸಿ ಮತ್ತು ಪೂರ್ಣಗೊಂಡ ಕೆಲಸದ ಪಾವತಿಯನ್ನು ಖಚಿತಪಡಿಸಿ."
                )
                AppLanguage.HI -> listOf(
                    "पारस्परिक समाप्ति नोटिस अवधि अनुपस्थित",
                    "समझौते को समाप्त करने के लिए कोई स्पष्ट पूर्व लिखित नोटिस अवधि निर्दिष्ट नहीं है।",
                    "अस्पष्ट निकास नियम आपको अनचाहे अनुबंध में फंसा सकते हैं या दूसरे पक्ष को अचानक बाहर निकलने दे सकते हैं।",
                    "संतुलित 30-60 दिनों की लिखित नोटिस अवधि जोड़ें और पूर्ण कार्य का भुगतान सुनिश्चित करें।"
                )
                AppLanguage.TE -> listOf(
                    "పరస్పర రద్దు నోటీసు వ్యవధి లేదు",
                    "ఒప్పందాన్ని ముగించడానికి స్పష్టమైన ముందస్తు లిఖిత నోటీసు గడువు పేర్కొనబడలేదు.",
                    "అస్పష్టమైన నిష్క్రమణ నియమాలు మిమ్మల్ని అవాంఛిత ఒప్పందంలో బంధించవచ్చు లేదా అవతలి పక్షం అకస్మాత్తుగా తప్పుకోవడానికి అవకాశం ఇవ్వవచ్చు.",
                    "సమతుల్య 30-60 రోజుల లిఖిత నోటీసు వ్యవధిని చేర్చి, పూర్తయిన పనికి చెల్లింపును నిర్ధారించండి."
                )
            }
            "missing_cure_period" -> when (language) {
                AppLanguage.EN -> listOf(missing.title, missing.problem, missing.whyItMatters, missing.actionToTake)
                AppLanguage.KN -> listOf(
                    "ತಪ್ಪು ಸರಿಪಡಿಸುವ ಅವಧಿ (Cure Period) ಕಾಣೆಯಾಗಿದೆ",
                    "ದಂಡ ಅಥವಾ ರದ್ದತಿಗೂ ಮುನ್ನ ಆಕಸ್ಮಿಕ ತಪ್ಪನ್ನು ಸರಿಪಡಿಸಲು ಯಾವುದೇ ರಿಯಾಯಿತಿ ಅವಧಿ ನೀಡಿಲ್ಲ.",
                    "ಸಣ್ಣ ಆಡಳಿತಾತ್ಮಕ ವಿಳಂಬವನ್ನೂ ತಕ್ಷಣದ ಒಪ್ಪಂದ ಉಲ್ಲಂಘನೆಯಾಗಿ ಪರಿಗಣಿಸಬಹುದು.",
                    "ಸರಿಪಡಿಸಬಹುದಾದ ಲೋಪಗಳಿಗೆ 10-15 ವ್ಯವಹಾರ ದಿನಗಳ ಲಿಖಿತ ತಿದ್ದುಪಡಿ ಅವಧಿಯನ್ನು ಕೇಳಿ."
                )
                AppLanguage.HI -> listOf(
                    "उल्लंघन सुधार अवधि (Cure Period) अनुपस्थित",
                    "जुर्माने या समाप्ति से पहले अनजाने में हुई गलती सुधारने के लिए कोई ग्रेस पीरियड नहीं दिया गया है।",
                    "छोटी प्रशासनिक देरी को भी तुरंत अनुबंध उल्लंघन माना जा सकता है।",
                    "सुधार योग्य समस्याओं के लिए 10-15 कार्यदिवसों की लिखित सुधार अवधि मांगें।"
                )
                AppLanguage.TE -> listOf(
                    "లోప సవరణ వ్యవధి (Cure Period) లేదు",
                    "జరిమానాలు లేదా రద్దు అమలయ్యే ముందు అనుకోని పొరపాటును సరిదిద్దుకోవడానికి గ్రేస్ వ్యవధి లేదు.",
                    "చిన్న పరిపాలనా ఆలస్యాన్ని కూడా తక్షణ ఒప్పంద ఉల్లంఘనగా పరిగణించే ప్రమాదం ఉంది.",
                    "సవరించదగిన లోపాలకు 10-15 పనిదినాల లిఖిత సవరణ వ్యవధిని కోరండి."
                )
            }
            "missing_governing_law" -> when (language) {
                AppLanguage.EN -> listOf(missing.title, missing.problem, missing.whyItMatters, missing.actionToTake)
                AppLanguage.KN -> listOf(
                    "ಅನ್ವಯವಾಗುವ ಕಾನೂನು ಮತ್ತು ನ್ಯಾಯವ್ಯಾಪ್ತಿ ಕಾಣೆಯಾಗಿದೆ",
                    "ಯಾವ ರಾಜ್ಯ/ದೇಶದ ಕಾನೂನು ಅನ್ವಯಿಸುತ್ತದೆ ಅಥವಾ ವಿವಾದಗಳನ್ನು ಎಲ್ಲಿ ಬಗೆಹರಿಸಲಾಗುತ್ತದೆ ಎಂಬುದನ್ನು ಸ್ಪಷ್ಟಪಡಿಸಿಲ್ಲ.",
                    "ಭಿನ್ನಾಭಿಪ್ರಾಯ ಉಂಟಾದಾಗ ನ್ಯಾಯಾಲಯದ ವ್ಯಾಪ್ತಿಯ ಬಗ್ಗೆಯೇ ತಿಂಗಳುಗಟ್ಟಲೆ ಸಮಯ ಮತ್ತು ವೆಚ್ಚ ವ್ಯರ್ಥವಾಗಬಹುದು.",
                    "ಅನ್ವಯವಾಗುವ ಕಾನೂನು ಮತ್ತು ಇಬ್ಬರಿಗೂ ಅನುಕೂಲಕರವಾದ ನಗರದ ನ್ಯಾಯಾಲಯ/ಮಧ್ಯಸ್ಥಿಕೆ ಸ್ಥಳವನ್ನು ನಮೂದಿಸಿ."
                )
                AppLanguage.HI -> listOf(
                    "लागू कानून और विवाद स्थान अनुपस्थित",
                    "दस्तावेज़ में यह स्पष्ट नहीं है कि किस देश/राज्य का कानून लागू होगा या विवाद कहां सुलझाए जाएंगे।",
                    "विवाद होने पर दोनों पक्ष यह तय करने में महीनों और अतिरिक्त कानूनी खर्च गंवा सकते हैं कि कौन सा न्यायालय सुनवाई करेगा।",
                    "लागू कानून और न्यायालय या मध्यस्थता के लिए एक सुविधाजनक शहर निर्दिष्ट करें।"
                )
                AppLanguage.TE -> listOf(
                    "వర్తించే చట్టం మరియు వివాద వేదిక లేదు",
                    "ఏ రాష్ట్రం/దేశ చట్టం వర్తిస్తుందో లేదా వివాదాలు ఎక్కడ పరిష్కరించబడతాయో పత్రంలో స్పష్టంగా లేదు.",
                    "విభేదాలు తలెత్తితే ఏ కోర్టు విచారించాలో తేల్చుకోవడానికే నెలల సమయం మరియు అదనపు ఖర్చు వృథా కావచ్చు.",
                    "వర్తించే చట్టం మరియు కోర్టు లేదా మధ్యవర్తిత్వం కోసం అనుకూలమైన నగరాన్ని పేర్కొనండి."
                )
            }
            "missing_confidentiality_carveout" -> when (language) {
                AppLanguage.EN -> listOf(missing.title, missing.problem, missing.whyItMatters, missing.actionToTake)
                AppLanguage.KN -> listOf(
                    "ಗೌಪ್ಯತೆ ಮತ್ತು ವಿನಾಯಿತಿಗಳು ಕಾಣೆಯಾಗಿವೆ",
                    "ಸ್ಪಷ್ಟ ಗೌಪ್ಯತಾ ನಿಯಮಗಳು ಅಥವಾ ಸಾರ್ವಜನಿಕ/ಕಾನೂನುಬದ್ಧ ಬಹಿರಂಗಪಡಿಸುವಿಕೆಗೆ ವಿನಾಯಿತಿಗಳು ಇಲ್ಲ.",
                    "ನಿಮ್ಮ ಸೂಕ್ಷ್ಮ ವ್ಯವಹಾರ ಅಥವಾ ವೈಯಕ್ತಿಕ ದತ್ತಾಂಶ ಅಸುರಕ್ಷಿತವಾಗಿ ಉಳಿಯಬಹುದು ಅಥವಾ ಕಾನೂನುಬದ್ಧ ಹಂಚಿಕೆಗೆ ತಡೆಯಾಗಬಹುದು.",
                    "ಸಾರ್ವಜನಿಕ-ಡೊಮೇನ್ ಮತ್ತು ಕಾನೂನು ಅಗತ್ಯದ ವಿನಾಯಿತಿಗಳೊಂದಿಗೆ ಸಮತೋಲಿತ ಗೌಪ್ಯತಾ ರಕ್ಷಣೆ ಸೇರಿಸಿ."
                )
                AppLanguage.HI -> listOf(
                    "गोपनीयता और अपवाद अनुपस्थित",
                    "दस्तावेज़ में स्पष्ट गोपनीयता शर्तें या सार्वजनिक व कानूनी रूप से आवश्यक खुलासों के अपवाद नहीं हैं।",
                    "आपका संवेदनशील व्यावसायिक या व्यक्तिगत डेटा असुरक्षित रह सकता है, या अत्यधिक सख्त NDA सामान्य वैध खुलासों को रोक सकता है।",
                    "सार्वजनिक-डोमेन और कानूनी आवश्यकता के अपवादों के साथ संतुलित गोपनीयता सुरक्षा जोड़ें।"
                )
                AppLanguage.TE -> listOf(
                    "గోప్యత మరియు మినహాయింపులు లేవు",
                    "పత్రంలో స్పష్టమైన గోప్యతా నిబంధనలు లేదా బహిరంగ/చట్టపరమైన బహిర్గతాల మినహాయింపులు లేవు.",
                    "మీ సున్నితమైన వ్యాపార లేదా వ్యక్తిగత డేటాకు రక్షణ లోపించవచ్చు లేదా సాధారణ చట్టపరమైన బహిర్గతాలకు ఆటంకం కలగవచ్చు.",
                    "బహిరంగ సమాచారం మరియు చట్టపరమైన అవసరాల మినహాయింపులతో సమతుల్య గోప్యతా రక్షణను చేర్చండి."
                )
            }
            else -> when (language) {
                AppLanguage.EN -> listOf(missing.title, missing.problem, missing.whyItMatters, missing.actionToTake)
                AppLanguage.KN -> listOf(
                    "ಫೋರ್ಸ್ ಮೆಜೂರ್ (Force Majeure) ರಕ್ಷಣೆ ಕಾಣೆಯಾಗಿದೆ",
                    "ಯಾವುದೇ ಪಕ್ಷದ ನಿಯಂತ್ರಣಕ್ಕೂ ಮೀರಿದ ತುರ್ತು ಪರಿಸ್ಥಿತಿಗಳಿಂದಾಗುವ ವಿಳಂಬವನ್ನು ಕ್ಷಮಿಸುವ ಷರತ್ತು ಇಲ್ಲ.",
                    "ಪ್ರಾಕೃತಿಕ ವಿಕೋಪಗಳು, ವಿದ್ಯುತ್/ಇಂಟರ್ನೆಟ್ ವ್ಯತ್ಯಯ ಅಥವಾ ಸರ್ಕಾರಿ ನಿರ್ಬಂಧಗಳಿಂದ ಅನ್ಯಾಯದ ದಂಡ ವಿಧಿಸಬಹುದು.",
                    "ಪ್ರಮುಖ ಅಡೆತಡೆಗಳ ಸಮಯದಲ್ಲಿ ಗಡುವನ್ನು ಮುಂದೂಡುವ ಪ್ರಮಾಣಿತ Force Majeure ರಕ್ಷಣೆ ಸೇರಿಸಿ."
                )
                AppLanguage.HI -> listOf(
                    "फोर्स मेज्योर (अप्रत्याशित आपदा) सुरक्षा अनुपस्थित",
                    "किसी भी पक्ष के नियंत्रण से बाहर की आपात स्थितियों से होने वाली देरी को माफ करने वाला खंड नहीं है।",
                    "प्राकृतिक आपदाओं, बिजली/इंटरनेट बाधा या सरकारी प्रतिबंधों से अनुचित विलंब शुल्क लग सकता है।",
                    "बड़े व्यवधानों के दौरान समय-सीमा रोकने के लिए मानक Force Majeure सुरक्षा शामिल करें।"
                )
                AppLanguage.TE -> listOf(
                    "ఫోర్స్ మెజూర్ (విపత్తు) రక్షణ లేదు",
                    "ఇరు పక్షాల నియంత్రణకు మించిన అత్యవసర పరిస్థితుల వల్ల కలిగే ఆలస్యాన్ని మినహాయించే నిబంధన లేదు.",
                    "ప్రకృతి వైపరీత్యాలు, విద్యుత్/ఇంటర్నెట్ అంతరాయం లేదా ప్రభుత్వ ఆంక్షల వల్ల అన్యాయమైన ఆలస్య జరిమానాలు పడవచ్చు.",
                    "ప్రధాన అంతరాయాల సమయంలో పని గడువులను నిలిపివేసే ప్రామాణిక Force Majeure రక్షణను చేర్చండి."
                )
            }
        }

        return TranslatedMissingClause(
            source = missing,
            localizedTitle = title,
            localizedCategory = localizedCat,
            localizedImportanceLabel = importanceLabel,
            localizedProblem = problem,
            localizedWhyItMatters = why,
            localizedAction = action,
            suggestedWording = missing.suggestedWording,
            localizedDisclaimer = disclaimer
        )
    }

    private fun translateContradiction(
        conflict: Contradiction,
        language: AppLanguage,
        severityLabel: String
    ): TranslatedContradiction {
        val desc = conflict.description
        val localizedDesc = if (language == AppLanguage.EN) {
            desc
        } else {
            val daysMatch = Regex("""\((\d+)\s*days\s*vs\s*(\d+)\s*days\)""", RegexOption.IGNORE_CASE).find(desc)
            val fixedNoticeMatch = Regex("""Fixed\s+(\d+)-day""", RegexOption.IGNORE_CASE).find(desc)
            val asymmetricMatch = Regex("""with\s+(\d+)-day\s*notice""", RegexOption.IGNORE_CASE).find(desc)
            val venueMatch = Regex("""\(([^()]+?)\s+vs\s+([^()]+?)\)""").find(desc)

            when {
                desc.contains("termination/notice timelines", ignoreCase = true) && daysMatch != null -> {
                    val d1 = daysMatch.groupValues[1]
                    val d2 = daysMatch.groupValues[2]
                    when (language) {
                        AppLanguage.KN -> "ದಾಖಲೆಯಲ್ಲಿ ಪರಸ್ಪರ ವಿರುದ್ಧವಾದ ರದ್ದತಿ/ನೋಟಿಸ್ ಅವಧಿಗಳು ಕಂಡುಬಂದಿವೆ ($d1 ದಿನಗಳು ವಿರುದ್ಧ $d2 ದಿನಗಳು)."
                        AppLanguage.HI -> "दस्तावेज़ में परस्पर विरोधी समाप्ति/नोटिस समय-सीमा पाई गई ($d1 दिन बनाम $d2 दिन)।"
                        AppLanguage.TE -> "పత్రంలో పరస్పర విరుద్ధమైన రద్దు/నోటీసు గడువులు గుర్తించబడ్డాయి ($d1 రోజులు వర్సెస్ $d2 రోజులు)."
                        AppLanguage.EN -> desc
                    }
                }
                desc.contains("Fixed", ignoreCase = true) && fixedNoticeMatch != null -> {
                    val d = fixedNoticeMatch.groupValues[1]
                    when (language) {
                        AppLanguage.KN -> "ನಿಗದಿತ $d-ದಿನಗಳ ನೋಟಿಸ್ ನಿಯಮವು ತಕ್ಷಣದ/ನೋಟಿಸ್-ರಹಿತ ರದ್ದತಿ ಭಾಷೆಗೆ ವಿರುದ್ಧವಾಗಿದೆ."
                        AppLanguage.HI -> "निश्चित $d-दिन की नोटिस शर्त तत्काल/बिना-नोटिस समाप्ति भाषा के विपरीत है।"
                        AppLanguage.TE -> "నిర్ణీత $d-రోజుల నోటీసు నిబంధన తక్షణ/నోటీసు-రహిత రద్దు భాషకు విరుద్ధంగా ఉంది."
                        AppLanguage.EN -> desc
                    }
                }
                desc.contains("asymmetric termination", ignoreCase = true) && asymmetricMatch != null -> {
                    val d = asymmetricMatch.groupValues[1]
                    when (language) {
                        AppLanguage.KN -> "ಒಂದೇ ಷರತ್ತಿನಲ್ಲಿ ಅಸಮತೋಲಿತ ರದ್ದತಿ ನಿಯಮಗಳು: ನೋಟಿಸ್-ರಹಿತ ತಕ್ಷಣದ ರದ್ದತಿಯ ಜೊತೆಗೆ $d-ದಿನಗಳ ನೋಟಿಸ್ ಕಡ್ಡಾಯವಿದೆ."
                        AppLanguage.HI -> "एक ही खंड में असंतुलित समाप्ति शर्तें: बिना पूर्व सूचना तत्काल समाप्ति के साथ $d-दिन का नोटिस जोड़ा गया है।"
                        AppLanguage.TE -> "ఒకే నిబంధనలో అసమతుల్య రద్దు షరతులు: నోటీసు-రహిత తక్షణ రద్దుతో పాటు $d-రోజుల నోటీసు ఉంది."
                        AppLanguage.EN -> desc
                    }
                }
                desc.contains("invoice payment deadlines", ignoreCase = true) && daysMatch != null -> {
                    val d1 = daysMatch.groupValues[1]
                    val d2 = daysMatch.groupValues[2]
                    when (language) {
                        AppLanguage.KN -> "ಪರಸ್ಪರ ವಿರುದ್ಧವಾದ ಬಿಲ್ ಪಾವತಿ ಗಡುವುಗಳು ಪತ್ತೆಯಾಗಿವೆ ($d1 ದಿನಗಳು ವಿರುದ್ಧ $d2 ದಿನಗಳು)."
                        AppLanguage.HI -> "परस्पर विरोधी चालान भुगतान समय-सीमा पाई गई ($d1 दिन बनाम $d2 दिन)।"
                        AppLanguage.TE -> "పరస్పర విరుద్ధమైన ఇన్‌వాయిస్ చెల్లింపు గడువులు గుర్తించబడ్డాయి ($d1 రోజులు వర్సెస్ $d2 రోజులు)."
                        AppLanguage.EN -> desc
                    }
                }
                desc.contains("dispute venues", ignoreCase = true) && venueMatch != null -> {
                    val c1 = venueMatch.groupValues[1]
                    val c2 = venueMatch.groupValues[2]
                    when (language) {
                        AppLanguage.KN -> "ದಾಖಲೆಯಲ್ಲಿ ಪರಸ್ಪರ ವಿರುದ್ಧವಾದ ವಿವಾದ ನ್ಯಾಯಾಲಯ ಸ್ಥಳಗಳನ್ನು ಉಲ್ಲೇಖಿಸಲಾಗಿದೆ ($c1 ವಿರುದ್ಧ $c2)."
                        AppLanguage.HI -> "दस्तावेज़ में परस्पर विरोधी विवाद न्यायालय स्थानों का उल्लेख है ($c1 बनाम $c2)।"
                        AppLanguage.TE -> "పత్రంలో పరస్పర విరుద్ధమైన వివాద కోర్టు వేదికలు పేర్కొనబడ్డాయి ($c1 వర్సెస్ $c2)."
                        AppLanguage.EN -> desc
                    }
                }
                desc.contains("Liability limitation clause conflicts", ignoreCase = true) -> {
                    when (language) {
                        AppLanguage.KN -> "ಹೊಣೆಗಾರಿಕೆ ಮಿತಿ ಷರತ್ತು ದಾಖಲೆಯ ಬೇರೆ ಭಾಗದಲ್ಲಿರುವ ಮಿತಿರಹಿತ ಹೊಣೆಗಾರಿಕೆ ನಿಯಮದೊಂದಿಗೆ ಸಂಘರ್ಷಿಸುತ್ತದೆ."
                        AppLanguage.HI -> "देयता सीमा खंड दस्तावेज़ में कहीं अन्यत्र दी गई असीमित देयता शर्त से टकराता है।"
                        AppLanguage.TE -> "బాధ్యత పరిమితి నిబంధన పత్రంలో మరొక చోట ఉన్న అపరిమిత బాధ్యత నిబంధనతో విభేదిస్తుంది."
                        AppLanguage.EN -> desc
                    }
                }
                else -> when (language) {
                    AppLanguage.KN -> "ದಾಖಲೆಯ ಎರಡು ಷರತ್ತುಗಳ ನಡುವೆ ವಿರೋಧಾಭಾಸ ಪತ್ತೆಯಾಗಿದೆ; ಸಹಿ ಮಾಡುವ ಮೊದಲು ಸ್ಪಷ್ಟಪಡಿಸಿಕೊಳ್ಳಿ."
                    AppLanguage.HI -> "दस्तावेज़ के दो प्रावधानों के बीच विरोधाभास पाया गया है; हस्ताक्षर से पहले स्पष्टीकरण आवश्यक है।"
                    AppLanguage.TE -> "పత్రంలోని రెండు నిబంధనల మధ్య వైరుధ్యం గుర్తించబడింది; సంతకం చేసే ముందు స్పష్టత తీసుకోండి."
                    AppLanguage.EN -> desc
                }
            }
        }

        return TranslatedContradiction(
            source = conflict,
            localizedSeverityLabel = severityLabel,
            localizedDescription = localizedDesc,
            originalClauseA = conflict.clauseA,
            originalClauseB = conflict.clauseB
        )
    }

    private fun buildLocalizedSummary(
        doc: DocumentAnalysis,
        activeText: String,
        findings: List<TranslatedRiskFinding>,
        language: AppLanguage
    ): String {
        val wordCount = Regex("""[\p{L}\p{N}]+""").findAll(activeText).count()
        val segmentCount = RuleBasedLegalAnalyzer.splitIntoSegments(activeText).size.coerceAtLeast(findings.size)
        val highCount = findings.count { it.sourceClause.riskLevel == RiskLevel.HIGH }
        val medCount = findings.count { it.sourceClause.riskLevel == RiskLevel.MEDIUM }
        val categories = findings.map { it.localizedCategory }.distinct().joinToString(", ")
        val deadlines = durationRegex.findAll(activeText).map { it.value.trim() }.distinct().take(4).toList()
        val amounts = moneyOrPercentRegex.findAll(activeText).map { it.value.trim() }.distinct().take(4).toList()
        val riskLabel = LocalizedStrings.get(language).riskLabel(doc.overallRiskLevel)

        val localizedSummary = buildString {
            val isIndet = doc.riskScore < 0 || doc.analysisStatus == com.example.domain.model.DocumentAnalysisStatus.UNDETERMINED
            val scoreStr = if (isIndet) localizedUnableToDetermine(language) else "${doc.riskScore}/100"
            val rLabel = if (isIndet) localizedUnableToDetermine(language) else riskLabel
            when (language) {
                AppLanguage.EN -> {
                    append("Reviewed \"${doc.fileName}\" ($wordCount words across $segmentCount clauses). Overall assessment: $rLabel ($scoreStr).")
                    when {
                        isIndet -> append(" Insufficient contractual evidence to score risk reliably.")
                        findings.isNotEmpty() -> append(" LexGuard identified ${findings.size} provision(s) ($highCount high-risk, $medCount medium-risk) covering $categories.")
                        else -> append(" ${LegalDocumentValidator.ZERO_RISKS_NOTICE}")
                    }
                    if (doc.contradictions.isNotEmpty()) {
                        append(" Found ${doc.contradictions.size} internal contradiction(s) requiring clarification.")
                    }
                    if (deadlines.isNotEmpty()) append(" Key timelines: ${deadlines.joinToString(", ")}.")
                    if (amounts.isNotEmpty()) append(" Financial terms: ${amounts.joinToString(", ")}.")
                }
                AppLanguage.KN -> {
                    append("\"${doc.fileName}\" ದಾಖಲೆಯನ್ನು ($wordCount ಪದಗಳು, $segmentCount ಷರತ್ತುಗಳು) ವಿಶ್ಲೇಷಿಸಲಾಗಿದೆ; ಮೌಲ್ಯಮಾಪನ: $rLabel ($scoreStr).")
                    when {
                        isIndet -> append(" ನಿಖರವಾದ ಅಪಾಯ ಅಂಕ ನೀಡಲು ಸಾಕಷ್ಟು ಕಾನೂನು ಆಧಾರಗಳು ಕಂಡುಬಂದಿಲ್ಲ.")
                        findings.isNotEmpty() -> append(" ಒಟ್ಟು ${findings.size} ಪ್ರಮುಖ ಷರತ್ತುಗಳನ್ನು ಗುರುತಿಸಲಾಗಿದೆ ($highCount ಹೆಚ್ಚಿನ ಅಪಾಯ, $medCount ಮಧ್ಯಮ ಅಪಾಯ; ವಿಷಯಗಳು: $categories).")
                        else -> append(" ವಿಶ್ಲೇಷಿಸಿದ ಪಠ್ಯದಲ್ಲಿ ಯಾವುದೇ ನಿರ್ದಿಷ್ಟ ಅಪಾಯಗಳು ಗುರುತಿಸಲ್ಪಟ್ಟಿಲ್ಲ.")
                    }
                    if (doc.contradictions.isNotEmpty()) append(" ಸಹಿ ಮಾಡುವ ಮೊದಲು ಸ್ಪಷ್ಟಪಡಿಸಬೇಕಾದ ${doc.contradictions.size} ಆಂತರಿಕ ವಿರೋಧಾಭಾಸಗಳು ಪತ್ತೆಯಾಗಿವೆ.")
                    if (deadlines.isNotEmpty()) append(" ಪ್ರಮುಖ ಗಡುವುಗಳು: ${deadlines.joinToString(", ")}.")
                    if (amounts.isNotEmpty()) append(" ಆರ್ಥಿಕ ನಿಯಮಗಳು: ${amounts.joinToString(", ")}.")
                }
                AppLanguage.HI -> {
                    append("\"${doc.fileName}\" दस्तावेज़ ($wordCount शब्द, $segmentCount खंड) की समीक्षा की गई; मूल्यांकन: $rLabel ($scoreStr)।")
                    when {
                        isIndet -> append(" विश्वसनीय जोखिम स्कोर तय करने के लिए पर्याप्त अनुबंध संबंधी प्रमाण नहीं मिले।")
                        findings.isNotEmpty() -> append(" LexGuard ने ${findings.size} महत्वपूर्ण प्रावधान चिह्नित किए ($highCount उच्च जोखिम, $medCount मध्यम जोखिम; श्रेणियां: $categories)।")
                        else -> append(" विश्लेषित सामग्री में कोई विशिष्ट जोखिम नहीं पाया गया।")
                    }
                    if (doc.contradictions.isNotEmpty()) append(" हस्ताक्षर से पहले स्पष्ट करने योग्य ${doc.contradictions.size} आंतरिक विरोधाभास भी मिले।")
                    if (deadlines.isNotEmpty()) append(" मुख्य समय-सीमा: ${deadlines.joinToString(", ")}।")
                    if (amounts.isNotEmpty()) append(" वित्तीय शर्तें: ${amounts.joinToString(", ")}।")
                }
                AppLanguage.TE -> {
                    append("\"${doc.fileName}\" పత్రాన్ని ($wordCount పదాలు, $segmentCount నిబంధనలు) సమీక్షించబడింది; అంచనా: $rLabel ($scoreStr).")
                    when {
                        isIndet -> append(" ఖచ్చితమైన ప్రమాద స్కోర్ ఇవ్వడానికి తగిన న్యాయ ఆధారాలు కనుగొనబడలేదు.")
                        findings.isNotEmpty() -> append(" LexGuard ${findings.size} ముఖ్య నిబంధనలను గుర్తించింది ($highCount అధిక ప్రమాదం, $medCount మధ్యస్థ ప్రమాదం; విభాగాలు: $categories).")
                        else -> append(" విశ్లేషించిన పాఠ్యంలో నిర్దిష్ట ప్రమాదాలు ఏవీ గుర్తించబడలేదు.")
                    }
                    if (doc.contradictions.isNotEmpty()) append(" సంతకం చేసే ముందు స్పష్టం చేయాల్సిన ${doc.contradictions.size} అంతర్గత వైరుధ్యాలు కనుగొనబడ్డాయి.")
                    if (deadlines.isNotEmpty()) append(" ముఖ్య గడువులు: ${deadlines.joinToString(", ")}.")
                    if (amounts.isNotEmpty()) append(" ఆర్థిక నిబంధనలు: ${amounts.joinToString(", ")}.")
                }
            }
        }
        return localizedSummary.trim()
    }

    private fun buildPracticalRecommendations(
        findings: List<TranslatedRiskFinding>,
        missing: List<TranslatedMissingClause>,
        contradictions: List<TranslatedContradiction>,
        language: AppLanguage
    ): List<String> {
        return buildList {
            findings
                .filter { it.sourceClause.riskLevel != RiskLevel.LOW }
                .take(4)
                .forEach { add(it.localizedRecommendation) }

            if (contradictions.isNotEmpty()) {
                add(
                    when (language) {
                        AppLanguage.EN -> "Resolve ${contradictions.size} conflicting clause(s) so payment, notice, and venue terms align."
                        AppLanguage.KN -> "ಪಾವತಿ, ನೋಟಿಸ್ ಮತ್ತು ನ್ಯಾಯಾಲಯದ ನಿಯಮಗಳು ಹೊಂದಾಣಿಕೆಯಾಗುವಂತೆ ${contradictions.size} ವಿರೋಧಾಭಾಸ(ಗಳನ್ನು) ಬಗೆಹರಿಸಿ."
                        AppLanguage.HI -> "भुगतान, नोटिस और न्यायालय शर्तों में एकरूपता के लिए ${contradictions.size} परस्पर विरोधी खंड(खंडों) का समाधान करें।"
                        AppLanguage.TE -> "చెల్లింపు, నోటీసు మరియు కోర్టు నిబంధనలు సరిపోయేలా ${contradictions.size} విరుద్ధ అంశం(లను) పరిష్కరించండి."
                    }
                )
            }

            missing
                .filter { it.source.importance != RiskLevel.LOW }
                .take(3)
                .forEach { add(it.localizedAction) }

            if (isEmpty()) {
                when (language) {
                    AppLanguage.EN -> {
                        add("Confirm party names, payment dates, and signature blocks before signing.")
                        add("Retain a signed copy in your LexGuard vault for future compliance reference.")
                    }
                    AppLanguage.KN -> {
                        add("ಸಹಿ ಮಾಡುವ ಮೊದಲು ಪಕ್ಷಗಳ ಹೆಸರುಗಳು, ಪಾವತಿ ದಿನಾಂಕಗಳು ಮತ್ತು ಸಹಿ ವಿಭಾಗಗಳನ್ನು ದೃಢೀಕರಿಸಿ.")
                        add("ಭವಿಷ್ಯದ ಉಲ್ಲೇಖಕ್ಕಾಗಿ ಸಹಿ ಮಾಡಿದ ಪ್ರತಿಯನ್ನು ನಿಮ್ಮ LexGuard ವಾಲ್ಟ್‌ನಲ್ಲಿ ಸುರಕ್ಷಿತವಾಗಿಡಿ.")
                    }
                    AppLanguage.HI -> {
                        add("हस्ताक्षर से पहले पक्षों के नाम, भुगतान तिथियां और हस्ताक्षर अनुभाग की पुष्टि करें।")
                        add("भविष्य के संदर्भ के लिए हस्ताक्षरित प्रति को अपने LexGuard वॉल्ट में सुरक्षित रखें।")
                    }
                    AppLanguage.TE -> {
                        add("సంతకం చేసే ముందు పక్షాల పేర్లు, చెల్లింపు తేదీలు మరియు సంతకం విభాగాలను నిర్ధారించండి.")
                        add("భవిష్యత్ అవసరాల కోసం సంతకం చేసిన ప్రతిని మీ LexGuard వాల్ట్‌లో భద్రపరచండి.")
                    }
                }
            }
        }.distinct().take(6)
    }

    private fun appendEvidenceSuffix(base: String, figures: String, language: AppLanguage): String {
        if (figures.isBlank()) return base
        return when (language) {
            AppLanguage.EN -> "$base Referenced figures/timelines: $figures."
            AppLanguage.KN -> "$base ಉಲ್ಲೇಖಿಸಲಾದ ಮೌಲ್ಯಗಳು/ಅವಧಿ: $figures."
            AppLanguage.HI -> "$base संदर्भित मूल्य/समय-सीमा: $figures."
            AppLanguage.TE -> "$base ప్రస్తావించిన విలువలు/గడువు: $figures."
        }
    }

    private fun extractEvidenceTokens(text: String): List<String> {
        val durations = durationRegex.findAll(text).map { it.value.trim() }.toList()
        val dates = dateRegex.findAll(text).map { it.value.trim() }.toList()
        val money = moneyOrPercentRegex.findAll(text).map { it.value.trim() }.toList()
        return (durations + dates + money).distinct()
    }
}
