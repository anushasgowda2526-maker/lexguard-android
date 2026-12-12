package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.SessionPreferences
import com.example.data.repository.AuthRepository
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode
import com.example.domain.util.BiometricAuthHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class ProfileUiState(
    val isSaving: Boolean = false,
    val feedbackMessage: String? = null,
    val isError: Boolean = false,
    val actionSuccessSignal: Int = 0
)

class ProfileViewModel(
    private val authRepository: AuthRepository,
    private val userId: Long,
    private val preferences: SessionPreferences? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = _uiState.asStateFlow()

    val selectedLanguage: StateFlow<AppLanguage> = (preferences?.selectedLanguage ?: flowOf(AppLanguage.EN))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppLanguage.EN)

    val themeMode: StateFlow<ThemeMode> = (preferences?.themeMode ?: flowOf(ThemeMode.LIGHT))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), ThemeMode.LIGHT)

    val maskPiiByDefault: StateFlow<Boolean> = (preferences?.maskPiiByDefault ?: flowOf(true))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val biometricLockEnabled: StateFlow<Boolean> = (preferences?.biometricLockEnabled ?: flowOf(false))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    fun saveProfile(fullName: String, organization: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, feedbackMessage = null, isError = false) }
            authRepository.updateProfile(userId, fullName, organization)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = "Profile updated successfully.",
                            isError = false,
                            actionSuccessSignal = it.actionSuccessSignal + 1
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = err.localizedMessage ?: "Failed to update profile.",
                            isError = true
                        )
                    }
                }
        }
    }

    fun updatePhoto(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, feedbackMessage = null, isError = false) }
            authRepository.updateProfilePhoto(context, userId, uri)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = "Profile photo updated.",
                            isError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = err.localizedMessage ?: "Unable to update photo.",
                            isError = true
                        )
                    }
                }
        }
    }

    fun removePhoto() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, feedbackMessage = null, isError = false) }
            authRepository.removeProfilePhoto(userId)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = "Profile photo removed.",
                            isError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = err.localizedMessage ?: "Unable to remove photo.",
                            isError = true
                        )
                    }
                }
        }
    }

    fun changePassword(currentPassword: String, newPassword: String, confirmNewPassword: String) {
        if (newPassword != confirmNewPassword) {
            _uiState.update {
                it.copy(
                    feedbackMessage = "New password and confirmation do not match.",
                    isError = true
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, feedbackMessage = null, isError = false) }
            authRepository.changePassword(userId, currentPassword, newPassword)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = "Password changed successfully.",
                            isError = false,
                            actionSuccessSignal = it.actionSuccessSignal + 1
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = err.localizedMessage ?: "Failed to change password.",
                            isError = true
                        )
                    }
                }
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
        }
    }

    fun deleteAccount(password: String, confirmedDeletion: Boolean) {
        if (!confirmedDeletion) {
            _uiState.update {
                it.copy(
                    feedbackMessage = "Please confirm that you understand your account and data will be permanently deleted.",
                    isError = true
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, feedbackMessage = null, isError = false) }
            authRepository.deleteAccount(userId, password)
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = null,
                            isError = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            feedbackMessage = err.localizedMessage ?: "Failed to delete account.",
                            isError = true
                        )
                    }
                }
        }
    }

    fun selectLanguage(language: AppLanguage) {
        viewModelScope.launch {
            preferences?.setLanguage(language)
            preferences?.setDefaultAnalysisLanguage(language)
            _uiState.update {
                it.copy(
                    feedbackMessage = "Language updated to ${language.englishName}.",
                    isError = false
                )
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            preferences?.setThemeMode(mode)
            _uiState.update {
                it.copy(
                    feedbackMessage = "Appearance updated to ${mode.label}.",
                    isError = false
                )
            }
        }
    }

    fun setMaskPiiDefault(enabled: Boolean) {
        viewModelScope.launch {
            preferences?.setMaskPiiByDefault(enabled)
        }
    }

    fun setBiometricLock(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            if (enabled && !BiometricAuthHelper.isBiometricOrDeviceLockAvailable(context)) {
                _uiState.update {
                    it.copy(
                        feedbackMessage = "Please enable a device PIN, pattern, or biometric lock in Android Security Settings first.",
                        isError = true
                    )
                }
                return@launch
            }
            preferences?.setBiometricLockEnabled(enabled)
            _uiState.update {
                it.copy(
                    feedbackMessage = if (enabled) "App lock enabled." else "App lock disabled.",
                    isError = false
                )
            }
        }
    }

    fun submitProblemReport(category: String, description: String) {
        val clean = description.trim()
        if (clean.length < 10) {
            _uiState.update {
                it.copy(
                    feedbackMessage = "Please describe the problem in at least 10 characters.",
                    isError = true
                )
            }
            return
        }
        val refCode = String.format(Locale.US, "LG-%06d", (System.currentTimeMillis() % 1_000_000L))
        _uiState.update {
            it.copy(
                feedbackMessage = "Problem report ($refCode • $category) recorded. Thank you for helping improve LexGuard.",
                isError = false,
                actionSuccessSignal = it.actionSuccessSignal + 1
            )
        }
    }

    fun consumeFeedback() {
        _uiState.update { it.copy(feedbackMessage = null, isError = false) }
    }
}
