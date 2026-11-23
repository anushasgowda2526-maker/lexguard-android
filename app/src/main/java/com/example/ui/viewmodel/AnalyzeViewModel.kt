package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionPreferences
import com.example.data.repository.DocumentRepository
import com.example.domain.model.AppLanguage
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
    val fileName: String = "Contract_Agreement.txt",
    val fileType: String = "TEXT",
    val pageCount: Int = 1,
    val rawText: String = "",
    val maskingPreview: PiiMaskingResult = PiiMaskingEngine.mask(""),
    val maskPiiEnabled: Boolean = true,
    val selectedLanguage: AppLanguage = AppLanguage.EN,
    val isExtracting: Boolean = false,
    val isAnalyzing: Boolean = false,
    val warningMessage: String? = null,
    val errorMessage: String? = null,
    val completedDocumentId: Long? = null
)

class AnalyzeViewModel(
    private val documentRepository: DocumentRepository,
    private val preferences: SessionPreferences,
    private val userId: Long
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyzeUiState())
    val uiState: StateFlow<AnalyzeUiState> = _uiState.asStateFlow()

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
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isExtracting = true,
                    errorMessage = null,
                    warningMessage = null
                )
            }
            DocumentTextExtractor.extractFromUri(context, uri)
                .onSuccess { extracted ->
                    val masking = PiiMaskingEngine.mask(extracted.text)
                    _uiState.update {
                        it.copy(
                            fileName = extracted.fileName,
                            fileType = extracted.fileType,
                            pageCount = extracted.pageCount,
                            rawText = extracted.text,
                            maskingPreview = masking,
                            isExtracting = false,
                            warningMessage = extracted.extractionWarning
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isExtracting = false,
                            errorMessage = err.localizedMessage ?: "Failed to read document."
                        )
                    }
                }
        }
    }

    fun onRawTextChanged(newText: String) {
        val masking = PiiMaskingEngine.mask(newText)
        _uiState.update {
            it.copy(
                rawText = newText,
                maskingPreview = masking,
                errorMessage = null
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

        viewModelScope.launch {
            _uiState.update { it.copy(isAnalyzing = true, errorMessage = null) }
            documentRepository.analyzeAndSaveDocument(
                userId = userId,
                fileName = state.fileName,
                fileType = state.fileType,
                pageCount = state.pageCount,
                rawText = state.rawText,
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
