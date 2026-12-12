package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DocumentRepository
import com.example.domain.model.IntelligenceSummary
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class IntelligenceViewModel(
    documentRepository: DocumentRepository,
    userId: Long
) : ViewModel() {

    val summary: StateFlow<IntelligenceSummary> = documentRepository.observeIntelligenceSummary(userId)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = IntelligenceSummary(
                totalDocuments = 0,
                averageRiskScore = 0,
                frequentRiskCategories = emptyList(),
                missingClauseStats = emptyList(),
                documentTypeStats = emptyList(),
                riskTrend = emptyList(),
                upcomingObligationsCount = 0
            )
        )
}
