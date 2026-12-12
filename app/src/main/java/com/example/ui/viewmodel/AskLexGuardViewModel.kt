package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DocumentRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.DocumentAnalysis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AskLexGuardViewModel(
    private val documentRepository: DocumentRepository,
    userId: Long,
    initialDocumentId: Long? = null
) : ViewModel() {

    val documents: StateFlow<List<DocumentAnalysis>> = documentRepository.observeValidLegalDocuments(userId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private val _selectedDocumentId = MutableStateFlow(initialDocumentId)
    val selectedDocumentId: StateFlow<Long?> = _selectedDocumentId.asStateFlow()

    val selectedDocument: StateFlow<DocumentAnalysis?> = combine(
        documents,
        _selectedDocumentId
    ) { docs, explicitId ->
        if (docs.isEmpty()) {
            null
        } else {
            docs.firstOrNull { it.id == explicitId } ?: docs.first()
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = null
    )

    private val _draft = MutableStateFlow("")
    val draft: StateFlow<String> = _draft.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun selectDocument(documentId: Long) {
        _selectedDocumentId.value = documentId
        _feedbackMessage.value = null
    }

    fun onDraftChanged(text: String) {
        _draft.value = text
    }

    fun sendQuestion(language: AppLanguage, overrideQuestion: String? = null) {
        val doc = selectedDocument.value ?: return
        val question = (overrideQuestion ?: _draft.value).trim()
        if (question.isEmpty() || _isSending.value) return

        viewModelScope.launch {
            _isSending.value = true
            _feedbackMessage.value = null
            if (overrideQuestion == null) {
                _draft.value = ""
            }
            documentRepository.askQuestion(doc.id, question, language)
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Unable to answer question."
                }
            _isSending.value = false
        }
    }

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }
}
