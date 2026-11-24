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
    SIZE_LIMIT_EXCEEDED,
    OCR_FAILED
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
    val endOffset: Int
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
    val aiSourceLabel: String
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
    val qaMessages: List<QaMessage> = emptyList()
) {
    val totalPiiMasked: Int
        get() = aadhaarCount + panCount + phoneCount + emailCount

    val highRiskCount: Int
        get() = clauses.count { it.riskLevel == RiskLevel.HIGH }

    val mediumRiskCount: Int
        get() = clauses.count { it.riskLevel == RiskLevel.MEDIUM }

    val lowRiskCount: Int
        get() = clauses.count { it.riskLevel == RiskLevel.LOW }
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
    val createdAt: Long
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
