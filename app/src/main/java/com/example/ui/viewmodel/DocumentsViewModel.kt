package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionPreferences
import com.example.data.repository.DocumentRepository
import com.example.domain.i18n.LocalizedStrings
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.DocumentAnalysisStatus
import com.example.domain.model.RiskLevel
import com.example.domain.util.PdfReportGenerator
import com.example.domain.util.VerifiedPdfReport
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class DocumentsFilter {
    ALL,
    ANALYZED,
    UPLOADED,
    HIGH,
    MEDIUM,
    LOW
}

data class DocumentsActionState(
    val analyzingDocId: Long? = null,
    val exportingPdfDocId: Long? = null,
    val pendingDownloadFileName: String? = null,
    val pendingVerifiedPdf: VerifiedPdfReport? = null,
    val completedAnalysisDocId: Long? = null,
    val feedbackMessage: String? = null
)

class DocumentsViewModel(
    private val documentRepository: DocumentRepository,
    private val userId: Long,
    private val preferences: SessionPreferences? = null
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedFilter = MutableStateFlow(DocumentsFilter.ALL)
    val selectedFilter: StateFlow<DocumentsFilter> = _selectedFilter.asStateFlow()

    private val _actionState = MutableStateFlow(DocumentsActionState())
    val actionState: StateFlow<DocumentsActionState> = _actionState.asStateFlow()

    val filteredDocuments: StateFlow<List<DocumentAnalysis>> = combine(
        documentRepository.observeDocuments(userId),
        _searchQuery,
        _selectedFilter
    ) { docs, query, filter ->
        docs.filter { doc ->
            val matchesFilter = when (filter) {
                DocumentsFilter.ALL -> true
                DocumentsFilter.ANALYZED ->
                    doc.analysisStatus == DocumentAnalysisStatus.ANALYZED ||
                        doc.analysisStatus == DocumentAnalysisStatus.UNDETERMINED
                DocumentsFilter.UPLOADED ->
                    doc.analysisStatus == DocumentAnalysisStatus.UPLOADED
                DocumentsFilter.HIGH ->
                    doc.isEligibleForAnalytics && doc.overallRiskLevel == RiskLevel.HIGH
                DocumentsFilter.MEDIUM ->
                    doc.isEligibleForAnalytics && doc.overallRiskLevel == RiskLevel.MEDIUM
                DocumentsFilter.LOW ->
                    doc.isEligibleForAnalytics && doc.overallRiskLevel == RiskLevel.LOW
            }
            val matchesQuery = query.isBlank() ||
                doc.fileName.contains(query, ignoreCase = true) ||
                doc.summary.contains(query, ignoreCase = true) ||
                doc.documentType.contains(query, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    fun onSearchChanged(query: String) {
        _searchQuery.value = query
    }

    fun onFilterSelected(filter: DocumentsFilter) {
        _selectedFilter.value = filter
    }

    fun analyzeDocument(documentId: Long) {
        if (_actionState.value.analyzingDocId != null) return
        viewModelScope.launch {
            _actionState.update { it.copy(analyzingDocId = documentId, feedbackMessage = null) }
            documentRepository.analyzeStoredDocument(documentId, userId)
                .onSuccess { docId ->
                    _actionState.update {
                        it.copy(
                            analyzingDocId = null,
                            completedAnalysisDocId = docId,
                            feedbackMessage = "Document analysis completed."
                        )
                    }
                }
                .onFailure { err ->
                    _actionState.update {
                        it.copy(
                            analyzingDocId = null,
                            feedbackMessage = err.localizedMessage ?: "Unable to analyze this document."
                        )
                    }
                }
        }
    }

    fun deleteDocument(documentId: Long) {
        viewModelScope.launch {
            documentRepository.deleteDocument(documentId, userId)
                .onSuccess {
                    _actionState.update { it.copy(feedbackMessage = "Document removed.") }
                }
                .onFailure { err ->
                    _actionState.update {
                        it.copy(feedbackMessage = err.localizedMessage ?: "Failed to delete document.")
                    }
                }
        }
    }

    fun requestPdfDownload(context: Context, doc: DocumentAnalysis) {
        if (!doc.isEligibleForAnalytics || _actionState.value.exportingPdfDocId != null) return
        viewModelScope.launch {
            _actionState.update {
                it.copy(
                    exportingPdfDocId = doc.id,
                    pendingDownloadFileName = null,
                    pendingVerifiedPdf = null,
                    feedbackMessage = null
                )
            }
            val includeRec = preferences?.exportIncludeRecommendations?.first() ?: true
            val includePii = preferences?.exportIncludePiiAudit?.first() ?: true
            PdfReportGenerator.generateAndVerifyReport(
                context = context,
                analysis = doc,
                language = doc.language,
                includeRecommendations = includeRec,
                includePiiAudit = includePii
            ).onSuccess { verified ->
                _actionState.update {
                    it.copy(
                        exportingPdfDocId = null,
                        pendingVerifiedPdf = verified,
                        pendingDownloadFileName = verified.fileName
                    )
                }
            }.onFailure { err ->
                _actionState.update {
                    it.copy(
                        exportingPdfDocId = null,
                        feedbackMessage = err.localizedMessage ?: "Failed to generate PDF report."
                    )
                }
            }
        }
    }

    fun savePendingPdfToUri(context: Context, uri: Uri) {
        val verified = _actionState.value.pendingVerifiedPdf ?: return
        viewModelScope.launch {
            PdfReportGenerator.writeVerifiedBytesToUri(context, verified, uri)
                .onSuccess {
                    _actionState.update {
                        it.copy(
                            pendingVerifiedPdf = null,
                            feedbackMessage = LocalizedStrings.get(verified.language).pdfSavedSuccess
                        )
                    }
                }
                .onFailure { err ->
                    _actionState.update {
                        it.copy(
                            pendingVerifiedPdf = null,
                            feedbackMessage = err.localizedMessage ?: "Failed to save PDF report."
                        )
                    }
                }
        }
    }

    fun consumePendingDownload() {
        _actionState.update { it.copy(pendingDownloadFileName = null) }
    }

    fun consumeCompletedAnalysis() {
        _actionState.update { it.copy(completedAnalysisDocId = null) }
    }

    fun consumeFeedback() {
        _actionState.update { it.copy(feedbackMessage = null) }
    }
}
