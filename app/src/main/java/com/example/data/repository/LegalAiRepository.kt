package com.example.data.repository

import android.util.Log
import com.example.data.local.SessionPreferences
import com.example.data.remote.AnalyzeDocumentRequestDto
import com.example.data.remote.DocumentQaRequestDto
import com.example.data.remote.FastApiClientProvider
import com.example.domain.model.AppLanguage
import com.example.domain.model.Contradiction
import com.example.domain.model.LegalAnalysisOutput
import com.example.domain.model.QaMessage
import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel
import com.example.domain.util.RuleBasedLegalAnalyzer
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
        fileName: String,
        maskedText: String,
        summary: String,
        clauses: List<RiskClause>,
        contradictions: List<Contradiction>,
        conversationHistory: List<QaMessage>,
        question: String,
        language: AppLanguage
    ): Result<Pair<String, Boolean>>

    suspend fun pingFastApiHealth(baseUrl: String): Result<String>
}

/**
 * Routes legal analysis and Q&A either to an externally configured AI service
 * or to the deterministic on-device [RuleBasedLegalAnalyzer].
 * Never fabricates AI inference when no live AI service is connected.
 */
class RoutingLegalAiRepository(
    private val preferences: SessionPreferences
) : LegalAiRepository {

    override suspend fun pingFastApiHealth(baseUrl: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val trimmed = baseUrl.trim()
                require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                    "Service URL must start with http:// or https://"
                }
                val service = FastApiClientProvider.create(trimmed)
                val response = service.checkHealth()
                Result.success("Connected: ${response.status} (${response.service ?: "External AI Service"})")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "External service health check failed", e)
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
                        aiSourceLabel = "External AI Legal Service"
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "External AI analysis failed", e)
                Result.failure(
                    IllegalStateException(
                        "External AI service failed: ${e.localizedMessage ?: "Unable to reach configured analysis server."}"
                    )
                )
            }
        }

        // No external AI server configured -> run deterministic document-specific rule-based analysis
        Result.success(RuleBasedLegalAnalyzer.analyze(maskedText, fileName, language))
    }

    override suspend fun answerQuestion(
        documentId: Long,
        fileName: String,
        maskedText: String,
        summary: String,
        clauses: List<RiskClause>,
        contradictions: List<Contradiction>,
        conversationHistory: List<QaMessage>,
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
                Log.e(TAG, "External AI Q&A failed", e)
                Result.failure(
                    IllegalStateException(
                        "External AI Q&A failed: ${e.localizedMessage ?: "Unable to reach configured analysis server."}"
                    )
                )
            }
        }

        val answer = RuleBasedLegalAnalyzer.answerQuestion(
            fileName = fileName,
            maskedText = maskedText,
            summary = summary,
            clauses = clauses,
            contradictions = contradictions,
            conversationHistory = conversationHistory,
            question = question,
            language = language
        )
        Result.success(answer to true)
    }

    private companion object {
        const val TAG = "LegalAiRepository"
    }
}
