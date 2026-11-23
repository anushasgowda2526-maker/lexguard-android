package com.example.data.repository

import android.util.Log
import com.example.data.local.SessionPreferences
import com.example.data.remote.AnalyzeDocumentRequestDto
import com.example.data.remote.DocumentQaRequestDto
import com.example.data.remote.FastApiClientProvider
import com.example.domain.model.AppLanguage
import com.example.domain.model.Contradiction
import com.example.domain.model.LegalAnalysisOutput
import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

interface LegalAiRepository {
    suspend fun analyzeDocument(
        maskedText: String,
        fileName: String,
        language: AppLanguage
    ): Result<LegalAnalysisOutput>

    suspend fun answerQuestion(
        documentId: Long,
        maskedText: String,
        summary: String,
        question: String,
        language: AppLanguage
    ): Result<Pair<String, Boolean>>

    suspend fun pingFastApiHealth(baseUrl: String): Result<String>
}

/**
 * Routes AI analysis and Q&A either to a configured Python FastAPI backend
 * or to a clearly labeled sample analyzer when Firebase AI Logic / FastAPI is not enabled.
 */
class RoutingLegalAiRepository(
    private val preferences: SessionPreferences
) : LegalAiRepository {

    override suspend fun pingFastApiHealth(baseUrl: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val trimmed = baseUrl.trim()
                require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                    "URL must start with http:// or https://"
                }
                val service = FastApiClientProvider.create(trimmed)
                val response = service.checkHealth()
                Result.success("Connected: ${response.status} (${response.service ?: "FastAPI"})")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "FastAPI health check failed", e)
                Result.failure(e)
            }
        }

    override suspend fun analyzeDocument(
        maskedText: String,
        fileName: String,
        language: AppLanguage
    ): Result<LegalAnalysisOutput> = withContext(Dispatchers.IO) {
        val baseUrl = preferences.fastApiBaseUrl.first().trim()
        if (baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) {
            return@withContext try {
                val api = FastApiClientProvider.create(baseUrl)
                val dto = api.analyzeDocument(
                    AnalyzeDocumentRequestDto(
                        fileName = fileName,
                        maskedText = maskedText,
                        language = language.code
                    )
                )
                val clauses = dto.clauses.map { c ->
                    val offsetStart = if (c.startOffset > 0) c.startOffset else maskedText.indexOf(c.clauseExcerpt).coerceAtLeast(0)
                    val offsetEnd = if (c.endOffset > offsetStart) c.endOffset else (offsetStart + c.clauseExcerpt.length).coerceAtMost(maskedText.length)
                    RiskClause(
                        clauseTitle = c.clauseTitle,
                        clauseExcerpt = c.clauseExcerpt,
                        riskLevel = RiskLevel.fromName(c.riskLevel),
                        category = c.category,
                        explanation = c.explanation,
                        recommendation = c.recommendation,
                        startOffset = offsetStart,
                        endOffset = offsetEnd
                    )
                }
                val contradictions = dto.contradictions.map { con ->
                    Contradiction(
                        clauseA = con.clauseA,
                        clauseB = con.clauseB,
                        description = con.description,
                        severity = RiskLevel.fromName(con.severity)
                    )
                }
                Result.success(
                    LegalAnalysisOutput(
                        overallRiskLevel = RiskLevel.fromName(dto.overallRiskLevel),
                        riskScore = dto.riskScore.coerceIn(0, 100),
                        summary = dto.summary,
                        clauses = clauses,
                        contradictions = contradictions,
                        isSampleAi = false,
                        aiSourceLabel = "Live Python FastAPI Backend"
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "FastAPI analysis failed", e)
                Result.failure(IllegalStateException("FastAPI backend error: ${e.localizedMessage ?: "Connection failed"}"))
            }
        }

        // Firebase was declined and no FastAPI URL is set -> clearly labeled sample analyzer grounded in actual document text
        Result.success(SampleLegalDocumentAnalyzer.analyze(maskedText, fileName, language))
    }

    override suspend fun answerQuestion(
        documentId: Long,
        maskedText: String,
        summary: String,
        question: String,
        language: AppLanguage
    ): Result<Pair<String, Boolean>> = withContext(Dispatchers.IO) {
        val baseUrl = preferences.fastApiBaseUrl.first().trim()
        if (baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) {
            return@withContext try {
                val api = FastApiClientProvider.create(baseUrl)
                val response = api.askDocumentQuestion(
                    documentId = documentId.toString(),
                    request = DocumentQaRequestDto(
                        maskedText = maskedText,
                        summary = summary,
                        question = question,
                        language = language.code
                    )
                )
                Result.success(response.answer to false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "FastAPI Q&A failed", e)
                Result.failure(IllegalStateException("FastAPI Q&A error: ${e.localizedMessage ?: "Request failed"}"))
            }
        }

        Result.success(SampleLegalDocumentAnalyzer.answerQuestion(maskedText, summary, question, language) to true)
    }

    private companion object {
        const val TAG = "LegalAiRepository"
    }
}

private object SampleLegalDocumentAnalyzer {

    private data class ClauseRule(
        val title: String,
        val category: String,
        val level: RiskLevel,
        val keywords: List<String>,
        val explanation: String,
        val recommendation: String
    )

    private val clauseRules = listOf(
        ClauseRule(
            title = "Unlimited Indemnity & Liability",
            category = "Liability",
            level = RiskLevel.HIGH,
            keywords = listOf("unlimited liability", "indemnify", "hold harmless", "uncapped", "all claims and losses"),
            explanation = "Exposes the signing party to uncapped financial indemnification or consequential damages without a liability cap.",
            recommendation = "Cap total aggregate liability to fees paid in the preceding 12 months and exclude indirect damages."
        ),
        ClauseRule(
            title = "Unilateral Termination Without Cause",
            category = "Termination",
            level = RiskLevel.HIGH,
            keywords = listOf("terminate at any time", "sole discretion", "without cause", "immediate termination", "without prior notice"),
            explanation = "Allows one party to terminate the contract unilaterally with little or no notice, creating operational continuity risk.",
            recommendation = "Require mutual 30-to-60 day written notice and pro-rata payment for work completed prior to termination."
        ),
        ClauseRule(
            title = "Broad Intellectual Property Assignment",
            category = "IP Rights",
            level = RiskLevel.HIGH,
            keywords = listOf("irrevocable assignment", "all intellectual property", "work made for hire", "perpetual worldwide license"),
            explanation = "Transfers ownership of background or pre-existing IP alongside deliverables without carving out reusable tooling.",
            recommendation = "Restrict assignment strictly to custom deliverables upon full payment and retain ownership of pre-existing IP."
        ),
        ClauseRule(
            title = "Automatic Renewal & Lock-In",
            category = "Renewal",
            level = RiskLevel.MEDIUM,
            keywords = listOf("automatically renew", "auto-renew", "evergreen", "lock-in period", "non-cancellable"),
            explanation = "Contract renews automatically unless cancelled within a narrow opt-out window, risking unintended lock-in.",
            recommendation = "Replace auto-renewal with written mutual renewal confirmation or require 30-day advance renewal reminders."
        ),
        ClauseRule(
            title = "Liquidated Damages / Late Penalty",
            category = "Financial",
            level = RiskLevel.MEDIUM,
            keywords = listOf("penalty", "late fee", "liquidated damages", "interest at", "forfeit"),
            explanation = "Imposes compound interest or fixed financial penalties on delayed milestones or invoices.",
            recommendation = "Add a 10-business-day cure period after written notice before late fees or penalties accrue."
        ),
        ClauseRule(
            title = "Non-Compete / Exclusivity Restriction",
            category = "Restrictive Covenant",
            level = RiskLevel.MEDIUM,
            keywords = listOf("non-compete", "exclusivity", "shall not engage", "competing business", "restraint"),
            explanation = "Restricts future commercial engagements beyond the project scope and may face enforceability scrutiny.",
            recommendation = "Narrow scope to direct confidentiality protection and limit duration to active engagement only."
        ),
        ClauseRule(
            title = "Confidentiality & Data Protection",
            category = "Privacy",
            level = RiskLevel.LOW,
            keywords = listOf("confidential", "non-disclosure", "personal data", "privacy", "proprietary information"),
            explanation = "Standard confidentiality obligation; verify alignment with PII masking and statutory retention rules.",
            recommendation = "Ensure standard carve-outs for publicly available information and legally compelled disclosures."
        ),
        ClauseRule(
            title = "Governing Law & Dispute Resolution",
            category = "Jurisdiction",
            level = RiskLevel.LOW,
            keywords = listOf("governing law", "arbitration", "jurisdiction", "courts of", "dispute resolution"),
            explanation = "Defines dispute forum and applicable law; review seat of arbitration for travel and cost impact.",
            recommendation = "Confirm mutually convenient seat of arbitration and clear pre-arbitration escalation timeline."
        )
    )

    fun analyze(
        maskedText: String,
        fileName: String,
        language: AppLanguage
    ): LegalAnalysisOutput {
        val sentences = splitIntoSegments(maskedText)
        val detectedClauses = mutableListOf<RiskClause>()
        val usedOffsets = mutableListOf<IntRange>()

        for (rule in clauseRules) {
            val matchingSegment = sentences.firstOrNull { seg ->
                rule.keywords.any { kw -> seg.text.contains(kw, ignoreCase = true) } &&
                    usedOffsets.none { it.first <= seg.start && seg.start <= it.last }
            }
            if (matchingSegment != null) {
                usedOffsets += (matchingSegment.start..matchingSegment.end)
                detectedClauses += RiskClause(
                    clauseTitle = rule.title,
                    clauseExcerpt = matchingSegment.text.take(260),
                    riskLevel = rule.level,
                    category = rule.category,
                    explanation = localizeNoticePrefix(language) + rule.explanation,
                    recommendation = rule.recommendation,
                    startOffset = matchingSegment.start,
                    endOffset = matchingSegment.end
                )
            }
        }

        // If the document is short or uses non-standard wording, classify top substantive clauses from the actual text
        if (detectedClauses.isEmpty() && sentences.isNotEmpty()) {
            sentences.take(3).forEachIndexed { idx, seg ->
                val level = when (idx) {
                    0 -> RiskLevel.MEDIUM
                    else -> RiskLevel.LOW
                }
                detectedClauses += RiskClause(
                    clauseTitle = "Contract Provision ${idx + 1}",
                    clauseExcerpt = seg.text.take(240),
                    riskLevel = level,
                    category = "General Terms",
                    explanation = localizeNoticePrefix(language) + "Reviewed clause for obligation scope, notice clarity, and ambiguity.",
                    recommendation = "Verify obligation boundaries and acceptance criteria with legal counsel.",
                    startOffset = seg.start,
                    endOffset = seg.end
                )
            }
        }

        val contradictions = detectContradictions(sentences)

        val highCount = detectedClauses.count { it.riskLevel == RiskLevel.HIGH }
        val medCount = detectedClauses.count { it.riskLevel == RiskLevel.MEDIUM }
        val rawScore = (18 + highCount * 24 + medCount * 12 + contradictions.size * 16).coerceIn(12, 96)
        val overallRisk = when {
            rawScore >= 65 || highCount >= 2 -> RiskLevel.HIGH
            rawScore >= 35 || highCount == 1 || medCount >= 2 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }

        val summary = buildLocalizedSummary(
            language = language,
            fileName = fileName,
            overallRisk = overallRisk,
            score = rawScore,
            clauseCount = detectedClauses.size,
            highCount = highCount,
            contradictionCount = contradictions.size
        )

        return LegalAnalysisOutput(
            overallRiskLevel = overallRisk,
            riskScore = rawScore,
            summary = summary,
            clauses = detectedClauses,
            contradictions = contradictions,
            isSampleAi = true,
            aiSourceLabel = "Sample AI Response — Enable Firebase AI Logic or connect FastAPI for live Gemini legal inference."
        )
    }

    fun answerQuestion(
        maskedText: String,
        summary: String,
        question: String,
        language: AppLanguage
    ): String {
        val keywords = question.lowercase()
            .split(Regex("[^a-zA-Z0-9]+"))
            .filter { it.length >= 3 && it !in setOf("what", "when", "where", "which", "does", "this", "that", "with", "from", "about", "contract", "document", "clause") }

        val segments = splitIntoSegments(maskedText)
        val bestMatch = segments
            .map { seg ->
                val hits = keywords.count { kw -> seg.text.contains(kw, ignoreCase = true) }
                seg to hits
            }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first

        val prefix = when (language) {
            AppLanguage.EN -> "[Sample AI Response] "
            AppLanguage.KN -> "[ಮಾದರಿ AI ಉತ್ತರ] "
            AppLanguage.HI -> "[नमूना AI उत्तर] "
            AppLanguage.TE -> "[నమూనా AI సమాధానం] "
        }

        return if (bestMatch != null) {
            when (language) {
                AppLanguage.EN -> "${prefix}Relevant excerpt found in document:\n\"${bestMatch.text.take(320)}\"\n\nBased on this provision, review notice periods, caps, and compliance obligations before execution."
                AppLanguage.KN -> "${prefix}ದಾಖಲೆಯಲ್ಲಿ ಸಂಬಂಧಿತ ಭಾಗ ಕಂಡುಬಂದಿದೆ:\n\"${bestMatch.text.take(280)}\"\n\nಈ ನಿಯಮದ ಆಧಾರದ ಮೇಲೆ ಸೂಚನಾ ಅವಧಿ ಮತ್ತು ಹೊಣೆಗಾರಿಕೆ ಮಿತಿಯನ್ನು ಪರಿಶೀಲಿಸಿ."
                AppLanguage.HI -> "${prefix}दस्तावेज़ में संबंधित अंश मिला:\n\"${bestMatch.text.take(280)}\"\n\nइस प्रावधान के आधार पर नोटिस अवधि और देयता सीमा की समीक्षा करें।"
                AppLanguage.TE -> "${prefix}పత్రంలో సంబంధిత భాగం కనుగొనబడింది:\n\"${bestMatch.text.take(280)}\"\n\nఈ నిబంధన ఆధారంగా నోటీసు వ్యవధి మరియు బాధ్యత పరిమితిని సమీక్షించండి."
            }
        } else {
            when (language) {
                AppLanguage.EN -> "${prefix}No exact clause match for \"$question\". Document summary: $summary"
                AppLanguage.KN -> "${prefix}\"$question\" ಗೆ ನೇರ ಷರತ್ತು ಕಂಡುಬಂದಿಲ್ಲ. ಸಾರಾಂಶ: $summary"
                AppLanguage.HI -> "${prefix}\"$question\" के लिए सटीक खंड नहीं मिला। सारांश: $summary"
                AppLanguage.TE -> "${prefix}\"$question\" కోసం ఖచ్చితమైన నిబంధన కనబడలేదు. సారాంశం: $summary"
            }
        }
    }

    private data class TextSegment(val text: String, val start: Int, val end: Int)

    private fun splitIntoSegments(text: String): List<TextSegment> {
        if (text.isBlank()) return emptyList()
        val segments = mutableListOf<TextSegment>()
        val regex = Regex("""[^.!?\n]+[.!?]?""")
        for (match in regex.findAll(text)) {
            val cleaned = match.value.trim()
            if (cleaned.length >= 20) {
                val startOffset = text.indexOf(cleaned, match.range.first).coerceAtLeast(match.range.first)
                val endOffset = (startOffset + cleaned.length).coerceAtMost(text.length)
                segments += TextSegment(cleaned, startOffset, endOffset)
            }
        }
        return segments
    }

    private fun detectContradictions(segments: List<TextSegment>): List<Contradiction> {
        val found = mutableListOf<Contradiction>()

        // 1. Notice period mismatch (e.g. "30 days" vs "7 days" or "immediate")
        val noticeSegments = segments.filter {
            it.text.contains("notice", ignoreCase = true) || it.text.contains("terminate", ignoreCase = true)
        }
        val dayNumbers = noticeSegments.mapNotNull { seg ->
            val daysMatch = Regex("""\b(\d{1,3})\s*days?\b""", RegexOption.IGNORE_CASE).find(seg.text)
            daysMatch?.groupValues?.get(1)?.toIntOrNull()?.let { days -> seg to days }
        }
        if (dayNumbers.size >= 2) {
            val minPair = dayNumbers.minByOrNull { it.second }
            val maxPair = dayNumbers.maxByOrNull { it.second }
            if (minPair != null && maxPair != null && minPair.second != maxPair.second) {
                found += Contradiction(
                    clauseA = minPair.first.text.take(200),
                    clauseB = maxPair.first.text.take(200),
                    description = "Conflicting termination/notice timelines detected (${minPair.second} days vs ${maxPair.second} days).",
                    severity = RiskLevel.HIGH
                )
            }
        }

        // 2. Payment vs Late/Immediate conflict or Jurisdiction conflict
        val jurisdictionSegs = segments.filter {
            it.text.contains("courts of", ignoreCase = true) ||
                it.text.contains("jurisdiction", ignoreCase = true) ||
                it.text.contains("arbitration", ignoreCase = true)
        }
        if (jurisdictionSegs.size >= 2) {
            val cities = listOf("Bengaluru", "Bangalore", "Mumbai", "Delhi", "Hyderabad", "Chennai", "New York", "London", "Singapore")
            val firstCity = cities.firstOrNull { jurisdictionSegs.first().text.contains(it, ignoreCase = true) }
            val secondCity = cities.firstOrNull { jurisdictionSegs.last().text.contains(it, ignoreCase = true) }
            if (firstCity != null && secondCity != null && !firstCity.equals(secondCity, ignoreCase = true)) {
                found += Contradiction(
                    clauseA = jurisdictionSegs.first().text.take(200),
                    clauseB = jurisdictionSegs.last().text.take(200),
                    description = "Conflicting dispute jurisdictions referenced ($firstCity vs $secondCity).",
                    severity = RiskLevel.MEDIUM
                )
            }
        }

        // 3. Liability cap vs unlimited indemnity conflict
        val capSeg = segments.firstOrNull {
            it.text.contains("liability shall not exceed", ignoreCase = true) ||
                it.text.contains("liability is limited to", ignoreCase = true)
        }
        val uncappedSeg = segments.firstOrNull {
            it.text.contains("unlimited liability", ignoreCase = true) ||
                it.text.contains("indemnify against all", ignoreCase = true)
        }
        if (capSeg != null && uncappedSeg != null && capSeg.start != uncappedSeg.start) {
            found += Contradiction(
                clauseA = capSeg.text.take(200),
                clauseB = uncappedSeg.text.take(200),
                description = "Liability cap clause conflicts with uncapped indemnification language.",
                severity = RiskLevel.HIGH
            )
        }

        return found
    }

    private fun localizeNoticePrefix(language: AppLanguage): String = when (language) {
        AppLanguage.EN -> "[Sample Analysis] "
        AppLanguage.KN -> "[ಮಾದರಿ ವಿಶ್ಲೇಷಣೆ] "
        AppLanguage.HI -> "[नमूना विश्लेषण] "
        AppLanguage.TE -> "[నమూనా విశ్లేషణ] "
    }

    private fun buildLocalizedSummary(
        language: AppLanguage,
        fileName: String,
        overallRisk: RiskLevel,
        score: Int,
        clauseCount: Int,
        highCount: Int,
        contradictionCount: Int
    ): String = when (language) {
        AppLanguage.EN ->
            "[Sample AI Summary] Analyzed \"$fileName\" with an overall ${overallRisk.name} risk rating ($score/100). Flagged $clauseCount notable clauses ($highCount high-risk) and $contradictionCount potential contradictions."
        AppLanguage.KN ->
            "[ಮಾದರಿ AI ಸಾರಾಂಶ] \"$fileName\" ದಾಖಲೆಯನ್ನು ವಿಶ್ಲೇಷಿಸಲಾಗಿದೆ. ಒಟ್ಟು ಅಪಾಯ ಮಟ್ಟ: ${overallRisk.name} ($score/100). $clauseCount ಪ್ರಮುಖ ಷರತ್ತುಗಳು ($highCount ಹೆಚ್ಚಿನ ಅಪಾಯ) ಮತ್ತು $contradictionCount ವಿರೋಧಾಭಾಸಗಳು ಪತ್ತೆಯಾಗಿವೆ."
        AppLanguage.HI ->
            "[नमूना AI सारांश] \"$fileName\" का विश्लेषण पूरा हुआ। कुल जोखिम स्तर: ${overallRisk.name} ($score/100)। $clauseCount प्रमुख खंड ($highCount उच्च जोखिम) और $contradictionCount संभावित विरोधाभास पहचाने गए।"
        AppLanguage.TE ->
            "[నమూనా AI సారాంశం] \"$fileName\" పత్రం విశ్లేషించబడింది. మొత్తం ప్రమాద స్థాయి: ${overallRisk.name} ($score/100). $clauseCount ముఖ్య నిబంధనలు ($highCount అధిక ప్రమాదం) మరియు $contradictionCount వైరుధ్యాలు గుర్తించబడ్డాయి."
    }
}
