package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DocumentRepository
import com.example.domain.model.DashboardStats
import com.example.domain.model.DocumentAnalysis
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class DashboardViewModel(
    documentRepository: DocumentRepository,
    userId: Long
) : ViewModel() {

    val stats: StateFlow<DashboardStats> = documentRepository.observeDashboardStats(userId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DashboardStats()
        )

    val recentDocuments: StateFlow<List<DocumentAnalysis>> = documentRepository.observeDocuments(userId)
        .map { it.take(5) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )
}
