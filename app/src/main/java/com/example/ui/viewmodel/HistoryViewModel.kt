package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DocumentRepository
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.RiskLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HistoryViewModel(
    private val documentRepository: DocumentRepository,
    private val userId: Long
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery

    private val _selectedRiskFilter = MutableStateFlow<RiskLevel?>(null)
    val selectedRiskFilter: StateFlow<RiskLevel?> = _selectedRiskFilter

    val filteredDocuments: StateFlow<List<DocumentAnalysis>> = combine(
        documentRepository.observeDocuments(userId),
        _searchQuery,
        _selectedRiskFilter
    ) { docs, query, filter ->
        docs.filter { doc ->
            val matchesFilter = filter == null || doc.overallRiskLevel == filter
            val matchesQuery = query.isBlank() ||
                doc.fileName.contains(query, ignoreCase = true) ||
                doc.summary.contains(query, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = emptyList()
    )

    fun onSearchChanged(query: String) {
        _searchQuery.value = query
    }

    fun onRiskFilterSelected(level: RiskLevel?) {
        _selectedRiskFilter.value = level
    }

    fun deleteDocument(documentId: Long) {
        viewModelScope.launch {
            documentRepository.deleteDocument(documentId, userId)
        }
    }
}
