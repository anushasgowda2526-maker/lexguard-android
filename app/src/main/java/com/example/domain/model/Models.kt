package com.example.domain.model

enum class AppLanguage(val code: String, val nativeLabel: String, val englishName: String) {
    EN("en", "English", "English"),
    KN("kn", "ಕನ್ನಡ", "Kannada"),
    HI("hi", "हिन्दी", "Hindi"),
    TE("te", "తెలుగు", "Telugu");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: EN
    }
}

enum class ThemeMode(val label: String) {
    LIGHT("Light Mode"),
    DARK("Dark Mode"),
    SYSTEM("System Default");

    companion object {
        fun fromName(raw: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class TextSizeOption(val label: String, val scale: Float) {
    COMPACT("Compact", 0.92f),
    STANDARD("Standard", 1.0f),
    LARGE("Large", 1.14f);

    companion object {
        fun fromName(raw: String?): TextSizeOption =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STANDARD
    }
}

enum class DocumentRetention(val days: Int, val label: String) {
    FOREVER(0, "Keep Forever"),
    DAYS_30(30, "Auto-delete after 30 days"),
    DAYS_90(90, "Auto-delete after 90 days"),
    DAYS_180(180, "Auto-delete after 180 days");

    companion object {
        fun fromDays(days: Int): DocumentRetention =
            entries.firstOrNull { it.days == days } ?: FOREVER
    }
}

enum class RiskLevel(val weight: Int) {
    HIGH(3),
    MEDIUM(2),
    LOW(1);

    companion object {
        fun fromName(raw: String?): RiskLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LOW
    }
}

enum class PiiType {
    AADHAAR,
    PAN,
    PHONE,
    EMAIL
}

data class MaskedSpan(
    val type: PiiType,
    val originalPreview: String,
    val maskedValue: String,
    val startIndex: Int,
    val endIndex: Int
)

data class PiiMaskingResult(
    val originalText: String,
    val maskedText: String,
    val aadhaarCount: Int,
    val panCount: Int,
    val phoneCount: Int,
    val emailCount: Int,
    val spans: List<MaskedSpan>
) {
    val totalMasked: Int
        get() = aadhaarCount + panCount + phoneCount + emailCount
}

enum class ExtractionStatus {
    IDLE,
    DETECTING_TYPE,
    EXTRACTING_DIGITAL_TEXT,
    RUNNING_OCR,
    COMPLETED,
    PARTIAL_SUCCESS,
    SCANNED_NO_TEXT,
    EMPTY_DOCUMENT,
    UNSUPPORTED_FORMAT,
    CORRUPTED_FILE,
    PASSWORD_PROTECTED,
    SIZE_LIMIT_EXCEEDED,
    OCR_FAILED
}

enum class DocumentAnalysisStatus(val label: String) {
    UPLOADED("Uploaded"),
    ANALYZED("Analyzed"),
    NOT_LEGAL("Not Legal"),
    UNREADABLE("Unreadable"),
    FAILED("Failed"),
    UNDETERMINED("Unable to determine");

    companion object {
        fun fromName(raw: String?): DocumentAnalysisStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ANALYZED
    }
}

data class ExtractionProgress(
    val status: ExtractionStatus = ExtractionStatus.IDLE,
    val currentPage: Int = 0,
    val totalPages: Int = 0,
    val ocrPagesProcessed: Int = 0,
    val message: String = ""
)

data class OcrResult(
    val text: String,
    val averageConfidence: Float? = null,
    val blockCount: Int = 0,
    val engineName: String = "ML Kit",
    val warning: String? = null
)

data class ExtractionOutcome(
    val status: ExtractionStatus,
    val fileName: String,
    val fileType: String,
    val pageCount: Int,
    val extractedText: String,
    val ocrUsed: Boolean = false,
    val ocrEngineLabel: String? = null,
    val ocrConfidence: Float? = null,
    val warnings: List<String> = emptyList(),
    val pageErrors: List<String> = emptyList(),
    val errorMessage: String? = null
) {
    val isUsableText: Boolean
        get() = extractedText.isNotBlank() &&
            (status == ExtractionStatus.COMPLETED || status == ExtractionStatus.PARTIAL_SUCCESS)
}

data class RiskClause(
    val id: Long = 0L,
    val documentId: Long = 0L,
    val clauseTitle: String,
    val clauseExcerpt: String,
    val riskLevel: RiskLevel,
    val category: String,
    val explanation: String,
    val recommendation: String,
    val startOffset: Int,
    val endOffset: Int,
    val pageNumber: Int? = null,
    val sectionRef: String? = null
)

data class Contradiction(
    val id: Long = 0L,
    val documentId: Long = 0L,
    val clauseA: String,
    val clauseB: String,
    val description: String,
    val severity: RiskLevel
)

data class QaMessage(
    val id: Long = 0L,
    val documentId: Long = 0L,
    val text: String,
    val isUserMessage: Boolean,
    val language: AppLanguage,
    val isSampleNotice: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class LegalAnalysisOutput(
    val overallRiskLevel: RiskLevel,
    val riskScore: Int,
    val summary: String,
    val clauses: List<RiskClause>,
    val contradictions: List<Contradiction>,
    val isSampleAi: Boolean,
    val aiSourceLabel: String,
    val isValidLegalDocument: Boolean = true,
    val isIndeterminate: Boolean = false,
    val documentType: String = "Legal Agreement",
    val validationMessage: String? = null
)

data class DocumentAnalysis(
    val id: Long,
    val userId: Long,
    val fileName: String,
    val fileType: String,
    val pageCount: Int,
    val originalText: String,
    val maskedText: String,
    val piiMaskingEnabled: Boolean,
    val aadhaarCount: Int,
    val panCount: Int,
    val phoneCount: Int,
    val emailCount: Int,
    val overallRiskLevel: RiskLevel,
    val riskScore: Int,
    val summary: String,
    val language: AppLanguage,
    val isSampleAi: Boolean,
    val aiSourceLabel: String,
    val createdAt: Long,
    val clauses: List<RiskClause> = emptyList(),
    val contradictions: List<Contradiction> = emptyList(),
    val qaMessages: List<QaMessage> = emptyList(),
    val analysisStatus: DocumentAnalysisStatus = DocumentAnalysisStatus.ANALYZED,
    val documentType: String = "Legal Agreement",
    val isValidLegalDocument: Boolean = true,
    val errorMessage: String? = null,
    val storedFilePath: String? = null
) {
    val totalPiiMasked: Int
        get() = aadhaarCount + panCount + phoneCount + emailCount

    val highRiskCount: Int
        get() = clauses.count { it.riskLevel == RiskLevel.HIGH }

    val mediumRiskCount: Int
        get() = clauses.count { it.riskLevel == RiskLevel.MEDIUM }

    val lowRiskCount: Int
        get() = clauses.count { it.riskLevel == RiskLevel.LOW }

    val isEligibleForAnalytics: Boolean
        get() = isValidLegalDocument &&
            analysisStatus == DocumentAnalysisStatus.ANALYZED &&
            riskScore >= 0
}

data class DashboardStats(
    val totalDocuments: Int = 0,
    val highRiskDocuments: Int = 0,
    val mediumRiskDocuments: Int = 0,
    val lowRiskDocuments: Int = 0,
    val totalHighRiskClauses: Int = 0,
    val totalContradictions: Int = 0,
    val totalPiiMasked: Int = 0,
    val averageRiskScore: Int = 0
)

data class UserProfile(
    val id: Long,
    val fullName: String,
    val email: String,
    val organization: String,
    val createdAt: Long,
    val photoPath: String? = null
)

// --- Advanced CSE-DS Legal Intelligence Models ---

data class RiskPredictionDetail(
    val predictedLevel: RiskLevel,
    val confidencePercent: Int,
    val category: String,
    val modelLabel: String,
    val topTerms: List<String>,
    val contributingFactors: List<String>
)

data class MissingClause(
    val id: String,
    val title: String,
    val category: String,
    val importance: RiskLevel,
    val problem: String,
    val whyItMatters: String,
    val actionToTake: String,
    val suggestedWording: String,
    val disclaimer: String = "Informational wording only — confirm suitability with qualified legal counsel before inserting into an agreement."
)

data class ClauseRecommendation(
    val title: String,
    val issueSummary: String,
    val alternativeWording: String,
    val whyHelpful: String,
    val disclaimer: String = "Suggested wording requires legal review and is not formal legal advice."
)

enum class ObligationType(val label: String) {
    PAYMENT("Payment Deadline"),
    RENEWAL("Renewal Date"),
    EXPIRY("Contract Expiry"),
    NOTICE("Notice Period"),
    RESPONSIBILITY("Responsibility")
}

data class LegalObligation(
    val id: Long = 0L,
    val userId: Long,
    val documentId: Long?,
    val documentName: String,
    val type: ObligationType,
    val title: String,
    val description: String,
    val dueDateText: String,
    val dueTimestamp: Long,
    val reminderEnabled: Boolean = true,
    val reminderDaysBefore: Int = 3,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class SimilarClauseMatch(
    val documentId: Long,
    val documentName: String,
    val clause: RiskClause,
    val similarityPercent: Int,
    val matchedTerms: List<String>
)

enum class ClauseDiffStatus(val label: String) {
    ADDED("Added"),
    REMOVED("Removed"),
    MODIFIED("Modified"),
    UNCHANGED("Unchanged")
}

data class ClauseDiffItem(
    val status: ClauseDiffStatus,
    val category: String,
    val textA: String?,
    val textB: String?,
    val riskA: RiskLevel?,
    val riskB: RiskLevel?,
    val impactNote: String
)

data class ContractComparisonResult(
    val docATitle: String,
    val docBTitle: String,
    val riskScoreA: Int,
    val riskScoreB: Int,
    val riskDelta: Int,
    val addedCount: Int,
    val removedCount: Int,
    val modifiedCount: Int,
    val penaltyChanges: List<String>,
    val paymentChanges: List<String>,
    val obligationChanges: List<String>,
    val diffs: List<ClauseDiffItem>
)

data class CategoryCount(
    val category: String,
    val count: Int
)

data class RiskTrendPoint(
    val documentName: String,
    val riskScore: Int,
    val timestamp: Long
)

data class IntelligenceSummary(
    val totalDocuments: Int,
    val averageRiskScore: Int,
    val frequentRiskCategories: List<CategoryCount>,
    val missingClauseStats: List<CategoryCount>,
    val documentTypeStats: List<CategoryCount>,
    val riskTrend: List<RiskTrendPoint>,
    val upcomingObligationsCount: Int
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
