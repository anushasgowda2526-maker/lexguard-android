package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DocumentRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.RiskClause
import com.example.domain.model.UiState
import com.example.domain.util.PdfReportGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DetailActionState(
    val selectedClause: RiskClause? = null,
    val showUnmaskedText: Boolean = false,
    val questionDraft: String = "",
    val isAskingQuestion: Boolean = false,
    val isExportingPdf: Boolean = false,
    val feedbackMessage: String? = null,
    val shareUri: Uri? = null
)

class DocumentDetailViewModel(
    private val documentRepository: DocumentRepository,
    private val documentId: Long
) : ViewModel() {

    val documentState: StateFlow<UiState<DocumentAnalysis>> = documentRepository.observeDocument(documentId)
        .map { doc ->
            if (doc != null) UiState.Success(doc) else UiState.Error("Document not found.")
        }
        .catch { err ->
            emit(UiState.Error(err.localizedMessage ?: "Failed to load document."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _actionState = MutableStateFlow(DetailActionState())
    val actionState: StateFlow<DetailActionState> = _actionState.asStateFlow()

    fun selectClause(clause: RiskClause?) {
        _actionState.update { it.copy(selectedClause = clause) }
    }

    fun toggleShowUnmasked(show: Boolean) {
        _actionState.update { it.copy(showUnmaskedText = show) }
    }

    fun onQuestionDraftChanged(text: String) {
        _actionState.update { it.copy(questionDraft = text) }
    }

    fun askQuestion(language: AppLanguage, overrideQuestion: String? = null) {
        val question = (overrideQuestion ?: _actionState.value.questionDraft).trim()
        if (question.isEmpty() || _actionState.value.isAskingQuestion) return

        viewModelScope.launch {
            _actionState.update {
                it.copy(
                    isAskingQuestion = true,
                    questionDraft = if (overrideQuestion == null) "" else it.questionDraft,
                    feedbackMessage = null
                )
            }
            documentRepository.askQuestion(documentId, question, language)
                .onSuccess {
                    _actionState.update { it.copy(isAskingQuestion = false) }
                }
                .onFailure { err ->
                    _actionState.update {
                        it.copy(
                            isAskingQuestion = false,
                            feedbackMessage = err.localizedMessage ?: "Failed to answer question."
                        )
                    }
                }
        }
    }

    fun exportPdfToUri(context: Context, destinationUri: Uri) {
        val current = (documentState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _actionState.update { it.copy(isExportingPdf = true) }
            PdfReportGenerator.writeReportToUri(context, current, destinationUri)
                .onSuccess {
                    _actionState.update {
                        it.copy(
                            isExportingPdf = false,
                            feedbackMessage = "PDF risk report saved successfully."
                        )
                    }
                }
                .onFailure { err ->
                    _actionState.update {
                        it.copy(
                            isExportingPdf = false,
                            feedbackMessage = err.localizedMessage ?: "Failed to save PDF report."
                        )
                    }
                }
        }
    }

    fun prepareSharePdf(context: Context) {
        val current = (documentState.value as? UiState.Success)?.data ?: return
        viewModelScope.launch {
            _actionState.update { it.copy(isExportingPdf = true) }
            PdfReportGenerator.createShareableReportUri(context, current)
                .onSuccess { uri ->
                    _actionState.update { it.copy(isExportingPdf = false, shareUri = uri) }
                }
                .onFailure { err ->
                    _actionState.update {
                        it.copy(
                            isExportingPdf = false,
                            feedbackMessage = err.localizedMessage ?: "Failed to prepare PDF share."
                        )
                    }
                }
        }
    }

    fun consumeShareUri() {
        _actionState.update { it.copy(shareUri = null) }
    }

    fun consumeFeedback() {
        _actionState.update { it.copy(feedbackMessage = null) }
    }
}
