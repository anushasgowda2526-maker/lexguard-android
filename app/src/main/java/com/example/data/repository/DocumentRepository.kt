package com.example.data.repository

import com.example.data.local.ContradictionEntity
import com.example.data.local.DocumentAnalysisEntity
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentWithDetails
import com.example.data.local.QaMessageEntity
import com.example.data.local.RiskClauseEntity
import com.example.domain.model.AppLanguage
import com.example.domain.model.Contradiction
import com.example.domain.model.DashboardStats
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.QaMessage
import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel
import com.example.domain.util.PiiMaskingEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class DocumentRepository(
    private val documentDao: DocumentDao,
    private val legalAiRepository: LegalAiRepository
) {
    fun observeDocuments(userId: Long): Flow<List<DocumentAnalysis>> =
        documentDao.observeDocumentsForUser(userId).map { list ->
            list.map { it.toDomain() }
        }

    fun observeDocument(documentId: Long): Flow<DocumentAnalysis?> =
        documentDao.observeDocumentById(documentId).map { it?.toDomain() }

    fun observeDashboardStats(userId: Long): Flow<DashboardStats> =
        observeDocuments(userId).map { docs ->
            if (docs.isEmpty()) {
                DashboardStats()
            } else {
                DashboardStats(
                    totalDocuments = docs.size,
                    highRiskDocuments = docs.count { it.overallRiskLevel == RiskLevel.HIGH },
                    mediumRiskDocuments = docs.count { it.overallRiskLevel == RiskLevel.MEDIUM },
                    lowRiskDocuments = docs.count { it.overallRiskLevel == RiskLevel.LOW },
                    totalHighRiskClauses = docs.sumOf { it.highRiskCount },
                    totalContradictions = docs.sumOf { it.contradictions.size },
                    totalPiiMasked = docs.sumOf { it.totalPiiMasked },
                    averageRiskScore = docs.map { it.riskScore }.average().toInt()
                )
            }
        }

    suspend fun analyzeAndSaveDocument(
        userId: Long,
        fileName: String,
        fileType: String,
        pageCount: Int,
        rawText: String,
        maskPii: Boolean,
        language: AppLanguage
    ): Result<Long> {
        return try {
            require(rawText.trim().length >= 20) {
                "Document text is too short to analyze. Please upload a valid PDF/DOCX or paste contract text."
            }

            val masking = PiiMaskingEngine.mask(rawText)
            val analysisInputText = if (maskPii) masking.maskedText else rawText

            val aiResult = legalAiRepository.analyzeDocument(
                maskedText = analysisInputText,
                fileName = fileName,
                language = language
            ).getOrThrow()

            val docEntity = DocumentAnalysisEntity(
                userId = userId,
                fileName = fileName.ifBlank { "Legal_Agreement.txt" },
                fileType = fileType,
                pageCount = pageCount.coerceAtLeast(1),
                originalText = rawText,
                maskedText = masking.maskedText,
                piiMaskingEnabled = maskPii,
                aadhaarCount = masking.aadhaarCount,
                panCount = masking.panCount,
                phoneCount = masking.phoneCount,
                emailCount = masking.emailCount,
                overallRiskLevel = aiResult.overallRiskLevel.name,
                riskScore = aiResult.riskScore,
                summary = aiResult.summary,
                languageCode = language.code,
                isSampleAi = aiResult.isSampleAi,
                aiSourceLabel = aiResult.aiSourceLabel
            )

            val clauseEntities = aiResult.clauses.map { c ->
                RiskClauseEntity(
                    documentId = 0L,
                    clauseTitle = c.clauseTitle,
                    clauseExcerpt = c.clauseExcerpt,
                    riskLevel = c.riskLevel.name,
                    category = c.category,
                    explanation = c.explanation,
                    recommendation = c.recommendation,
                    startOffset = c.startOffset,
                    endOffset = c.endOffset
                )
            }

            val contradictionEntities = aiResult.contradictions.map { con ->
                ContradictionEntity(
                    documentId = 0L,
                    clauseA = con.clauseA,
                    clauseB = con.clauseB,
                    description = con.description,
                    severity = con.severity.name
                )
            }

            val docId = documentDao.insertFullAnalysis(
                document = docEntity,
                clauses = clauseEntities,
                contradictions = contradictionEntities
            )
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun askQuestion(
        documentId: Long,
        question: String,
        language: AppLanguage
    ): Result<Unit> {
        return try {
            val cleanQ = question.trim()
            require(cleanQ.isNotEmpty()) { "Please enter a question about the document." }
            val doc = documentDao.getDocumentById(documentId)
                ?: error("Document analysis not found.")

            documentDao.insertQaMessage(
                QaMessageEntity(
                    documentId = documentId,
                    text = cleanQ,
                    isUserMessage = true,
                    languageCode = language.code,
                    isSampleNotice = false
                )
            )

            val docText = if (doc.document.piiMaskingEnabled) doc.document.maskedText else doc.document.originalText
            val (answerText, isSample) = legalAiRepository.answerQuestion(
                documentId = documentId,
                maskedText = docText,
                summary = doc.document.summary,
                question = cleanQ,
                language = language
            ).getOrThrow()

            documentDao.insertQaMessage(
                QaMessageEntity(
                    documentId = documentId,
                    text = answerText,
                    isUserMessage = false,
                    languageCode = language.code,
                    isSampleNotice = isSample
                )
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteDocument(documentId: Long, userId: Long): Result<Unit> {
        return try {
            documentDao.deleteDocument(documentId, userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun DocumentWithDetails.toDomain(): DocumentAnalysis = DocumentAnalysis(
        id = document.id,
        userId = document.userId,
        fileName = document.fileName,
        fileType = document.fileType,
        pageCount = document.pageCount,
        originalText = document.originalText,
        maskedText = document.maskedText,
        piiMaskingEnabled = document.piiMaskingEnabled,
        aadhaarCount = document.aadhaarCount,
        panCount = document.panCount,
        phoneCount = document.phoneCount,
        emailCount = document.emailCount,
        overallRiskLevel = RiskLevel.fromName(document.overallRiskLevel),
        riskScore = document.riskScore,
        summary = document.summary,
        language = AppLanguage.fromCode(document.languageCode),
        isSampleAi = document.isSampleAi,
        aiSourceLabel = document.aiSourceLabel,
        createdAt = document.createdAt,
        clauses = clauses.map {
            RiskClause(
                id = it.id,
                documentId = it.documentId,
                clauseTitle = it.clauseTitle,
                clauseExcerpt = it.clauseExcerpt,
                riskLevel = RiskLevel.fromName(it.riskLevel),
                category = it.category,
                explanation = it.explanation,
                recommendation = it.recommendation,
                startOffset = it.startOffset,
                endOffset = it.endOffset
            )
        },
        contradictions = contradictions.map {
            Contradiction(
                id = it.id,
                documentId = it.documentId,
                clauseA = it.clauseA,
                clauseB = it.clauseB,
                description = it.description,
                severity = RiskLevel.fromName(it.severity)
            )
        },
        qaMessages = qaMessages.sortedBy { it.createdAt }.map {
            QaMessage(
                id = it.id,
                documentId = it.documentId,
                text = it.text,
                isUserMessage = it.isUserMessage,
                language = AppLanguage.fromCode(it.languageCode),
                isSampleNotice = it.isSampleNotice,
                createdAt = it.createdAt
            )
        }
    )
}
