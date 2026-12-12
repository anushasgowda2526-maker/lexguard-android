package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionPreferences
import com.example.data.repository.DocumentRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.DocumentAnalysisStatus
import com.example.domain.model.ExtractionProgress
import com.example.domain.model.ExtractionStatus
import com.example.domain.model.PiiMaskingResult
import com.example.domain.util.DocumentTextExtractor
import com.example.domain.util.PiiMaskingEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AnalyzeUiState(
    val fileName: String = "",
    val fileType: String = "TEXT",
    val pageCount: Int = 1,
    val rawText: String = "",
    val maskingPreview: PiiMaskingResult = PiiMaskingEngine.mask(""),
    val maskPiiEnabled: Boolean = true,
    val selectedLanguage: AppLanguage = AppLanguage.EN,
    val isExtracting: Boolean = false,
    val extractionProgress: ExtractionProgress = ExtractionProgress(),
    val extractionStatus: ExtractionStatus = ExtractionStatus.IDLE,
    val ocrUsed: Boolean = false,
    val ocrEngineLabel: String? = null,
    val ocrConfidence: Float? = null,
    val warnings: List<String> = emptyList(),
    val pageErrors: List<String> = emptyList(),
    val canRetryExtraction: Boolean = false,
    val isAnalyzing: Boolean = false,
    val errorMessage: String? = null,
    val completedDocumentId: Long? = null,
    val trackedDocumentId: Long? = null,
    val storedFilePath: String? = null
)

class AnalyzeViewModel(
    private val documentRepository: DocumentRepository,
    private val documentExtractor: DocumentTextExtractor,
    private val preferences: SessionPreferences,
    private val userId: Long
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyzeUiState())
    val uiState: StateFlow<AnalyzeUiState> = _uiState.asStateFlow()

    private var lastPickedUri: Uri? = null

    init {
        viewModelScope.launch {
            val lang = preferences.defaultAnalysisLanguage.first()
            val maskDefault = preferences.maskPiiByDefault.first()
            _uiState.update {
                it.copy(
                    selectedLanguage = lang,
                    maskPiiEnabled = maskDefault
                )
            }
        }
    }

    fun onDocumentPicked(context: Context, uri: Uri) {
        lastPickedUri = uri
        runExtraction(context, uri, existingDocId = null)
    }

    fun retryExtraction(context: Context) {
        val uri = lastPickedUri ?: return
        runExtraction(context, uri, existingDocId = _uiState.value.trackedDocumentId)
    }

    fun clearDocument() {
        lastPickedUri = null
        _uiState.update {
            it.copy(
                fileName = "",
                fileType = "TEXT",
                pageCount = 0,
                rawText = "",
                maskingPreview = PiiMaskingEngine.mask(""),
                isExtracting = false,
                extractionProgress = ExtractionProgress(),
                extractionStatus = ExtractionStatus.IDLE,
                ocrUsed = false,
                ocrEngineLabel = null,
                ocrConfidence = null,
                warnings = emptyList(),
                pageErrors = emptyList(),
                canRetryExtraction = false,
                errorMessage = null,
                completedDocumentId = null,
                trackedDocumentId = null,
                storedFilePath = null
            )
        }
    }

    private fun runExtraction(context: Context, uri: Uri, existingDocId: Long?) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    fileName = "",
                    fileType = "TEXT",
                    pageCount = 0,
                    rawText = "",
                    maskingPreview = PiiMaskingEngine.mask(""),
                    isExtracting = true,
                    extractionProgress = ExtractionProgress(
                        status = ExtractionStatus.DETECTING_TYPE,
                        message = "Reading document..."
                    ),
                    extractionStatus = ExtractionStatus.DETECTING_TYPE,
                    ocrUsed = false,
                    ocrEngineLabel = null,
                    ocrConfidence = null,
                    warnings = emptyList(),
                    pageErrors = emptyList(),
                    errorMessage = null,
                    completedDocumentId = null,
                    canRetryExtraction = true
                )
            }

            val outcome = documentExtractor.extractFromUri(
                context = context,
                uri = uri,
                language = _uiState.value.selectedLanguage,
                onProgress = { progress ->
                    _uiState.update { it.copy(extractionProgress = progress) }
                }
            )

            // Copy original file bytes to internal app storage so Documents tab can manage it
            val storedPath = runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.isNotEmpty() && bytes.size <= 15 * 1024 * 1024) {
                        documentRepository.persistUploadedFileBytes(userId, outcome.fileName, bytes)
                    } else null
                }
            }.getOrNull()

            // Persist the uploaded document state cleanly in Documents
            val trackedId = if (outcome.fileName.isNotBlank()) {
                val uploadStatus = if (outcome.isUsableText) {
                    DocumentAnalysisStatus.UPLOADED
                } else {
                    DocumentAnalysisStatus.UNREADABLE
                }
                runCatching {
                    documentRepository.recordUploadedDocument(
                        userId = userId,
                        fileName = outcome.fileName,
                        fileType = outcome.fileType,
                        pageCount = outcome.pageCount,
                        rawText = outcome.extractedText,
                        status = uploadStatus,
                        language = _uiState.value.selectedLanguage,
                        errorMessage = outcome.errorMessage,
                        storedFilePath = storedPath,
                        existingDocumentId = existingDocId
                    )
                }.getOrNull()
            } else {
                existingDocId
            }

            val masking = PiiMaskingEngine.mask(outcome.extractedText)
            _uiState.update {
                it.copy(
                    fileName = outcome.fileName,
                    fileType = outcome.fileType,
                    pageCount = outcome.pageCount,
                    rawText = outcome.extractedText,
                    maskingPreview = masking,
                    isExtracting = false,
                    extractionProgress = ExtractionProgress(
                        status = outcome.status,
                        currentPage = outcome.pageCount,
                        totalPages = outcome.pageCount
                    ),
                    extractionStatus = outcome.status,
                    ocrUsed = outcome.ocrUsed,
                    ocrEngineLabel = outcome.ocrEngineLabel,
                    ocrConfidence = outcome.ocrConfidence,
                    warnings = outcome.warnings,
                    pageErrors = outcome.pageErrors,
                    errorMessage = outcome.errorMessage,
                    canRetryExtraction = true,
                    trackedDocumentId = trackedId,
                    storedFilePath = storedPath
                )
            }
        }
    }

    fun onRawTextChanged(newText: String) {
        val masking = PiiMaskingEngine.mask(newText)
        _uiState.update {
            it.copy(
                rawText = newText,
                maskingPreview = masking,
                errorMessage = null,
                fileName = if (it.fileName.isBlank()) "Pasted_Contract.txt" else it.fileName
            )
        }
    }

    fun onFileNameChanged(name: String) {
        _uiState.update { it.copy(fileName = name) }
    }

    fun onMaskPiiToggled(enabled: Boolean) {
        _uiState.update { it.copy(maskPiiEnabled = enabled) }
    }

    fun onLanguageSelected(language: AppLanguage) {
        _uiState.update { it.copy(selectedLanguage = language) }
        viewModelScope.launch {
            preferences.setLanguage(language)
        }
    }

    fun runAnalysis() {
        val state = _uiState.value
        if (state.isAnalyzing || state.isExtracting) return

        val trimmedText = state.rawText.trim()
        if (trimmedText.length < 20) {
            _uiState.update {
                it.copy(
                    errorMessage = "No sufficient document text to analyze (minimum 20 characters). Extract a document or enter contract text first."
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true, errorMessage = null) }
            documentRepository.analyzeAndSaveDocument(
                userId = userId,
                fileName = state.fileName.ifBlank { "Legal_Document.txt" },
                fileType = state.fileType,
                pageCount = state.pageCount.coerceAtLeast(1),
                rawText = trimmedText,
                maskPii = state.maskPiiEnabled,
                language = state.selectedLanguage,
                existingDocumentId = state.trackedDocumentId,
                storedFilePath = state.storedFilePath
            ).onSuccess { docId ->
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        completedDocumentId = docId,
                        trackedDocumentId = docId
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        errorMessage = err.localizedMessage ?: "Analysis failed."
                    )
                }
            }
        }
    }

    fun consumeNavigation() {
        _uiState.update { it.copy(completedDocumentId = null) }
    }
}
