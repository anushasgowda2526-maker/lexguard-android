package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionPreferences
import com.example.data.repository.DocumentRepository
import com.example.domain.model.AppLanguage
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
    val completedDocumentId: Long? = null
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
            val lang = preferences.selectedLanguage.first()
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
        runExtraction(context, uri)
    }

    fun retryExtraction(context: Context) {
        val uri = lastPickedUri ?: return
        runExtraction(context, uri)
    }

    private fun runExtraction(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExtracting = true,
                    extractionProgress = ExtractionProgress(
                        status = ExtractionStatus.DETECTING_TYPE,
                        message = "Starting document extraction..."
                    ),
                    extractionStatus = ExtractionStatus.DETECTING_TYPE,
                    warnings = emptyList(),
                    pageErrors = emptyList(),
                    errorMessage = null,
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
                    canRetryExtraction = true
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
                language = state.selectedLanguage
            ).onSuccess { docId ->
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        completedDocumentId = docId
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
