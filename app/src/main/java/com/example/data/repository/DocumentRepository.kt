package com.example.data.repository

import com.example.data.local.ContradictionEntity
import com.example.data.local.DocumentAnalysisEntity
import com.example.data.local.DocumentDao
import com.example.data.local.DocumentWithDetails
import com.example.data.local.LegalObligationEntity
import com.example.data.local.ObligationDao
import com.example.data.local.QaMessageEntity
import com.example.data.local.RiskClauseEntity
import com.example.data.local.SessionPreferences
import com.example.domain.model.AppLanguage
import com.example.domain.model.CategoryCount
import com.example.domain.model.Contradiction
import com.example.domain.model.DashboardStats
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.DocumentAnalysisStatus
import com.example.domain.model.IntelligenceSummary
import com.example.domain.model.LegalObligation
import com.example.domain.model.ObligationType
import com.example.domain.model.QaMessage
import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel
import com.example.domain.model.RiskTrendPoint
import com.example.domain.util.ClauseRecommendationEngine
import com.example.domain.util.LegalDocumentValidator
import com.example.domain.util.LegalRiskPredictor
import com.example.domain.util.ObligationExtractor
import com.example.domain.util.PiiMaskingEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.concurrent.TimeUnit

class DocumentRepository(
    private val documentDao: DocumentDao,
    private val obligationDao: ObligationDao,
    private val legalAiRepository: LegalAiRepository,
    private val preferences: SessionPreferences,
    private val filesDir: File? = null
) {
    /**
     * All uploaded documents for the user's Documents screen (all statuses).
     */
    fun observeDocuments(userId: Long): Flow<List<DocumentAnalysis>> =
        documentDao.observeDocumentsForUser(userId).map { list ->
            list.map { it.toDomain() }
        }

    /**
     * Only valid completed legal analyses with numeric risk scores (used for Dashboard metrics,
     * Risk Analytics, Portfolio Risk Distribution, and cross-document search).
     */
    fun observeAnalyzedDocuments(userId: Long): Flow<List<DocumentAnalysis>> =
        observeDocuments(userId).map { list ->
            list.filter { it.isEligibleForAnalytics }
        }

    /**
     * Valid legal documents (completed or indeterminate) eligible for document-scoped workflows.
     */
    fun observeValidLegalDocuments(userId: Long): Flow<List<DocumentAnalysis>> =
        observeDocuments(userId).map { list ->
            list.filter {
                it.isValidLegalDocument &&
                    (it.analysisStatus == DocumentAnalysisStatus.ANALYZED ||
                        it.analysisStatus == DocumentAnalysisStatus.UNDETERMINED)
            }
        }

    fun observeDocument(documentId: Long): Flow<DocumentAnalysis?> =
        documentDao.observeDocumentById(documentId).map { it?.toDomain() }

    fun observeObligations(userId: Long): Flow<List<LegalObligation>> =
        obligationDao.observeObligationsForUser(userId).map { list ->
            list.map { it.toDomain() }
        }

    fun observeDashboardStats(userId: Long): Flow<DashboardStats> =
        observeAnalyzedDocuments(userId).map { docs ->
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

    fun observeIntelligenceSummary(userId: Long): Flow<IntelligenceSummary> =
        combine(
            observeAnalyzedDocuments(userId),
            observeObligations(userId)
        ) { docs, obligations ->
            if (docs.isEmpty()) {
                IntelligenceSummary(
                    totalDocuments = 0,
                    averageRiskScore = 0,
                    frequentRiskCategories = emptyList(),
                    missingClauseStats = emptyList(),
                    documentTypeStats = emptyList(),
                    riskTrend = emptyList(),
                    upcomingObligationsCount = obligations.count { !it.isCompleted }
                )
            } else {
                val categoryFreq = docs
                    .flatMap { it.clauses }
                    .groupingBy { it.category }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .take(6)
                    .map { CategoryCount(it.key, it.value) }

                val missingFreq = docs
                    .flatMap { doc ->
                        val text = if (doc.piiMaskingEnabled) doc.maskedText else doc.originalText
                        ClauseRecommendationEngine.detectMissingClauses(text, doc.documentType).map { it.title }
                    }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .take(6)
                    .map { CategoryCount(it.key, it.value) }

                val docTypes = docs
                    .map { doc ->
                        doc.documentType.ifBlank {
                            val text = if (doc.piiMaskingEnabled) doc.maskedText else doc.originalText
                            LegalRiskPredictor.classifyDocumentCategory(doc.fileName, text)
                        }
                    }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .map { CategoryCount(it.key, it.value) }

                val trend = docs
                    .sortedBy { it.createdAt }
                    .takeLast(8)
                    .map { RiskTrendPoint(it.fileName, it.riskScore, it.createdAt) }

                IntelligenceSummary(
                    totalDocuments = docs.size,
                    averageRiskScore = docs.map { it.riskScore }.average().toInt(),
                    frequentRiskCategories = categoryFreq,
                    missingClauseStats = missingFreq,
                    documentTypeStats = docTypes,
                    riskTrend = trend,
                    upcomingObligationsCount = obligations.count { !it.isCompleted }
                )
            }
        }

    fun persistUploadedFileBytes(userId: Long, fileName: String, bytes: ByteArray): String? {
        val baseDir = filesDir ?: return null
        return runCatching {
            val userDir = File(File(baseDir, "documents"), "user_$userId").apply { mkdirs() }
            val safeName = fileName.ifBlank { "document.bin" }.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val target = File(userDir, "${System.currentTimeMillis()}_$safeName")
            target.writeBytes(bytes)
            target.absolutePath
        }.getOrNull()
    }

    suspend fun recordUploadedDocument(
        userId: Long,
        fileName: String,
        fileType: String,
        pageCount: Int,
        rawText: String,
        status: DocumentAnalysisStatus,
        language: AppLanguage,
        errorMessage: String? = null,
        storedFilePath: String? = null,
        existingDocumentId: Long? = null
    ): Long {
        val safeName = fileName.ifBlank { "Uploaded_Document" }
        val masking = PiiMaskingEngine.mask(rawText)
        val docType = if (rawText.isNotBlank() && status == DocumentAnalysisStatus.UPLOADED) {
            LegalDocumentValidator.identifyDocumentType(safeName, rawText)
        } else if (status == DocumentAnalysisStatus.NOT_LEGAL) {
            "Non-Legal Content"
        } else {
            LegalDocumentValidator.UNABLE_TO_DETERMINE
        }
        val entity = DocumentAnalysisEntity(
            id = existingDocumentId ?: 0L,
            userId = userId,
            fileName = safeName,
            fileType = fileType.ifBlank { "FILE" },
            pageCount = pageCount.coerceAtLeast(0),
            originalText = rawText,
            maskedText = masking.maskedText,
            piiMaskingEnabled = true,
            aadhaarCount = masking.aadhaarCount,
            panCount = masking.panCount,
            phoneCount = masking.phoneCount,
            emailCount = masking.emailCount,
            overallRiskLevel = RiskLevel.LOW.name,
            riskScore = -1,
            summary = errorMessage ?: "Uploaded and awaiting analysis.",
            languageCode = language.code,
            isSampleAi = true,
            aiSourceLabel = "LexGuard Document Vault",
            analysisStatus = status.name,
            documentType = docType,
            isValidLegalDocument = status != DocumentAnalysisStatus.NOT_LEGAL && status != DocumentAnalysisStatus.UNREADABLE,
            errorMessage = errorMessage,
            storedFilePath = storedFilePath
        )
        return documentDao.replaceAnalysisForDocument(
            document = entity,
            clauses = emptyList(),
            contradictions = emptyList()
        )
    }

    suspend fun analyzeAndSaveDocument(
        userId: Long,
        fileName: String,
        fileType: String,
        pageCount: Int,
        rawText: String,
        maskPii: Boolean,
        language: AppLanguage,
        existingDocumentId: Long? = null,
        storedFilePath: String? = null
    ): Result<Long> {
        return try {
            require(rawText.trim().length >= 20) {
                "Document text is too short to analyze. Please upload a valid PDF/DOCX or paste contract text."
            }

            val masking = PiiMaskingEngine.mask(rawText)
            val analysisInputText = if (maskPii) masking.maskedText else rawText
            val storeOriginal = preferences.storeOriginalText.first()
            val defaultReminderDays = preferences.reminderDaysBefore.first()

            val aiResult = legalAiRepository.analyzeDocument(
                maskedText = analysisInputText,
                fileName = fileName,
                language = language
            ).getOrThrow()

            val safeName = fileName.ifBlank { "Legal_Agreement.txt" }

            if (!aiResult.isValidLegalDocument) {
                val rejectionMsg = aiResult.validationMessage ?: LegalDocumentValidator.NON_LEGAL_REJECTION_MESSAGE
                if (existingDocumentId != null || storedFilePath != null) {
                    recordUploadedDocument(
                        userId = userId,
                        fileName = safeName,
                        fileType = fileType,
                        pageCount = pageCount,
                        rawText = rawText,
                        status = DocumentAnalysisStatus.NOT_LEGAL,
                        language = language,
                        errorMessage = rejectionMsg,
                        storedFilePath = storedFilePath,
                        existingDocumentId = existingDocumentId
                    )
                }
                return Result.failure(IllegalArgumentException(rejectionMsg))
            }

            val finalStatus = if (aiResult.isIndeterminate) {
                DocumentAnalysisStatus.UNDETERMINED
            } else {
                DocumentAnalysisStatus.ANALYZED
            }

            val existingCreatedAt = existingDocumentId?.let { id ->
                documentDao.getDocumentById(id)?.document?.createdAt
            }

            val docEntity = DocumentAnalysisEntity(
                id = existingDocumentId ?: 0L,
                userId = userId,
                fileName = safeName,
                fileType = fileType,
                pageCount = pageCount.coerceAtLeast(1),
                originalText = if (storeOriginal) rawText else masking.maskedText,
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
                aiSourceLabel = aiResult.aiSourceLabel,
                createdAt = existingCreatedAt ?: System.currentTimeMillis(),
                analysisStatus = finalStatus.name,
                documentType = aiResult.documentType,
                isValidLegalDocument = true,
                errorMessage = null,
                storedFilePath = storedFilePath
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
                    endOffset = c.endOffset,
                    pageNumber = c.pageNumber,
                    sectionRef = c.sectionRef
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

            val docId = documentDao.replaceAnalysisForDocument(
                document = docEntity,
                clauses = clauseEntities,
                contradictions = contradictionEntities
            )

            if (finalStatus == DocumentAnalysisStatus.ANALYZED) {
                val extractedObligations = ObligationExtractor.extractObligations(
                    userId = userId,
                    documentId = docId,
                    documentName = safeName,
                    text = analysisInputText,
                    defaultReminderDays = defaultReminderDays
                )
                if (extractedObligations.isNotEmpty()) {
                    obligationDao.insertObligations(extractedObligations)
                }
            }

            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun analyzeStoredDocument(
        documentId: Long,
        userId: Long,
        language: AppLanguage? = null
    ): Result<Long> {
        val docWithDetails = documentDao.getDocumentById(documentId)
            ?: return Result.failure(IllegalStateException("Document not found."))
        val doc = docWithDetails.document
        val text = doc.originalText.ifBlank { doc.maskedText }
        if (text.trim().length < 20) {
            return Result.failure(IllegalArgumentException("No readable text is stored for this document."))
        }
        return analyzeAndSaveDocument(
            userId = userId,
            fileName = doc.fileName,
            fileType = doc.fileType,
            pageCount = doc.pageCount,
            rawText = text,
            maskPii = doc.piiMaskingEnabled,
            language = language ?: AppLanguage.fromCode(doc.languageCode),
            existingDocumentId = doc.id,
            storedFilePath = doc.storedFilePath
        )
    }

    suspend fun addCustomObligation(
        userId: Long,
        documentId: Long?,
        documentName: String,
        type: ObligationType,
        title: String,
        description: String,
        dueDateText: String,
        dueTimestamp: Long,
        reminderDaysBefore: Int
    ): Result<Long> {
        return try {
            require(title.trim().length >= 3) { "Please enter an obligation or deadline title." }
            val entity = LegalObligationEntity(
                userId = userId,
                documentId = documentId,
                documentName = documentName.ifBlank { "Custom Legal Reminder" },
                obligationType = type.name,
                title = title.trim(),
                description = description.trim().ifBlank { title.trim() },
                dueDateText = dueDateText.trim().ifBlank { "Upcoming" },
                dueTimestamp = dueTimestamp,
                reminderEnabled = true,
                reminderDaysBefore = reminderDaysBefore.coerceIn(1, 30),
                isCompleted = false
            )
            Result.success(obligationDao.insertObligation(entity))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleObligationComplete(id: Long, userId: Long, completed: Boolean) {
        obligationDao.setCompleted(id, userId, completed)
    }

    suspend fun updateObligationReminder(id: Long, userId: Long, enabled: Boolean, daysBefore: Int) {
        obligationDao.updateReminder(id, userId, enabled, daysBefore.coerceIn(1, 30))
    }

    suspend fun deleteObligation(id: Long, userId: Long) {
        obligationDao.deleteObligation(id, userId)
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

            val domainDoc = doc.toDomain()
            val docText = if (domainDoc.piiMaskingEnabled) domainDoc.maskedText else domainDoc.originalText
            val (answerText, isRuleBased) = legalAiRepository.answerQuestion(
                documentId = documentId,
                fileName = domainDoc.fileName,
                maskedText = docText,
                summary = domainDoc.summary,
                clauses = domainDoc.clauses,
                contradictions = domainDoc.contradictions,
                conversationHistory = domainDoc.qaMessages,
                question = cleanQ,
                language = language
            ).getOrThrow()

            documentDao.insertQaMessage(
                QaMessageEntity(
                    documentId = documentId,
                    text = answerText,
                    isUserMessage = false,
                    languageCode = language.code,
                    isSampleNotice = isRuleBased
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
            val filePath = documentDao.getStoredFilePath(documentId, userId)
            documentDao.deleteDocument(documentId, userId)
            deleteLocalFileQuietly(filePath)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun applyRetentionPolicy(userId: Long): Int {
        val retentionDays = preferences.documentRetentionDays.first()
        if (retentionDays <= 0) return 0
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(retentionDays.toLong())
        return documentDao.deleteDocumentsOlderThan(userId, cutoff)
    }

    suspend fun deleteAllDocuments(userId: Long): Int {
        val paths = documentDao.getStoredFilePathsForUser(userId)
        val count = documentDao.deleteAllDocumentsForUser(userId)
        paths.forEach { deleteLocalFileQuietly(it) }
        return count
    }

    private fun deleteLocalFileQuietly(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }

    private fun LegalObligationEntity.toDomain(): LegalObligation = LegalObligation(
        id = id,
        userId = userId,
        documentId = documentId,
        documentName = documentName,
        type = ObligationType.entries.firstOrNull { it.name == obligationType } ?: ObligationType.RESPONSIBILITY,
        title = title,
        description = description,
        dueDateText = dueDateText,
        dueTimestamp = dueTimestamp,
        reminderEnabled = reminderEnabled,
        reminderDaysBefore = reminderDaysBefore,
        isCompleted = isCompleted,
        createdAt = createdAt
    )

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
                endOffset = it.endOffset,
                pageNumber = it.pageNumber,
                sectionRef = it.sectionRef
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
        },
        analysisStatus = DocumentAnalysisStatus.fromName(document.analysisStatus),
        documentType = document.documentType,
        isValidLegalDocument = document.isValidLegalDocument,
        errorMessage = document.errorMessage,
        storedFilePath = document.storedFilePath
    )
}
