package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DocumentRepository
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.SimilarClauseMatch
import com.example.domain.util.ClauseSimilarityEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

class ClauseSearchViewModel(
    documentRepository: DocumentRepository,
    userId: Long,
    initialQuery: String = ""
) : ViewModel() {

    private val _query = MutableStateFlow(initialQuery)
    val query: StateFlow<String> = _query

    val documents: StateFlow<List<DocumentAnalysis>> = documentRepository.observeAnalyzedDocuments(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val matches: StateFlow<List<SimilarClauseMatch>> = combine(
        _query,
        documents
    ) { q, docs ->
        if (q.trim().length < 3 || docs.isEmpty()) {
            emptyList()
        } else {
            ClauseSimilarityEngine.findSimilarClauses(q, docs)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    fun onQueryChanged(value: String) {
        _query.value = value
    }
}
