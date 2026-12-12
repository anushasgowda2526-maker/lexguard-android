package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.DocumentRepository
import com.example.domain.model.LegalObligation
import com.example.domain.model.ObligationType
import com.example.domain.util.DeadlineNotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DeadlinesViewModel(
    private val documentRepository: DocumentRepository,
    private val userId: Long
) : ViewModel() {

    val obligations: StateFlow<List<LegalObligation>> = documentRepository.observeObligations(userId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun toggleCompleted(obligation: LegalObligation) {
        viewModelScope.launch {
            documentRepository.toggleObligationComplete(obligation.id, userId, !obligation.isCompleted)
        }
    }

    fun updateReminderAndSchedule(context: Context, obligation: LegalObligation, daysBefore: Int) {
        viewModelScope.launch {
            documentRepository.updateObligationReminder(obligation.id, userId, true, daysBefore)
            val updated = obligation.copy(reminderEnabled = true, reminderDaysBefore = daysBefore)
            val status = DeadlineNotificationHelper.scheduleReminder(context, updated)
            _feedbackMessage.value = status
        }
    }

    fun addCustomObligation(
        context: Context,
        title: String,
        description: String,
        type: ObligationType,
        dueDateText: String,
        daysFromNow: Int,
        reminderDaysBefore: Int
    ) {
        viewModelScope.launch {
            val dueMillis = System.currentTimeMillis() + daysFromNow.coerceIn(1, 3650) * 86_400_000L
            documentRepository.addCustomObligation(
                userId = userId,
                documentId = null,
                documentName = "Personal Legal Tracker",
                type = type,
                title = title,
                description = description,
                dueDateText = dueDateText,
                dueTimestamp = dueMillis,
                reminderDaysBefore = reminderDaysBefore
            ).onSuccess { newId ->
                val created = LegalObligation(
                    id = newId,
                    userId = userId,
                    documentId = null,
                    documentName = "Personal Legal Tracker",
                    type = type,
                    title = title.trim(),
                    description = description.trim().ifBlank { title.trim() },
                    dueDateText = dueDateText.trim().ifBlank { "In $daysFromNow day(s)" },
                    dueTimestamp = dueMillis,
                    reminderEnabled = true,
                    reminderDaysBefore = reminderDaysBefore
                )
                val msg = DeadlineNotificationHelper.scheduleReminder(context, created)
                _feedbackMessage.value = "Reminder added. $msg"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Unable to add reminder."
            }
        }
    }

    fun deleteObligation(obligation: LegalObligation) {
        viewModelScope.launch {
            documentRepository.deleteObligation(obligation.id, userId)
        }
    }

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }
}
