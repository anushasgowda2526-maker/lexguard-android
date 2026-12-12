package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionPreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.DocumentRepository
import com.example.data.repository.LegalAiRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.TextSizeOption
import com.example.domain.model.ThemeMode
import com.example.domain.util.BiometricAuthHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class StorageStats(
    val documentCount: Int = 0,
    val vaultKb: Long = 0L,
    val tempCacheKb: Long = 0L
)

data class SettingsUiState(
    val isUpdatingProfile: Boolean = false,
    val profileFeedbackMessage: String? = null,
    val isProfileUpdateError: Boolean = false,
    val settingsFeedbackMessage: String? = null,
    val isSettingsFeedbackError: Boolean = false,
    val storageStats: StorageStats = StorageStats(),
    val fastApiUrlInput: String = "",
    val isTestingConnection: Boolean = false,
    val developerStatusMessage: String? = null,
    val isConnectionSuccess: Boolean? = null
)

class SettingsViewModel(
    private val preferences: SessionPreferences,
    private val authRepository: AuthRepository,
    private val legalAiRepository: LegalAiRepository,
    private val documentRepository: DocumentRepository? = null
) : ViewModel() {

    val selectedLanguage: StateFlow<AppLanguage> = preferences.selectedLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppLanguage.EN)

    val defaultAnalysisLanguage: StateFlow<AppLanguage> = preferences.defaultAnalysisLanguage
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppLanguage.EN)

    val themeMode: StateFlow<ThemeMode> = preferences.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemeMode.SYSTEM)

    val textSizeOption: StateFlow<TextSizeOption> = preferences.textSizeOption
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), TextSizeOption.STANDARD)

    val maskPiiByDefault: StateFlow<Boolean> = preferences.maskPiiByDefault
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val storeOriginalText: StateFlow<Boolean> = preferences.storeOriginalText
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val documentRetentionDays: StateFlow<Int> = preferences.documentRetentionDays
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0)

    val exportIncludeRecommendations: StateFlow<Boolean> = preferences.exportIncludeRecommendations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val exportIncludePiiAudit: StateFlow<Boolean> = preferences.exportIncludePiiAudit
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val biometricLockEnabled: StateFlow<Boolean> = preferences.biometricLockEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val notifyHighRisk: StateFlow<Boolean> = preferences.notifyHighRisk
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val notifyAnalysisComplete: StateFlow<Boolean> = preferences.notifyAnalysisComplete
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val notifyWeeklyDigest: StateFlow<Boolean> = preferences.notifyWeeklyDigest
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val notifyExpiry: StateFlow<Boolean> = preferences.notifyExpiry
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val notifyRenewal: StateFlow<Boolean> = preferences.notifyRenewal
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val notifyPayment: StateFlow<Boolean> = preferences.notifyPayment
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val reminderDaysBefore: StateFlow<Int> = preferences.reminderDaysBefore
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 3)

    val isExternalAiConfigured: StateFlow<Boolean> = preferences.fastApiBaseUrl
        .map { url ->
            val trimmed = url.trim()
            trimmed.startsWith("http://") || trimmed.startsWith("https://")
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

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

    fun selectDefaultAnalysisLanguage(language: AppLanguage) {
        viewModelScope.launch { preferences.setDefaultAnalysisLanguage(language) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setTextSizeOption(option: TextSizeOption) {
        viewModelScope.launch { preferences.setTextSizeOption(option) }
    }

    fun setMaskPiiDefault(enabled: Boolean) {
        viewModelScope.launch { preferences.setMaskPiiByDefault(enabled) }
    }

    fun setStoreOriginalText(enabled: Boolean) {
        viewModelScope.launch { preferences.setStoreOriginalText(enabled) }
    }

    fun setDocumentRetentionDays(days: Int, userId: Long) {
        viewModelScope.launch {
            preferences.setDocumentRetentionDays(days)
            val pruned = if (days > 0) documentRepository?.applyRetentionPolicy(userId) ?: 0 else 0
            if (pruned > 0) {
                _uiState.update {
                    it.copy(
                        settingsFeedbackMessage = "Retention policy applied: removed $pruned expired document(s).",
                        isSettingsFeedbackError = false
                    )
                }
            }
        }
    }

    fun setExportIncludeRecommendations(enabled: Boolean) {
        viewModelScope.launch { preferences.setExportIncludeRecommendations(enabled) }
    }

    fun setExportIncludePiiAudit(enabled: Boolean) {
        viewModelScope.launch { preferences.setExportIncludePiiAudit(enabled) }
    }

    fun setBiometricLock(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !BiometricAuthHelper.isBiometricOrDeviceLockAvailable(context)) {
                _uiState.update {
                    it.copy(
                        settingsFeedbackMessage = "Please enable a device PIN, pattern, or biometric lock in Android Security Settings first.",
                        isSettingsFeedbackError = true
                    )
                }
                return@launch
            }
            preferences.setBiometricLockEnabled(enabled)
            _uiState.update {
                it.copy(
                    settingsFeedbackMessage = if (enabled) "Biometric app lock enabled." else "Biometric app lock disabled.",
                    isSettingsFeedbackError = false
                )
            }
        }
    }

    fun setNotifyHighRisk(enabled: Boolean) {
        viewModelScope.launch { preferences.setNotifyHighRisk(enabled) }
    }

    fun setNotifyAnalysisComplete(enabled: Boolean) {
        viewModelScope.launch { preferences.setNotifyAnalysisComplete(enabled) }
    }

    fun setNotifyWeeklyDigest(enabled: Boolean) {
        viewModelScope.launch { preferences.setNotifyWeeklyDigest(enabled) }
    }

    fun setNotifyExpiry(enabled: Boolean) {
        viewModelScope.launch { preferences.setNotifyExpiry(enabled) }
    }

    fun setNotifyRenewal(enabled: Boolean) {
        viewModelScope.launch { preferences.setNotifyRenewal(enabled) }
    }

    fun setNotifyPayment(enabled: Boolean) {
        viewModelScope.launch { preferences.setNotifyPayment(enabled) }
    }

    fun setReminderDaysBefore(days: Int) {
        viewModelScope.launch { preferences.setReminderDaysBefore(days) }
    }

    fun refreshStorageStats(context: Context, userId: Long) {
        viewModelScope.launch {
            val docs = documentRepository?.observeDocuments(userId)?.first() ?: emptyList()
            val textBytes = docs.sumOf { (it.originalText.length + it.maskedText.length + it.summary.length).toLong() * 2L }
            val cacheBytes = withContext(Dispatchers.IO) {
                dirSize(context.cacheDir)
            }
            _uiState.update {
                it.copy(
                    storageStats = StorageStats(
                        documentCount = docs.size,
                        vaultKb = (textBytes / 1024L).coerceAtLeast(if (docs.isNotEmpty()) 1L else 0L),
                        tempCacheKb = (cacheBytes / 1024L)
                    )
                )
            }
        }
    }

    fun clearTemporaryFiles(context: Context, userId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                File(context.cacheDir, "reports").deleteRecursively()
                File(context.cacheDir, "ocr_pages").deleteRecursively()
            }
            refreshStorageStats(context, userId)
            _uiState.update {
                it.copy(
                    settingsFeedbackMessage = "Temporary report and OCR cache files cleared.",
                    isSettingsFeedbackError = false
                )
            }
        }
    }

    fun clearAllUserDocuments(context: Context, userId: Long) {
        viewModelScope.launch {
            val count = documentRepository?.deleteAllDocuments(userId) ?: 0
            refreshStorageStats(context, userId)
            _uiState.update {
                it.copy(
                    settingsFeedbackMessage = "Deleted $count document analysis record(s) from your vault.",
                    isSettingsFeedbackError = false
                )
            }
        }
    }

    fun updateProfile(userId: Long, fullName: String, organization: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingProfile = true, profileFeedbackMessage = null, isProfileUpdateError = false) }
            authRepository.updateProfile(userId, fullName, organization)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isUpdatingProfile = false,
                            profileFeedbackMessage = "Profile updated successfully.",
                            isProfileUpdateError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isUpdatingProfile = false,
                            profileFeedbackMessage = err.localizedMessage ?: "Failed to update profile.",
                            isProfileUpdateError = true
                        )
                    }
                }
        }
    }

    fun changePassword(userId: Long, currentPassword: String, newPassword: String) {
        viewModelScope.launch {
            authRepository.changePassword(userId, currentPassword, newPassword)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            settingsFeedbackMessage = "Password changed successfully.",
                            isSettingsFeedbackError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            settingsFeedbackMessage = err.localizedMessage ?: "Failed to change password.",
                            isSettingsFeedbackError = true
                        )
                    }
                }
        }
    }

    fun deleteAccount(userId: Long, password: String) {
        viewModelScope.launch {
            authRepository.deleteAccount(userId, password)
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            settingsFeedbackMessage = err.localizedMessage ?: "Failed to delete account.",
                            isSettingsFeedbackError = true
                        )
                    }
                }
        }
    }

    fun showFeedback(message: String, isError: Boolean = false) {
        _uiState.update {
            it.copy(settingsFeedbackMessage = message, isSettingsFeedbackError = isError)
        }
    }

    fun consumeProfileFeedback() {
        _uiState.update { it.copy(profileFeedbackMessage = null, isProfileUpdateError = false) }
    }

    fun consumeSettingsFeedback() {
        _uiState.update { it.copy(settingsFeedbackMessage = null, isSettingsFeedbackError = false) }
    }

    // Separate developer/backend service actions
    fun onFastApiUrlChanged(url: String) {
        _uiState.update {
            it.copy(fastApiUrlInput = url, developerStatusMessage = null, isConnectionSuccess = null)
        }
    }

    fun saveFastApiUrl() {
        val url = _uiState.value.fastApiUrlInput.trim()
        viewModelScope.launch {
            preferences.setFastApiBaseUrl(url)
            _uiState.update {
                it.copy(
                    developerStatusMessage = if (url.isEmpty()) {
                        "External service URL cleared. Using on-device rule-based analysis."
                    } else {
                        "External service URL saved."
                    },
                    isConnectionSuccess = true
                )
            }
        }
    }

    fun testFastApiConnection() {
        val url = _uiState.value.fastApiUrlInput.trim()
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, developerStatusMessage = null) }
            legalAiRepository.pingFastApiHealth(url)
                .onSuccess { msg ->
                    preferences.setFastApiBaseUrl(url)
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            developerStatusMessage = msg,
                            isConnectionSuccess = true
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            developerStatusMessage = err.localizedMessage ?: "Unable to connect to external service.",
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

    private fun dirSize(file: File?): Long {
        if (file == null || !file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }
}
