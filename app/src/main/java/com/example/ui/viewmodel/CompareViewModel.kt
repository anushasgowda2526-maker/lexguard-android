package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DocumentRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.ContractComparisonResult
import com.example.domain.model.DocumentAnalysis
import com.example.domain.util.ContractComparisonEngine
import com.example.domain.util.DocumentTextExtractor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CompareUiState(
    val titleA: String = "Version 1",
    val textA: String = "",
    val titleB: String = "Version 2",
    val textB: String = "",
    val isExtractingA: Boolean = false,
    val isExtractingB: Boolean = false,
    val result: ContractComparisonResult? = null,
    val errorMessage: String? = null
)

class CompareViewModel(
    documentRepository: DocumentRepository,
    private val documentExtractor: DocumentTextExtractor,
    userId: Long
) : ViewModel() {

    val savedDocuments: StateFlow<List<DocumentAnalysis>> = documentRepository.observeValidLegalDocuments(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _uiState = MutableStateFlow(CompareUiState())
    val uiState: StateFlow<CompareUiState> = _uiState.asStateFlow()

    fun selectDocumentForA(doc: DocumentAnalysis) {
        val txt = if (doc.piiMaskingEnabled) doc.maskedText else doc.originalText
        _uiState.update { it.copy(titleA = doc.fileName, textA = txt, errorMessage = null, result = null) }
    }

    fun selectDocumentForB(doc: DocumentAnalysis) {
        val txt = if (doc.piiMaskingEnabled) doc.maskedText else doc.originalText
        _uiState.update { it.copy(titleB = doc.fileName, textB = txt, errorMessage = null, result = null) }
    }

    fun onTextAChanged(text: String) {
        _uiState.update { it.copy(textA = text, errorMessage = null) }
    }

    fun onTextBChanged(text: String) {
        _uiState.update { it.copy(textB = text, errorMessage = null) }
    }

    fun pickFileForVersion(context: Context, uri: Uri, isVersionA: Boolean) {
        viewModelScope.launch {
            _uiState.update {
                if (isVersionA) it.copy(isExtractingA = true, errorMessage = null)
                else it.copy(isExtractingB = true, errorMessage = null)
            }
            val outcome = documentExtractor.extractFromUri(context, uri, AppLanguage.EN)
            if (outcome.isUsableText) {
                _uiState.update {
                    if (isVersionA) {
                        it.copy(titleA = outcome.fileName, textA = outcome.extractedText, isExtractingA = false, result = null)
                    } else {
                        it.copy(titleB = outcome.fileName, textB = outcome.extractedText, isExtractingB = false, result = null)
                    }
                }
            } else {
                _uiState.update {
                    it.copy(
                        isExtractingA = false,
                        isExtractingB = false,
                        errorMessage = outcome.errorMessage ?: "Could not extract text from selected file."
                    )
                }
            }
        }
    }

    fun runComparison() {
        val s = _uiState.value
        if (s.textA.trim().length < 20 || s.textB.trim().length < 20) {
            _uiState.update {
                it.copy(errorMessage = "Please provide or select readable contract text for both Version A and Version B.")
            }
            return
        }
        val comparison = ContractComparisonEngine.compare(
            titleA = s.titleA,
            textA = s.textA,
            titleB = s.titleB,
            textB = s.textB
        )
        _uiState.update { it.copy(result = comparison, errorMessage = null) }
    }
}
