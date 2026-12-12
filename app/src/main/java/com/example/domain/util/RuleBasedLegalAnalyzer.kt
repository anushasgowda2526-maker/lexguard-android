package com.example.domain.util

import com.example.domain.i18n.LocalizedStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.Contradiction
import com.example.domain.model.LegalAnalysisOutput
import com.example.domain.model.QaMessage
import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel

object RuleBasedLegalAnalyzer {

    private data class ClauseRule(
        val id: String,
        val title: String,
        val category: String,
        val baseLevel: RiskLevel,
        val triggers: List<String>,
        val mitigatingTriggers: List<String> = emptyList(),
        val highRiskEscalators: List<String> = emptyList(),
        val explanationBuilder: (excerpt: String, extractedEvidence: List<String>, escalated: Boolean, mitigated: Boolean) -> String,
        val recommendation: String
    )

    data class TextSegment(
        val text: String,
        val start: Int,
        val end: Int
    )

    private enum class QuestionIntent(val keywords: List<String>, val displayName: String) {
        SUMMARY(
            keywords = listOf("summary", "summarize", "overview", "overall", "brief", "highlights", "ಸಾರಾಂಶ", "सारांश", "సారాంశం"),
            displayName = "Document Overview & Summary"
        ),
        RISKY_CLAUSES(
            keywords = listOf("risky", "risk", "risks", "key risk", "main risk", "dangerous", "red flag", "red flags", "ಅಪಾಯಕಾರಿ", "जोखिम", "ప్రమాదకరమైన"),
            displayName = "Risky Clauses & Protections"
        ),
        PENALTY(
            keywords = listOf("penalty", "penalties", "fine", "fines", "late fee", "liquidated", "damages", "forfeit", "forfeiture", "surcharge", "interest", "miss", "missed", "overdue", "default", "ದಂಡ", "जुर्माना", "దండన", "జరిమానా"),
            displayName = "Penalties, Interest & Liquidated Damages"
        ),
        DEADLINE(
            keywords = listOf("deadline", "deadlines", "due date", "due", "timeline", "schedule", "expire", "expiry", "expiration", "expires", "duration", "term", "effective date", "when", "how long", "ಗಡುವು", "ದಿನಾಂಕ", "समय सीमा", "तारीख", "గడువు", "తేదీ"),
            displayName = "Deadlines, Dates & Contract Duration"
        ),
        TERMINATION(
            keywords = listOf("terminate", "termination", "cancel", "cancellation", "notice", "exit", "convenience", "without cause", "cure", "end", "ರದ್ದತಿ", "ನೋಟಿಸ್", "समाप्ति", "नोटिस", "రద్దు", "నోటీసు"),
            displayName = "Termination & Notice Period"
        ),
        LIABILITY(
            keywords = listOf("liability", "liable", "indemnify", "indemnification", "indemnity", "hold harmless", "cap", "capped", "uncapped", "unlimited", "ಹೊಣೆಗಾರಿಕೆ", "देयता", "బాధ్యత"),
            displayName = "Liability & Indemnification"
        ),
        OBLIGATION(
            keywords = listOf("obligation", "obligations", "duty", "duties", "must", "shall", "required", "responsible", "responsibility", "responsibilities", "deliver", "deliverable", "deliverables", "covenant", "undertake", "agree", "agrees", "agreeing", "ಕರ್ತವ್ಯ", "ಜವಾಬ್ದಾರಿ", "दायित्व", "कर्तव्य", "బాధ్యత"),
            displayName = "Party Obligations & Deliverables"
        ),
        PAYMENT(
            keywords = listOf("payment", "pay", "fee", "fees", "price", "cost", "amount", "invoice", "compensation", "retainer", "royalty", "billing", "salary", "inr", "usd", "ಪಾವತಿ", "ಶುಲ್ಕ", "भुगतान", "शुल्क", "చెల్లింపు", "రుసుము"),
            displayName = "Payment & Financial Terms"
        ),
        CONFIDENTIALITY(
            keywords = listOf("confidential", "confidentiality", "nda", "non-disclosure", "privacy", "personal data", "secret", "proprietary", "pii", "ಗೌಪ್ಯತೆ", "गोपनीयता", "గోప్యత"),
            displayName = "Confidentiality & Data Privacy"
        ),
        IP(
            keywords = listOf("intellectual property", "ip", "copyright", "patent", "trademark", "ownership", "work made for hire", "license", "assignment"),
            displayName = "Intellectual Property & Ownership"
        ),
        JURISDICTION(
            keywords = listOf("governing law", "jurisdiction", "court", "courts", "arbitration", "venue", "seat", "dispute", "litigation", "ನ್ಯಾಯವ್ಯಾಪ್ತಿ", "अधिकार क्षेत्र", "అధికార పరిధి"),
            displayName = "Governing Law & Dispute Resolution"
        ),
        RENEWAL(
            keywords = listOf("renew", "renewal", "auto-renew", "automatically renew", "evergreen", "lock-in", "non-cancellable"),
            displayName = "Renewal & Lock-In Terms"
        ),
        CONTRADICTION(
            keywords = listOf("contradiction", "contradictions", "conflict", "conflicts", "conflicting", "mismatch", "inconsistent", "discrepancy"),
            displayName = "Contradictions & Conflicts"
        ),
        NON_COMPETE(
            keywords = listOf("non-compete", "noncompete", "exclusivity", "exclusive", "restraint", "competing", "non-solicitation"),
            displayName = "Non-Compete & Exclusivity"
        )
    }

    private val stopWords = setOf(
        "what", "when", "where", "which", "whom", "whose", "why", "how", "does", "did", "do",
        "is", "are", "was", "were", "be", "been", "being", "have", "has", "had", "can", "could",
        "will", "would", "should", "may", "might", "the", "a", "an", "and", "or", "but", "if",
        "in", "on", "at", "to", "for", "of", "by", "from", "with", "about", "into", "under",
        "this", "that", "these", "those", "there", "here", "any", "all", "some", "it", "its",
        "they", "them", "their", "we", "us", "our", "you", "your", "he", "she", "him", "her",
        "his", "also", "else", "more", "only", "very", "much", "many", "such", "same", "other",
        "whether", "yes", "no", "not", "contract", "agreement", "document", "clause", "clauses",
        "section", "sections", "tell", "me", "explain", "please", "give", "show", "find", "list",
        "mention", "mentions", "mentioned", "say", "says", "provide", "provides", "provided"
    )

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

    private val clauseRules = listOf(
        ClauseRule(
            id = "liability",
            title = "Indemnification & Liability Exposure",
            category = "Liability",
            baseLevel = RiskLevel.MEDIUM,
            triggers = listOf("unlimited liability", "indemnify", "indemnification", "hold harmless", "uncapped", "all claims and losses", "consequential damages", "liable for", "aggregate liability"),
            mitigatingTriggers = listOf("shall not exceed", "limited to", "liability cap", "capped at", "aggregate liability shall not exceed"),
            highRiskEscalators = listOf("unlimited", "uncapped", "all claims", "consequential", "indirect damages", "solely liable", "without limitation"),
            explanationBuilder = { _, evidence, escalated, mitigated ->
                val detail = if (evidence.isNotEmpty()) " Referenced figures/limits: ${evidence.joinToString(", ")}." else ""
                when {
                    escalated -> "Detected uncapped or broad indemnification language exposing the party to disproportionate financial liability.$detail"
                    mitigated -> "Liability/indemnity clause includes an explicit cap or limitation wording.$detail Verify whether mutual carve-outs apply."
                    else -> "Imposes indemnification or liability responsibility on a party.$detail Confirm aggregate caps and exclusion of indirect damages."
                }
            },
            recommendation = "Cap total aggregate liability to fees paid in the preceding 12 months, make indemnities mutual, and exclude indirect/consequential damages."
        ),
        ClauseRule(
            id = "termination",
            title = "Termination & Notice Conditions",
            category = "Termination",
            baseLevel = RiskLevel.MEDIUM,
            triggers = listOf("terminate", "termination", "without cause", "for convenience", "immediate termination", "sole discretion", "without prior notice", "cancel this agreement"),
            mitigatingTriggers = listOf("mutual written", "30 days", "60 days", "90 days", "either party may terminate", "cure period"),
            highRiskEscalators = listOf("immediate", "without cause", "sole discretion", "without prior notice", "at any time without"),
            explanationBuilder = { _, evidence, escalated, mitigated ->
                val detail = if (evidence.isNotEmpty()) " Extracted notice/timeline values: ${evidence.joinToString(", ")}." else ""
                when {
                    escalated -> "Allows unilateral or immediate termination with minimal or zero advance notice, creating high continuity risk.$detail"
                    mitigated -> "Termination clause defines notice/cure mechanics.$detail Verify balanced termination rights and post-termination fee settlement."
                    else -> "Establishes termination conditions and exit rights.$detail Confirm notice symmetry and payment for completed milestones."
                }
            },
            recommendation = "Require mutual 30-to-60 day written notice, a written cure period for curable breaches, and pro-rata payment for work completed."
        ),
        ClauseRule(
            id = "penalty",
            title = "Penalties, Late Fees & Liquidated Damages",
            category = "Penalties",
            baseLevel = RiskLevel.MEDIUM,
            triggers = listOf("penalty", "penalties", "late fee", "liquidated damages", "default interest", "interest at", "forfeit", "forfeiture", "surcharge", "fine of"),
            highRiskEscalators = listOf("forfeit", "forfeiture", "compound", "daily penalty", "double", "100%"),
            explanationBuilder = { _, evidence, escalated, _ ->
                val detail = if (evidence.isNotEmpty()) " Financial rates/amounts in clause: ${evidence.joinToString(", ")}." else ""
                if (escalated) {
                    "Contains severe forfeiture or compounding financial penalty terms upon delay or default.$detail"
                } else {
                    "Specifies financial penalties, interest, or liquidated damages for non-performance or late payment.$detail"
                }
            },
            recommendation = "Add a 10-business-day written cure period before penalties accrue and cap liquidated damages to a reasonable percentage."
        ),
        ClauseRule(
            id = "ip",
            title = "Intellectual Property Assignment & Licensing",
            category = "IP Rights",
            baseLevel = RiskLevel.MEDIUM,
            triggers = listOf("irrevocable assignment", "all intellectual property", "work made for hire", "perpetual worldwide", "intellectual property", "assigns all rights", "background ip"),
            mitigatingTriggers = listOf("pre-existing ip", "background ip remains", "upon full payment"),
            highRiskEscalators = listOf("irrevocable", "all intellectual property", "work made for hire", "perpetual worldwide"),
            explanationBuilder = { _, _, escalated, mitigated ->
                when {
                    escalated && !mitigated -> "Transfers broad or perpetual IP ownership without carving out pre-existing/background tools or conditioning transfer on full payment."
                    mitigated -> "Addresses IP ownership with carve-out or payment conditions. Confirm background IP licensing scope."
                    else -> "Defines intellectual property ownership or licensing obligations between the parties."
                }
            },
            recommendation = "Restrict IP assignment strictly to custom deliverables upon full receipt of payment and explicitly retain pre-existing background IP."
        ),
        ClauseRule(
            id = "renewal_deadline",
            title = "Deadlines, Lock-In & Renewal Schedule",
            category = "Deadlines & Renewal",
            baseLevel = RiskLevel.MEDIUM,
            triggers = listOf("automatically renew", "auto-renew", "evergreen", "lock-in", "non-cancellable", "deadline", "no later than", "expires on", "within "),
            mitigatingTriggers = listOf("written renewal confirmation", "mutual agreement to extend"),
            highRiskEscalators = listOf("non-cancellable", "evergreen", "lock-in"),
            explanationBuilder = { excerpt, evidence, escalated, _ ->
                val detail = if (evidence.isNotEmpty()) " Extracted dates/timelines: ${evidence.joinToString(", ")}." else ""
                when {
                    escalated -> "Imposes strict lock-in or non-cancellable renewal commitment.$detail"
                    excerpt.contains("renew", ignoreCase = true) -> "Contains automatic or fixed renewal timing.$detail Ensure cancellation notice windows are calendared."
                    else -> "Specifies binding performance deadlines or statutory timeframes.$detail"
                }
            },
            recommendation = "Replace silent auto-renewal with written confirmation or require 30-day advance renewal reminders."
        ),
        ClauseRule(
            id = "non_compete",
            title = "Non-Compete & Exclusivity Covenant",
            category = "Restrictive Covenant",
            baseLevel = RiskLevel.MEDIUM,
            triggers = listOf("non-compete", "exclusivity", "exclusive right", "shall not engage", "competing business", "restraint", "non-solicitation"),
            highRiskEscalators = listOf("worldwide", "perpetual", "any competing"),
            explanationBuilder = { _, evidence, escalated, _ ->
                val detail = if (evidence.isNotEmpty()) " Scope/duration noted: ${evidence.joinToString(", ")}." else ""
                if (escalated) {
                    "Broad exclusivity or non-compete covenant that may overly restrict future commercial work.$detail"
                } else {
                    "Restricts competing engagements or client solicitation for a defined scope/period.$detail Verify enforceability under applicable law."
                }
            },
            recommendation = "Narrow non-compete/exclusivity scope strictly to direct project conflicts during the active term only."
        ),
        ClauseRule(
            id = "payment",
            title = "Payment & Financial Obligations",
            category = "Financial",
            baseLevel = RiskLevel.LOW,
            triggers = listOf("payment", "invoice", "fee", "fees", "consideration", "retainer", "royalty", "compensation", "net 15", "net 30", "net 45", "net 60"),
            highRiskEscalators = listOf("non-refundable", "withhold all payment", "sole discretion to withhold"),
            explanationBuilder = { _, evidence, escalated, _ ->
                val detail = if (evidence.isNotEmpty()) " Amounts/timelines detected: ${evidence.joinToString(", ")}." else ""
                if (escalated) {
                    "Contains potentially one-sided payment withholding or non-refundable fee terms.$detail"
                } else {
                    "Defines payment schedule, fee amounts, or invoicing obligations.$detail"
                }
            },
            recommendation = "Ensure undisputed invoice portions are paid on schedule and dispute procedures for disputed line items are clearly stated."
        ),
        ClauseRule(
            id = "confidentiality",
            title = "Confidentiality & Data Protection",
            category = "Privacy",
            baseLevel = RiskLevel.LOW,
            triggers = listOf("confidential", "non-disclosure", "personal data", "privacy", "proprietary information", "trade secret"),
            highRiskEscalators = listOf("in perpetuity", "perpetual confidentiality"),
            explanationBuilder = { _, evidence, escalated, _ ->
                val detail = if (evidence.isNotEmpty()) " Duration/metrics referenced: ${evidence.joinToString(", ")}." else ""
                if (escalated) {
                    "Imposes perpetual confidentiality obligations without a defined sunset period.$detail"
                } else {
                    "Establishes confidentiality and data protection obligations.$detail Verify PII redaction compliance and standard public-domain carve-outs."
                }
            },
            recommendation = "Include standard carve-outs for publicly available information, prior knowledge, and legally compelled disclosures."
        ),
        ClauseRule(
            id = "jurisdiction",
            title = "Governing Law & Dispute Resolution",
            category = "Jurisdiction",
            baseLevel = RiskLevel.LOW,
            triggers = listOf("governing law", "arbitration", "jurisdiction", "courts of", "dispute resolution", "exclusive venue"),
            explanationBuilder = { _, _, _, _ ->
                "Specifies the governing law, court venue, or arbitration forum for resolving disputes under this document."
            },
            recommendation = "Confirm a mutually accessible seat of arbitration/court venue and a pre-dispute executive escalation window."
        )
    )

    fun analyze(
        maskedText: String,
        fileName: String,
        language: AppLanguage
    ): LegalAnalysisOutput {
        val validation = LegalDocumentValidator.validate(maskedText, fileName)
        if (!validation.isValidLegal) {
            return LegalAnalysisOutput(
                overallRiskLevel = RiskLevel.LOW,
                riskScore = -1,
                summary = validation.rejectionMessage ?: LegalDocumentValidator.NON_LEGAL_REJECTION_MESSAGE,
                clauses = emptyList(),
                contradictions = emptyList(),
                isSampleAi = true,
                aiSourceLabel = "LexGuard On-Device Legal Engine",
                isValidLegalDocument = false,
                isIndeterminate = false,
                documentType = "Non-Legal Content",
                validationMessage = validation.rejectionMessage ?: LegalDocumentValidator.NON_LEGAL_REJECTION_MESSAGE
            )
        }

        val segments = splitIntoSegments(maskedText)
        val wordCount = countWords(maskedText)
        val detectedClauses = mutableListOf<RiskClause>()
        val usedRanges = mutableListOf<IntRange>()

        for (seg in segments) {
            val matchedRule = findBestRuleForSegment(seg.text)
            if (matchedRule != null && usedRanges.none { overlaps(it, seg.start..seg.end) }) {
                val lower = seg.text.lowercase()
                val escalated = matchedRule.highRiskEscalators.any { lower.contains(it) }
                val mitigated = matchedRule.mitigatingTriggers.any { lower.contains(it) }

                val finalLevel = when {
                    escalated -> RiskLevel.HIGH
                    matchedRule.baseLevel == RiskLevel.HIGH && mitigated -> RiskLevel.MEDIUM
                    matchedRule.baseLevel == RiskLevel.MEDIUM && mitigated && matchedRule.id == "liability" -> RiskLevel.LOW
                    else -> matchedRule.baseLevel
                }

                val evidence = extractEvidenceTokens(seg.text)
                val location = LegalDocumentValidator.locateReference(maskedText, seg.start)
                usedRanges += (seg.start..seg.end)

                detectedClauses += RiskClause(
                    clauseTitle = matchedRule.title,
                    clauseExcerpt = seg.text.take(280),
                    riskLevel = finalLevel,
                    category = matchedRule.category,
                    explanation = matchedRule.explanationBuilder(seg.text, evidence, escalated, mitigated),
                    recommendation = matchedRule.recommendation,
                    startOffset = seg.start,
                    endOffset = seg.end,
                    pageNumber = location.pageNumber,
                    sectionRef = location.sectionRef
                )
            }
            if (detectedClauses.size >= 14) break
        }

        // Capture substantive strict obligations only when explicit risk rules didn't dominate
        if (detectedClauses.size < 4) {
            val obligationRegex = Regex("""\b(?:shall|must|agrees?\s+to|undertakes?\s+to|is\s+obligated\s+to|warrants?)\b""", RegexOption.IGNORE_CASE)
            for (seg in segments) {
                if (detectedClauses.size >= 6) break
                if (usedRanges.none { overlaps(it, seg.start..seg.end) } && obligationRegex.containsMatchIn(seg.text)) {
                    val evidence = extractEvidenceTokens(seg.text)
                    val isStrict = seg.text.contains("at all times", true) ||
                        seg.text.contains("sole expense", true) ||
                        seg.text.contains("solely", true)
                    val location = LegalDocumentValidator.locateReference(maskedText, seg.start)
                    usedRanges += (seg.start..seg.end)
                    detectedClauses += RiskClause(
                        clauseTitle = "Contractual Obligation",
                        clauseExcerpt = seg.text.take(280),
                        riskLevel = if (isStrict) RiskLevel.MEDIUM else RiskLevel.LOW,
                        category = "Obligation",
                        explanation = buildString {
                            append("Binding obligation detected in document text.")
                            if (evidence.isNotEmpty()) append(" Key figures/timelines: ${evidence.joinToString(", ")}.")
                        },
                        recommendation = "Verify deliverables, acceptance criteria, and compliance timelines match operational capacity.",
                        startOffset = seg.start,
                        endOffset = seg.end,
                        pageNumber = location.pageNumber,
                        sectionRef = location.sectionRef
                    )
                }
            }
        }

        val sortedClauses = detectedClauses.sortedWith(
            compareByDescending<RiskClause> { it.riskLevel.weight }.thenBy { it.startOffset }
        )

        val contradictions = detectContradictions(segments)

        val isIndeterminate = sortedClauses.isEmpty() &&
            contradictions.isEmpty() &&
            (wordCount < 25 && validation.documentType == LegalDocumentValidator.UNABLE_TO_DETERMINE)

        val highCount = sortedClauses.count { it.riskLevel == RiskLevel.HIGH }
        val medCount = sortedClauses.count { it.riskLevel == RiskLevel.MEDIUM }
        val lowCount = sortedClauses.count { it.riskLevel == RiskLevel.LOW }

        val rawScore = when {
            isIndeterminate -> -1
            sortedClauses.isEmpty() && contradictions.isEmpty() -> 0
            else -> (14 + highCount * 22 + medCount * 10 + lowCount * 3 + contradictions.size * 15).coerceIn(10, 96)
        }

        val overallRisk = when {
            isIndeterminate -> RiskLevel.LOW
            rawScore >= 65 || highCount >= 2 -> RiskLevel.HIGH
            rawScore >= 35 || highCount == 1 || medCount >= 2 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        val deadlines = durationRegex.findAll(maskedText).map { it.value.trim() }.distinct().take(4).toList()
        val amounts = moneyOrPercentRegex.findAll(maskedText).map { it.value.trim() }.distinct().take(4).toList()

        val summary = buildDocumentSpecificSummary(
            language = language,
            fileName = fileName,
            wordCount = wordCount,
            segmentCount = segments.size,
            overallRisk = overallRisk,
            score = rawScore,
            isIndeterminate = isIndeterminate,
            documentType = validation.documentType,
            clauses = sortedClauses,
            contradictions = contradictions,
            deadlines = deadlines,
            amounts = amounts
        )

        return LegalAnalysisOutput(
            overallRiskLevel = overallRisk,
            riskScore = rawScore,
            summary = summary,
            clauses = sortedClauses,
            contradictions = contradictions,
            isSampleAi = true,
            aiSourceLabel = "LexGuard On-Device Legal Engine — Grounded clause, penalty, deadline & contradiction review.",
            isValidLegalDocument = true,
            isIndeterminate = isIndeterminate,
            documentType = validation.documentType,
            validationMessage = null
        )
    }

    fun answerQuestion(
        fileName: String,
        maskedText: String,
        summary: String,
        clauses: List<RiskClause>,
        contradictions: List<Contradiction>,
        conversationHistory: List<QaMessage>,
        question: String,
        language: AppLanguage
    ): String {
        val cleanQuestion = question.trim()
        if (maskedText.isBlank()) {
            return when (language) {
                AppLanguage.EN -> "No extracted text is available for \"$fileName\". Please upload or extract a readable document first."
                AppLanguage.KN -> "\"$fileName\" ದಾಖಲೆಯಲ್ಲಿ ಯಾವುದೇ ಪಠ್ಯ ಲಭ್ಯವಿಲ್ಲ. ದಯವಿಟ್ಟು ಮೊದಲು ಮಾನ್ಯ ದಾಖಲೆಯನ್ನು ಅಪ್‌ಲೋಡ್ ಮಾಡಿ."
                AppLanguage.HI -> "\"$fileName\" में कोई निकाला गया पाठ उपलब्ध नहीं है। कृपया पहले एक पठनीय दस्तावेज़ अपलोड करें।"
                AppLanguage.TE -> "\"$fileName\" పత్రంలో పాఠ్యం అందుబాటులో లేదు. దయచేసి ముందుగా చదవగలిగే పత్రాన్ని అప్‌లోడ్ చేయండి."
            }
        }

        val segments = splitIntoSegments(maskedText)
        val rawTokens = extractUnicodeTokens(cleanQuestion)
        val queryTokens = rawTokens.filter { it.length >= 2 && it !in stopWords }

        // Resolve conversational follow-ups using prior user questions on THIS document only
        val hasPriorUserQuestion = conversationHistory.any { it.isUserMessage }
        val isFollowUp = hasPriorUserQuestion && isFollowUpQuestion(cleanQuestion)
        val priorContextTokens = if (isFollowUp) {
            conversationHistory
                .filter { it.isUserMessage }
                .takeLast(2)
                .flatMap { extractUnicodeTokens(it.text) }
                .filter { it.length >= 3 && it !in stopWords }
                .distinct()
        } else {
            emptyList()
        }

        val effectiveTokens = (queryTokens + priorContextTokens).distinct()
        val intents = detectIntents(cleanQuestion, effectiveTokens)

        // Direct contradictions question
        if (QuestionIntent.CONTRADICTION in intents && queryTokens.none { !containsKeyword(it, QuestionIntent.CONTRADICTION.keywords) }) {
            return formatContradictionAnswer(fileName, contradictions, language)
        }

        // Direct risky clauses question
        if (QuestionIntent.RISKY_CLAUSES in intents && queryTokens.size <= 4) {
            return formatRiskyClausesAnswer(fileName, clauses, contradictions, language)
        }

        // Direct summary/overview question
        if (QuestionIntent.SUMMARY in intents && queryTokens.size <= 3) {
            return formatSummaryAnswer(fileName, summary, clauses, contradictions, language)
        }

        // Score every segment in the actual document text against the specific question & intent
        data class ScoredSegment(
            val segment: TextSegment,
            val score: Double,
            val matchedKeywords: List<String>
        )

        val intentKeywords = intents.flatMap { it.keywords }.distinct()
        val asksForNumbersOrDates = intents.any {
            it in setOf(QuestionIntent.DEADLINE, QuestionIntent.PAYMENT, QuestionIntent.PENALTY, QuestionIntent.TERMINATION)
        } || cleanQuestion.contains("how many", true) || cleanQuestion.contains("how much", true)

        val scored = segments.mapNotNull { seg ->
            val segLower = seg.text.lowercase()
            val segTokens = extractUnicodeTokens(seg.text)
            var score = 0.0
            val matched = mutableListOf<String>()

            // 1. Direct query keyword & stem matches (highest weight, token-aware)
            for (tok in queryTokens) {
                val stem = stemToken(tok)
                if (matchesWholeOrUnicode(segLower, segTokens, tok)) {
                    score += 5.0
                    matched += tok
                } else if (stem.length >= 4 && segTokens.any { it.startsWith(stem) }) {
                    score += 3.5
                    matched += tok
                }
            }

            // 2. Follow-up context matches (medium weight)
            for (ctxTok in priorContextTokens) {
                if (ctxTok !in queryTokens && matchesWholeOrUnicode(segLower, segTokens, ctxTok)) {
                    score += 2.0
                    matched += ctxTok
                }
            }

            // 3. Intent synonym matches (supporting weight, word-boundary aware for ASCII)
            for (kw in intentKeywords) {
                if (matchesWholeOrUnicode(segLower, segTokens, kw)) {
                    score += 2.2
                    if (kw !in matched) matched += kw
                }
            }

            // 4. Boost segments containing concrete dates/durations/money when question asks for deadlines/fees/penalties
            if (asksForNumbersOrDates && (score > 0.0)) {
                if (durationRegex.containsMatchIn(seg.text) || dateRegex.containsMatchIn(seg.text) || moneyOrPercentRegex.containsMatchIn(seg.text)) {
                    score += 1.5
                }
            }

            // Require actual document relevance: either direct query token hit or clear intent keyword hit
            if (score >= 2.2) {
                ScoredSegment(seg, score, matched.distinct())
            } else {
                null
            }
        }.sortedByDescending { it.score }

        if (scored.isEmpty()) {
            return formatNotFoundAnswer(
                fileName = fileName,
                question = cleanQuestion,
                clauses = clauses,
                language = language
            )
        }

        val topMatches = scored.take(3)
        val relatedClauses = clauses.filter { clause ->
            topMatches.any { m -> overlaps(clause.startOffset..clause.endOffset, m.segment.start..m.segment.end) }
        }
        val relatedEvidence = topMatches.flatMap { extractEvidenceTokens(it.segment.text) }.distinct().take(6)
        val annotatedExcerpts = topMatches.map { match ->
            val ref = LegalDocumentValidator.locateReference(maskedText, match.segment.start).formatTag()
            if (ref != null) "[$ref] ${match.segment.text}" else match.segment.text
        }

        return formatGroundedAnswer(
            language = language,
            fileName = fileName,
            intents = intents,
            topExcerpts = annotatedExcerpts,
            evidence = relatedEvidence,
            relatedClauses = relatedClauses,
            relatedContradictions = contradictions.filter { con ->
                topMatches.any { m ->
                    con.clauseA.contains(m.segment.text.take(40), ignoreCase = true) ||
                        con.clauseB.contains(m.segment.text.take(40), ignoreCase = true)
                }
            }
        )
    }

    private fun findBestRuleForSegment(segmentText: String): ClauseRule? {
        val lower = segmentText.lowercase()
        var bestRule: ClauseRule? = null
        var bestHits = 0
        for (rule in clauseRules) {
            val hits = rule.triggers.count { lower.contains(it) }
            if (hits > bestHits) {
                bestHits = hits
                bestRule = rule
            }
        }
        return bestRule
    }

    private fun extractEvidenceTokens(text: String): List<String> {
        val durations = durationRegex.findAll(text).map { it.value.trim() }.toList()
        val dates = dateRegex.findAll(text).map { it.value.trim() }.toList()
        val money = moneyOrPercentRegex.findAll(text).map { it.value.trim() }.toList()
        return (durations + dates + money).distinct()
    }

    private fun detectContradictions(segments: List<TextSegment>): List<Contradiction> {
        val found = mutableListOf<Contradiction>()

        // 1. Termination / notice timeline mismatch
        val noticeSegments = segments.filter {
            it.text.contains("notice", ignoreCase = true) || it.text.contains("terminate", ignoreCase = true)
        }
        val noticeDays = noticeSegments.mapNotNull { seg ->
            Regex("""\b(\d{1,3})\s*days?\b""", RegexOption.IGNORE_CASE).find(seg.text)
                ?.groupValues?.get(1)?.toIntOrNull()?.let { days -> seg to days }
        }
        if (noticeDays.size >= 2) {
            val minPair = noticeDays.minByOrNull { it.second }
            val maxPair = noticeDays.maxByOrNull { it.second }
            if (minPair != null && maxPair != null && minPair.second != maxPair.second) {
                found += Contradiction(
                    clauseA = minPair.first.text.take(220),
                    clauseB = maxPair.first.text.take(220),
                    description = "Conflicting termination/notice timelines found in document (${minPair.second} days vs ${maxPair.second} days).",
                    severity = RiskLevel.HIGH
                )
            }
        } else if (noticeDays.isNotEmpty()) {
            val immediateSeg = noticeSegments.firstOrNull {
                it.text.contains("immediate termination", true) || it.text.contains("without prior notice", true)
            }
            val fixedNotice = noticeDays.first()
            if (immediateSeg != null && immediateSeg.start != fixedNotice.first.start) {
                found += Contradiction(
                    clauseA = fixedNotice.first.text.take(220),
                    clauseB = immediateSeg.text.take(220),
                    description = "Fixed ${fixedNotice.second}-day notice provision conflicts with immediate/no-notice termination language.",
                    severity = RiskLevel.HIGH
                )
            } else if (immediateSeg != null && immediateSeg.start == fixedNotice.first.start) {
                val contrastOrNoticeRegex = Regex(
                    """\b(?:though|however|but|whereas|while|written notice|prior notice)\b""",
                    RegexOption.IGNORE_CASE
                )
                if (contrastOrNoticeRegex.containsMatchIn(immediateSeg.text)) {
                    found += Contradiction(
                        clauseA = immediateSeg.text.take(220),
                        clauseB = immediateSeg.text.take(220),
                        description = "Conflicting/asymmetric termination terms within clause: immediate/no-notice termination combined with ${fixedNotice.second}-day notice.",
                        severity = RiskLevel.HIGH
                    )
                }
            }
        }

        // 2. Payment timeline conflict
        val paymentSegs = segments.filter {
            it.text.contains("payment", ignoreCase = true) || it.text.contains("invoice", ignoreCase = true)
        }
        val paymentDays = paymentSegs.mapNotNull { seg ->
            Regex("""\b(?:net\s*)?(\d{1,3})\s*days?\b""", RegexOption.IGNORE_CASE).find(seg.text)
                ?.groupValues?.get(1)?.toIntOrNull()?.let { days -> seg to days }
        }
        if (paymentDays.size >= 2) {
            val minPay = paymentDays.minByOrNull { it.second }
            val maxPay = paymentDays.maxByOrNull { it.second }
            if (minPay != null && maxPay != null && minPay.second != maxPay.second) {
                found += Contradiction(
                    clauseA = minPay.first.text.take(220),
                    clauseB = maxPay.first.text.take(220),
                    description = "Conflicting invoice payment deadlines detected (${minPay.second} days vs ${maxPay.second} days).",
                    severity = RiskLevel.MEDIUM
                )
            }
        }

        // 3. Dispute jurisdiction / city mismatch
        val jurisdictionSegs = segments.filter {
            it.text.contains("courts of", ignoreCase = true) ||
                it.text.contains("jurisdiction", ignoreCase = true) ||
                it.text.contains("arbitration", ignoreCase = true)
        }
        if (jurisdictionSegs.size >= 2) {
            val cities = listOf("Bengaluru", "Bangalore", "Mumbai", "Delhi", "New Delhi", "Hyderabad", "Chennai", "Pune", "Kolkata", "New York", "London", "Singapore")
            val firstCity = cities.firstOrNull { jurisdictionSegs.first().text.contains(it, ignoreCase = true) }
            val secondCity = cities.firstOrNull { jurisdictionSegs.last().text.contains(it, ignoreCase = true) }
            if (firstCity != null && secondCity != null && !firstCity.equals(secondCity, ignoreCase = true)) {
                found += Contradiction(
                    clauseA = jurisdictionSegs.first().text.take(220),
                    clauseB = jurisdictionSegs.last().text.take(220),
                    description = "Conflicting dispute venues referenced in document ($firstCity vs $secondCity).",
                    severity = RiskLevel.MEDIUM
                )
            }
        }

        // 4. Liability cap vs unlimited indemnity
        val capSeg = segments.firstOrNull {
            it.text.contains("shall not exceed", ignoreCase = true) ||
                it.text.contains("liability is limited to", ignoreCase = true) ||
                it.text.contains("liability cap", ignoreCase = true)
        }
        val uncappedSeg = segments.firstOrNull {
            it.text.contains("unlimited liability", ignoreCase = true) ||
                it.text.contains("uncapped liability", ignoreCase = true) ||
                it.text.contains("indemnify against all claims", ignoreCase = true)
        }
        if (capSeg != null && uncappedSeg != null && capSeg.start != uncappedSeg.start) {
            found += Contradiction(
                clauseA = capSeg.text.take(220),
                clauseB = uncappedSeg.text.take(220),
                description = "Liability limitation clause conflicts with uncapped/unlimited liability wording elsewhere in the document.",
                severity = RiskLevel.HIGH
            )
        }

        return found
    }

    private fun buildDocumentSpecificSummary(
        language: AppLanguage,
        fileName: String,
        wordCount: Int,
        segmentCount: Int,
        overallRisk: RiskLevel,
        score: Int,
        isIndeterminate: Boolean,
        documentType: String,
        clauses: List<RiskClause>,
        contradictions: List<Contradiction>,
        deadlines: List<String>,
        amounts: List<String>
    ): String {
        val highCount = clauses.count { it.riskLevel == RiskLevel.HIGH }
        val medCount = clauses.count { it.riskLevel == RiskLevel.MEDIUM }
        val localizedRisk = if (isIndeterminate) {
            LegalDocumentValidator.UNABLE_TO_DETERMINE
        } else {
            LocalizedStrings.get(language).riskLabel(overallRisk)
        }
        val scoreText = if (isIndeterminate || score < 0) LegalDocumentValidator.UNABLE_TO_DETERMINE else "$score/100"
        val categories = clauses
            .map { MultilingualReportTranslator.translateCategory(it.category, language) }
            .distinct()
            .joinToString(", ")
            .ifBlank {
                when (language) {
                    AppLanguage.EN -> "No specific risks identified"
                    AppLanguage.KN -> "ಯಾವುದೇ ನಿರ್ದಿಷ್ಟ ಅಪಾಯಗಳು ಗುರುತಿಸಲ್ಪಟ್ಟಿಲ್ಲ"
                    AppLanguage.HI -> "कोई विशिष्ट जोखिम नहीं मिला"
                    AppLanguage.TE -> "నిర్దిష్ట ప్రమాదాలు గుర్తించబడలేదు"
                }
            }
        val timelineNote = if (deadlines.isNotEmpty()) {
            when (language) {
                AppLanguage.EN -> " Key timelines: ${deadlines.joinToString(", ")}."
                AppLanguage.KN -> " ಪ್ರಮುಖ ಗಡುವುಗಳು: ${deadlines.joinToString(", ")}."
                AppLanguage.HI -> " मुख्य समय-सीमा: ${deadlines.joinToString(", ")}।"
                AppLanguage.TE -> " ముఖ్య గడువులు: ${deadlines.joinToString(", ")}."
            }
        } else ""
        val amountNote = if (amounts.isNotEmpty()) {
            when (language) {
                AppLanguage.EN -> " Financial terms: ${amounts.joinToString(", ")}."
                AppLanguage.KN -> " ಆರ್ಥಿಕ ನಿಯಮಗಳು: ${amounts.joinToString(", ")}."
                AppLanguage.HI -> " वित्तीय शर्तें: ${amounts.joinToString(", ")}।"
                AppLanguage.TE -> " ఆర్థిక నిబంధనలు: ${amounts.joinToString(", ")}."
            }
        } else ""

        return when (language) {
            AppLanguage.EN -> buildString {
                append("Reviewed \"$fileName\" ($documentType, $wordCount words across $segmentCount clauses). Overall assessment: $localizedRisk ($scoreText).")
                when {
                    isIndeterminate -> append(" Insufficient contractual evidence was found in the analysed content to determine a reliable risk score.")
                    clauses.isNotEmpty() -> append(" LexGuard identified ${clauses.size} provision(s) ($highCount high-risk, $medCount medium-risk) covering $categories.")
                    else -> append(" ${LegalDocumentValidator.ZERO_RISKS_NOTICE}")
                }
                if (contradictions.isNotEmpty()) {
                    append(" Detected ${contradictions.size} internal contradiction(s) requiring clarification.")
                }
                if (timelineNote.isNotBlank() || amountNote.isNotBlank()) {
                    append("$timelineNote$amountNote")
                }
            }.trim()
            AppLanguage.KN ->
                "\"$fileName\" ($wordCount ಪದಗಳು, $segmentCount ಷರತ್ತುಗಳು) ವಿಶ್ಲೇಷಿಸಲಾಗಿದೆ. ಒಟ್ಟು ಮೌಲ್ಯಮಾಪನ: $localizedRisk ($scoreText). " +
                    if (clauses.isEmpty()) "ವಿಶ್ಲೇಷಿಸಿದ ಪಠ್ಯದಲ್ಲಿ ಯಾವುದೇ ನಿರ್ದಿಷ್ಟ ಅಪಾಯಗಳು ಗುರುತಿಸಲ್ಪಟ್ಟಿಲ್ಲ." else "${clauses.size} ಷರತ್ತುಗಳು ($highCount ಹೆಚ್ಚಿನ ಅಪಾಯ, $medCount ಮಧ್ಯಮ ಅಪಾಯ; ವಿಷಯಗಳು: $categories) ಮತ್ತು ${contradictions.size} ವಿರೋಧಾಭಾಸಗಳು ಪತ್ತೆಯಾಗಿವೆ.$timelineNote$amountNote"
            AppLanguage.HI ->
                "\"$fileName\" ($wordCount शब्द, $segmentCount खंड) का विश्लेषण किया गया। समग्र मूल्यांकन: $localizedRisk ($scoreText)। " +
                    if (clauses.isEmpty()) "विश्लेषित सामग्री में कोई विशिष्ट जोखिम नहीं पाया गया।" else "${clauses.size} प्रावधान ($highCount उच्च जोखिम, $medCount मध्यम जोखिम; श्रेणियां: $categories) और ${contradictions.size} विरोधाभास मिले।$timelineNote$amountNote"
            AppLanguage.TE ->
                "\"$fileName\" ($wordCount పదాలు, $segmentCount నిబంధనలు) విశ్లేషించబడింది. మొత్తం అంచనా: $localizedRisk ($scoreText). " +
                    if (clauses.isEmpty()) "విశ్లేషించిన పాఠ్యంలో నిర్దిష్ట ప్రమాదాలు ఏవీ గుర్తించబడలేదు." else "${clauses.size} నిబంధనలు ($highCount అధిక ప్రమాదం, $medCount మధ్యస్థ ప్రమాదం; విభాగాలు: $categories) మరియు ${contradictions.size} వైరుధ్యాలు గుర్తించబడ్డాయి.$timelineNote$amountNote"
        }
    }

    private fun formatRiskyClausesAnswer(
        fileName: String,
        clauses: List<RiskClause>,
        contradictions: List<Contradiction>,
        language: AppLanguage
    ): String {
        val prefix = engineTag(language)
        val priorityClauses = clauses.filter { it.riskLevel != RiskLevel.LOW }.ifEmpty { clauses.take(3) }
        if (priorityClauses.isEmpty()) {
            return when (language) {
                AppLanguage.EN -> "$prefix ${LegalDocumentValidator.ZERO_RISKS_NOTICE}"
                AppLanguage.KN -> "$prefix \"$fileName\" ದಾಖಲೆಯಲ್ಲಿ ಯಾವುದೇ ನಿರ್ದಿಷ್ಟ ಅಪಾಯಗಳು ಗುರುತಿಸಲ್ಪಟ್ಟಿಲ್ಲ."
                AppLanguage.HI -> "$prefix \"$fileName\" दस्तावेज़ की विश्लेषित सामग्री में कोई विशिष्ट जोखिम नहीं मिला।"
                AppLanguage.TE -> "$prefix \"$fileName\" పత్రంలో నిర్దిష్ట ప్రమాదాలు ఏవీ గుర్తించబడలేదు."
            }
        }
        return buildString {
            appendLine("$prefix Risky Clauses Found in \"$fileName\" (${priorityClauses.size}):")
            priorityClauses.take(5).forEachIndexed { idx, clause ->
                val locParts = listOfNotNull(
                    clause.pageNumber?.let { "Page $it" },
                    clause.sectionRef
                )
                val locTag = if (locParts.isNotEmpty()) " (${locParts.joinToString(", ")})" else ""
                appendLine()
                appendLine("${idx + 1}. [${clause.riskLevel.name}] ${clause.clauseTitle}$locTag")
                appendLine("Clause: \"${clause.clauseExcerpt.take(180)}\"")
                appendLine("Why risky: ${clause.explanation}")
                append("Suggested action: ${clause.recommendation}")
                if (idx < priorityClauses.take(5).lastIndex) appendLine()
            }
            if (contradictions.isNotEmpty()) {
                appendLine()
                appendLine()
                append("Also check ${contradictions.size} contradiction(s): ${contradictions.first().description}")
            }
        }.trim()
    }

    private fun formatSummaryAnswer(
        fileName: String,
        summary: String,
        clauses: List<RiskClause>,
        contradictions: List<Contradiction>,
        language: AppLanguage
    ): String {
        val topClauses = clauses.take(3).joinToString("\n") { c ->
            "• [${c.riskLevel.name}] ${c.clauseTitle}: \"${c.clauseExcerpt.take(150)}\""
        }
        val prefix = engineTag(language)
        return buildString {
            appendLine("$prefix $summary")
            if (topClauses.isNotBlank()) {
                appendLine()
                appendLine(
                    when (language) {
                        AppLanguage.EN -> "Key clauses in \"$fileName\":"
                        AppLanguage.KN -> "\"$fileName\" ನಲ್ಲಿನ ಪ್ರಮುಖ ಷರತ್ತುಗಳು:"
                        AppLanguage.HI -> "\"$fileName\" के मुख्य खंड:"
                        AppLanguage.TE -> "\"$fileName\" లోని ముఖ్య నిబంధనలు:"
                    }
                )
                append(topClauses)
            }
            if (contradictions.isNotEmpty()) {
                appendLine()
                appendLine()
                append("Conflicts flagged (${contradictions.size}): ${contradictions.first().description}")
            }
        }.trim()
    }

    private fun formatContradictionAnswer(
        fileName: String,
        contradictions: List<Contradiction>,
        language: AppLanguage
    ): String {
        val prefix = engineTag(language)
        if (contradictions.isEmpty()) {
            return when (language) {
                AppLanguage.EN -> "$prefix No internal contradictions or conflicting timelines/venues were detected in \"$fileName\"."
                AppLanguage.KN -> "$prefix \"$fileName\" ದಾಖಲೆಯಲ್ಲಿ ಯಾವುದೇ ಆಂತರಿಕ ವಿರೋಧಾಭಾಸಗಳು ಪತ್ತೆಯಾಗಿಲ್ಲ."
                AppLanguage.HI -> "$prefix \"$fileName\" दस्तावेज़ में कोई आंतरिक विरोधाभास नहीं पाया गया।"
                AppLanguage.TE -> "$prefix \"$fileName\" పత్రంలో ఎటువంటి అంతర్గత వైరుధ్యాలు కనుగొనబడలేదు."
            }
        }
        val listText = contradictions.mapIndexed { idx, c ->
            "${idx + 1}. [${c.severity.name}] ${c.description}\n   - Provision A: \"${c.clauseA.take(160)}\"\n   - Provision B: \"${c.clauseB.take(160)}\""
        }.joinToString("\n\n")
        return "$prefix Contradictions detected in \"$fileName\":\n\n$listText"
    }

    private fun formatNotFoundAnswer(
        fileName: String,
        question: String,
        clauses: List<RiskClause>,
        language: AppLanguage
    ): String {
        val availableTopics = clauses.map { it.category }.distinct().joinToString(", ")
        val prefix = engineTag(language)
        return when (language) {
            AppLanguage.EN -> buildString {
                append("$prefix Information matching \"$question\" was not found in \"$fileName\".")
                if (availableTopics.isNotBlank()) {
                    append("\n\nTopics present in this document: $availableTopics.")
                }
            }
            AppLanguage.KN -> buildString {
                append("$prefix \"$question\" ಗೆ ಸಂಬಂಧಿಸಿದ ಮಾಹಿತಿಯು \"$fileName\" ದಾಖಲೆಯಲ್ಲಿ ಕಂಡುಬಂದಿಲ್ಲ.")
                if (availableTopics.isNotBlank()) {
                    append("\n\nಈ ದಾಖಲೆಯಲ್ಲಿರುವ ವಿಷಯಗಳು: $availableTopics.")
                }
            }
            AppLanguage.HI -> buildString {
                append("$prefix \"$question\" से संबंधित जानकारी \"$fileName\" दस्तावेज़ में नहीं मिली।")
                if (availableTopics.isNotBlank()) {
                    append("\n\nइस दस्तावेज़ में उपलब्ध विषय: $availableTopics.")
                }
            }
            AppLanguage.TE -> buildString {
                append("$prefix \"$question\" కు సంబంధించిన సమాచారం \"$fileName\" పత్రంలో కనుగొనబడలేదు.")
                if (availableTopics.isNotBlank()) {
                    append("\n\nఈ పత్రంలో ఉన్న అంశాలు: $availableTopics.")
                }
            }
        }
    }

    private fun formatGroundedAnswer(
        language: AppLanguage,
        fileName: String,
        intents: List<QuestionIntent>,
        topExcerpts: List<String>,
        evidence: List<String>,
        relatedClauses: List<RiskClause>,
        relatedContradictions: List<Contradiction>
    ): String {
        val prefix = engineTag(language)
        val topicHeader = intents.firstOrNull()?.displayName ?: "Document Clause Match"
        val excerptsFormatted = topExcerpts.mapIndexed { idx, excerpt ->
            "${idx + 1}. \"${excerpt.take(280)}\""
        }.joinToString("\n\n")

        return buildString {
            appendLine("$prefix $topicHeader ($fileName)")
            if (evidence.isNotEmpty()) {
                appendLine(
                    when (language) {
                        AppLanguage.EN -> "Detected figures / timelines: ${evidence.joinToString(", ")}"
                        AppLanguage.KN -> "ಪತ್ತೆಯಾದ ಮೌಲ್ಯಗಳು / ಅವಧಿ: ${evidence.joinToString(", ")}"
                        AppLanguage.HI -> "पाए गए मान / समय-सीमा: ${evidence.joinToString(", ")}"
                        AppLanguage.TE -> "గుర్తించిన విలువలు / గడువు: ${evidence.joinToString(", ")}"
                    }
                )
            }
            appendLine()
            appendLine(
                when (language) {
                    AppLanguage.EN -> "Relevant text from document:"
                    AppLanguage.KN -> "ದಾಖಲೆಯಿಂದ ಸಂಬಂಧಿತ ಪಠ್ಯ:"
                    AppLanguage.HI -> "दस्तावेज़ से संबंधित पाठ:"
                    AppLanguage.TE -> "పత్రం నుండి సంబంధిత పాఠ్యం:"
                }
            )
            append(excerptsFormatted)

            val primaryRisk = relatedClauses.maxByOrNull { it.riskLevel.weight }
            if (primaryRisk != null) {
                appendLine()
                appendLine()
                append(
                    when (language) {
                        AppLanguage.EN -> "Risk Assessment [${primaryRisk.riskLevel.name}]: ${primaryRisk.explanation}\nRecommendation: ${primaryRisk.recommendation}"
                        AppLanguage.KN -> "ಅಪಾಯ ಮೌಲ್ಯಮಾಪನ [${primaryRisk.riskLevel.name}]: ${primaryRisk.explanation}"
                        AppLanguage.HI -> "जोखिम मूल्यांकन [${primaryRisk.riskLevel.name}]: ${primaryRisk.explanation}"
                        AppLanguage.TE -> "ప్రమాద అంచనా [${primaryRisk.riskLevel.name}]: ${primaryRisk.explanation}"
                    }
                )
            }

            if (relatedContradictions.isNotEmpty()) {
                appendLine()
                appendLine()
                append("Conflict Note: ${relatedContradictions.first().description}")
            }
        }.trim()
    }

    private fun engineTag(language: AppLanguage): String = when (language) {
        AppLanguage.EN -> "[Rule-Based Analysis]"
        AppLanguage.KN -> "[ನಿಯಮ-ಆಧಾರಿತ ವಿಶ್ಲೇಷಣೆ]"
        AppLanguage.HI -> "[नियम-आधारित विश्लेषण]"
        AppLanguage.TE -> "[నియమ-ఆధారిత విశ్లేషణ]"
    }

    fun splitIntoSegments(text: String): List<TextSegment> {
        if (text.isBlank()) return emptyList()
        val segments = mutableListOf<TextSegment>()
        // Split cleanly on line breaks, sentence punctuation, or semicolon boundaries
        val regex = Regex("""[^\n.!?;]+(?:[.!?;]+)?""")
        var searchCursor = 0
        for (match in regex.findAll(text)) {
            val cleaned = match.value.trim()
            val isPageMarker = cleaned.startsWith("--- Page ", ignoreCase = true) && cleaned.endsWith("---")
            if (!isPageMarker && cleaned.length >= 16) {
                val startOffset = text.indexOf(cleaned, startIndex = match.range.first.coerceAtLeast(searchCursor))
                    .let { if (it >= 0) it else match.range.first }
                val endOffset = (startOffset + cleaned.length).coerceAtMost(text.length)
                segments += TextSegment(cleaned, startOffset, endOffset)
                searchCursor = endOffset
            }
        }
        return segments
    }

    private fun extractUnicodeTokens(text: String): List<String> =
        Regex("""[\p{L}\p{N}-]+""")
            .findAll(text.lowercase())
            .map { it.value }
            .toList()

    private fun stemToken(token: String): String = when {
        token.endsWith("ies") && token.length > 5 -> token.dropLast(3) + "y"
        token.endsWith("tions") && token.length > 6 -> token.dropLast(4)
        token.endsWith("tion") && token.length > 5 -> token.dropLast(3)
        token.endsWith("ing") && token.length > 5 -> token.dropLast(3)
        token.endsWith("ed") && token.length > 4 -> token.dropLast(2)
        token.endsWith("s") && token.length > 4 -> token.dropLast(1)
        else -> token
    }

    private fun isFollowUpQuestion(question: String): Boolean {
        val lower = question.lowercase()
        val cuePatterns = listOf("that", "it", "this clause", "more details", "elaborate", "explain further", "what else", "for it", "about it", "same")
        return cuePatterns.any { cue -> matchesAsciiWordOrPhrase(lower, cue) } && lower.trim().split(Regex("\\s+")).size <= 9
    }

    private fun detectIntents(rawQuestion: String, tokens: List<String>): List<QuestionIntent> {
        val lower = rawQuestion.lowercase()
        return QuestionIntent.entries.filter { intent ->
            intent.keywords.any { kw ->
                matchesWholeOrUnicode(lower, tokens, kw) ||
                    (kw.all { it.code < 128 } && tokens.any { tok -> tok.length >= 4 && kw.startsWith(tok) })
            }
        }
    }

    private fun containsKeyword(token: String, keywords: List<String>): Boolean =
        keywords.any { kw -> kw.equals(token, ignoreCase = true) }

    private fun matchesWholeOrUnicode(textLower: String, tokens: List<String>, keyword: String): Boolean {
        val kw = keyword.lowercase()
        return if (kw.all { it.code < 128 }) {
            if (' ' in kw || '-' in kw) {
                matchesAsciiWordOrPhrase(textLower, kw)
            } else {
                kw in tokens || matchesAsciiWordOrPhrase(textLower, kw)
            }
        } else {
            textLower.contains(kw) || tokens.any { it.contains(kw) }
        }
    }

    private fun matchesAsciiWordOrPhrase(textLower: String, phrase: String): Boolean {
        val pattern = Regex("""(?<![\p{L}\p{N}])${Regex.escape(phrase)}(?![\p{L}\p{N}])""")
        return pattern.containsMatchIn(textLower)
    }

    private fun countWords(text: String): Int =
        Regex("""[\p{L}\p{N}]+""").findAll(text).count()

    private fun overlaps(a: IntRange, b: IntRange): Boolean =
        a.first <= b.last && b.first <= a.last
}
