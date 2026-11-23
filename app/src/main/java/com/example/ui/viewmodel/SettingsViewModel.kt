package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionPreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.LegalAiRepository
import com.example.domain.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val fastApiUrlInput: String = "",
    val isTestingConnection: Boolean = false,
    val statusMessage: String? = null,
    val isConnectionSuccess: Boolean? = null
)

class SettingsViewModel(
    private val preferences: SessionPreferences,
    private val authRepository: AuthRepository,
    private val legalAiRepository: LegalAiRepository
) : ViewModel() {

    val selectedLanguage: StateFlow<AppLanguage> = preferences.selectedLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppLanguage.EN)

    val maskPiiByDefault: StateFlow<Boolean> = preferences.maskPiiByDefault
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val savedUrl = preferences.fastApiBaseUrl.first()
            _uiState.update { it.copy(fastApiUrlInput = savedUrl) }
        }
    }

    fun selectLanguage(language: AppLanguage) {
        viewModelScope.launch { preferences.setLanguage(language) }
    }

    fun setMaskPiiDefault(enabled: Boolean) {
        viewModelScope.launch { preferences.setMaskPiiByDefault(enabled) }
    }

    fun onFastApiUrlChanged(url: String) {
        _uiState.update { it.copy(fastApiUrlInput = url, statusMessage = null, isConnectionSuccess = null) }
    }

    fun saveFastApiUrl() {
        val url = _uiState.value.fastApiUrlInput.trim()
        viewModelScope.launch {
            preferences.setFastApiBaseUrl(url)
            _uiState.update {
                it.copy(
                    statusMessage = if (url.isEmpty()) {
                        "Cleared FastAPI URL. Using local sample AI preview mode."
                    } else {
                        "Saved FastAPI URL: $url"
                    },
                    isConnectionSuccess = true
                )
            }
        }
    }

    fun testFastApiConnection() {
        val url = _uiState.value.fastApiUrlInput.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, statusMessage = null) }
            legalAiRepository.pingFastApiHealth(url)
                .onSuccess { msg ->
                    preferences.setFastApiBaseUrl(url)
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            statusMessage = msg,
                            isConnectionSuccess = true
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            statusMessage = err.localizedMessage ?: "Failed to reach FastAPI /health endpoint.",
                            isConnectionSuccess = false
                        )
                    }
                }
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }
}
