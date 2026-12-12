package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionPreferences
import com.example.data.repository.DocumentRepository
import com.example.domain.i18n.LocalizedStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.RiskClause
import com.example.domain.model.UiState
import com.example.domain.util.MultilingualReportTranslator
import com.example.domain.util.PdfReportGenerator
import com.example.domain.util.TranslatedAnalysisReport
import com.example.domain.util.VerifiedPdfReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    val isVerifyingPdf: Boolean = false,
    val verifiedPdf: VerifiedPdfReport? = null,
    val pendingDownloadFileName: String? = null,
    val pdfVerificationError: String? = null,
    val feedbackMessage: String? = null,
    val shareUri: Uri? = null
)

class DocumentDetailViewModel(
    private val documentRepository: DocumentRepository,
    private val documentId: Long,
    private val preferences: SessionPreferences? = null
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

    private val _selectedReportLanguage = MutableStateFlow<AppLanguage?>(null)

    val reportLanguage: StateFlow<AppLanguage> = combine(
        documentState,
        _selectedReportLanguage
    ) { state, overrideLang ->
        overrideLang ?: (state as? UiState.Success)?.data?.language ?: AppLanguage.EN
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AppLanguage.EN
    )

    val translatedReport: StateFlow<TranslatedAnalysisReport?> = combine(
        documentState,
        reportLanguage
    ) { state, lang ->
        val doc = (state as? UiState.Success)?.data ?: return@combine null
        MultilingualReportTranslator.translate(doc, lang)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null
    )

    private val _actionState = MutableStateFlow(DetailActionState())
    val actionState: StateFlow<DetailActionState> = _actionState.asStateFlow()

    fun selectReportLanguage(language: AppLanguage) {
        if (_selectedReportLanguage.value == language) return
        _selectedReportLanguage.value = language
        _actionState.update {
            it.copy(
                verifiedPdf = null,
                pendingDownloadFileName = null,
                pdfVerificationError = null
            )
        }
    }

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

    /**
     * Generates the A4 PDF in the currently selected report language and verifies its bytes,
     * pages, A4 geometry, and content completeness before opening the download picker.
     */
    fun requestVerifiedPdfDownload(context: Context) {
        val current = (documentState.value as? UiState.Success)?.data ?: return
        val activeLanguage = reportLanguage.value
        if (_actionState.value.isExportingPdf) return

        viewModelScope.launch {
            _actionState.update {
                it.copy(
                    isExportingPdf = true,
                    isVerifyingPdf = true,
                    pdfVerificationError = null,
                    pendingDownloadFileName = null
                )
            }
            val includeRec = preferences?.exportIncludeRecommendations?.first() ?: true
            val includePii = preferences?.exportIncludePiiAudit?.first() ?: true

            PdfReportGenerator.generateAndVerifyReport(
                context = context,
                analysis = current,
                language = activeLanguage,
                includeRecommendations = includeRec,
                includePiiAudit = includePii
            ).onSuccess { verified ->
                _actionState.update {
                    it.copy(
                        isExportingPdf = false,
                        isVerifyingPdf = false,
                        verifiedPdf = verified,
                        pendingDownloadFileName = verified.fileName,
                        pdfVerificationError = null
                    )
                }
            }.onFailure { err ->
                val message = err.localizedMessage ?: "PDF verification failed before download."
                _actionState.update {
                    it.copy(
                        isExportingPdf = false,
                        isVerifyingPdf = false,
                        verifiedPdf = null,
                        pendingDownloadFileName = null,
                        pdfVerificationError = message,
                        feedbackMessage = message
                    )
                }
            }
        }
    }

    fun consumePendingDownload() {
        _actionState.update { it.copy(pendingDownloadFileName = null) }
    }

    fun exportPdfToUri(context: Context, destinationUri: Uri) {
        savePendingPdfToUri(context, destinationUri)
    }

    fun savePendingPdfToUri(context: Context, destinationUri: Uri) {
        val current = (documentState.value as? UiState.Success)?.data ?: return
        val activeLanguage = reportLanguage.value
        viewModelScope.launch {
            _actionState.update { it.copy(isExportingPdf = true) }
            val existingVerified = _actionState.value.verifiedPdf?.takeIf { it.language == activeLanguage }
            val verifiedResult = if (existingVerified != null) {
                Result.success(existingVerified)
            } else {
                val includeRec = preferences?.exportIncludeRecommendations?.first() ?: true
                val includePii = preferences?.exportIncludePiiAudit?.first() ?: true
                PdfReportGenerator.generateAndVerifyReport(
                    context = context,
                    analysis = current,
                    language = activeLanguage,
                    includeRecommendations = includeRec,
                    includePiiAudit = includePii
                )
            }

            verifiedResult.fold(
                onSuccess = { verified ->
                    PdfReportGenerator.writeVerifiedBytesToUri(context, verified, destinationUri)
                        .onSuccess {
                            _actionState.update {
                                it.copy(
                                    isExportingPdf = false,
                                    verifiedPdf = verified,
                                    feedbackMessage = LocalizedStrings.get(activeLanguage).pdfSavedSuccess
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
                },
                onFailure = { err ->
                    _actionState.update {
                        it.copy(
                            isExportingPdf = false,
                            pdfVerificationError = err.localizedMessage,
                            feedbackMessage = err.localizedMessage ?: "PDF verification failed."
                        )
                    }
                }
            )
        }
    }

    fun prepareSharePdf(context: Context) {
        val current = (documentState.value as? UiState.Success)?.data ?: return
        val activeLanguage = reportLanguage.value
        if (_actionState.value.isExportingPdf) return

        viewModelScope.launch {
            _actionState.update {
                it.copy(
                    isExportingPdf = true,
                    isVerifyingPdf = true,
                    pdfVerificationError = null
                )
            }
            val includeRec = preferences?.exportIncludeRecommendations?.first() ?: true
            val includePii = preferences?.exportIncludePiiAudit?.first() ?: true
            val verified = PdfReportGenerator.generateAndVerifyReport(
                context = context,
                analysis = current,
                language = activeLanguage,
                includeRecommendations = includeRec,
                includePiiAudit = includePii
            )
            verified.fold(
                onSuccess = { reportPdf ->
                    PdfReportGenerator.createShareableVerifiedUri(context, reportPdf)
                        .onSuccess { uri ->
                            _actionState.update {
                                it.copy(
                                    isExportingPdf = false,
                                    isVerifyingPdf = false,
                                    verifiedPdf = reportPdf,
                                    shareUri = uri
                                )
                            }
                        }
                        .onFailure { err ->
                            _actionState.update {
                                it.copy(
                                    isExportingPdf = false,
                                    isVerifyingPdf = false,
                                    feedbackMessage = err.localizedMessage ?: "Failed to prepare PDF share."
                                )
                            }
                        }
                },
                onFailure = { err ->
                    _actionState.update {
                        it.copy(
                            isExportingPdf = false,
                            isVerifyingPdf = false,
                            pdfVerificationError = err.localizedMessage,
                            feedbackMessage = err.localizedMessage ?: "PDF verification failed."
                        )
                    }
                }
            )
        }
    }

    fun consumeShareUri() {
        _actionState.update { it.copy(shareUri = null) }
    }

    fun consumeFeedback() {
        _actionState.update { it.copy(feedbackMessage = null) }
    }
}
