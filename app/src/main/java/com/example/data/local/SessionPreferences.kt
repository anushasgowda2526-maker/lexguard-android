package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import com.example.domain.model.TextSizeOption
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lexGuardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lexguard_session_prefs"
)

class SessionPreferences(private val context: Context) {

    private object Keys {
        val LOGGED_IN_USER_ID = longPreferencesKey("logged_in_user_id")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val DEFAULT_ANALYSIS_LANGUAGE_CODE = stringPreferencesKey("default_analysis_language_code")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TEXT_SIZE_OPTION = stringPreferencesKey("text_size_option")
        val MASK_PII_DEFAULT = booleanPreferencesKey("mask_pii_default")
        val STORE_ORIGINAL_TEXT = booleanPreferencesKey("store_original_text")
        val FASTAPI_BASE_URL = stringPreferencesKey("fastapi_base_url")
        val DOCUMENT_RETENTION_DAYS = intPreferencesKey("document_retention_days")
        val EXPORT_INCLUDE_RECOMMENDATIONS = booleanPreferencesKey("export_include_recommendations")
        val EXPORT_INCLUDE_PII_AUDIT = booleanPreferencesKey("export_include_pii_audit")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val NOTIFY_HIGH_RISK = booleanPreferencesKey("notify_high_risk")
        val NOTIFY_ANALYSIS_COMPLETE = booleanPreferencesKey("notify_analysis_complete")
        val NOTIFY_WEEKLY_DIGEST = booleanPreferencesKey("notify_weekly_digest")
        val NOTIFY_EXPIRY = booleanPreferencesKey("notify_expiry")
        val NOTIFY_RENEWAL = booleanPreferencesKey("notify_renewal")
        val NOTIFY_PAYMENT = booleanPreferencesKey("notify_payment")
        val REMINDER_DAYS_BEFORE = intPreferencesKey("reminder_days_before")
    }

    val loggedInUserId: Flow<Long?> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.LOGGED_IN_USER_ID]?.takeIf { it > 0L }
    }

    val selectedLanguage: Flow<AppLanguage> = context.lexGuardDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[Keys.LANGUAGE_CODE])
    }

    val defaultAnalysisLanguage: Flow<AppLanguage> = context.lexGuardDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[Keys.DEFAULT_ANALYSIS_LANGUAGE_CODE] ?: prefs[Keys.LANGUAGE_CODE])
    }

    val themeMode: Flow<ThemeMode> = context.lexGuardDataStore.data.map { prefs ->
        ThemeMode.fromName(prefs[Keys.THEME_MODE])
    }

    val textSizeOption: Flow<TextSizeOption> = context.lexGuardDataStore.data.map { prefs ->
        TextSizeOption.fromName(prefs[Keys.TEXT_SIZE_OPTION])
    }

    val maskPiiByDefault: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.MASK_PII_DEFAULT] ?: true
    }

    val storeOriginalText: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.STORE_ORIGINAL_TEXT] ?: true
    }

    val fastApiBaseUrl: Flow<String> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.FASTAPI_BASE_URL] ?: ""
    }

    val documentRetentionDays: Flow<Int> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.DOCUMENT_RETENTION_DAYS] ?: 0
    }

    val exportIncludeRecommendations: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.EXPORT_INCLUDE_RECOMMENDATIONS] ?: true
    }

    val exportIncludePiiAudit: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.EXPORT_INCLUDE_PII_AUDIT] ?: true
    }

    val biometricLockEnabled: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false
    }

    val notifyHighRisk: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.NOTIFY_HIGH_RISK] ?: true
    }

    val notifyAnalysisComplete: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.NOTIFY_ANALYSIS_COMPLETE] ?: true
    }

    val notifyWeeklyDigest: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.NOTIFY_WEEKLY_DIGEST] ?: false
    }

    val notifyExpiry: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.NOTIFY_EXPIRY] ?: true
    }

    val notifyRenewal: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.NOTIFY_RENEWAL] ?: true
    }

    val notifyPayment: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.NOTIFY_PAYMENT] ?: true
    }

    val reminderDaysBefore: Flow<Int> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.REMINDER_DAYS_BEFORE] ?: 3
    }

    suspend fun setLoggedInUserId(userId: Long?) {
        context.lexGuardDataStore.edit { prefs ->
            if (userId != null && userId > 0L) {
                prefs[Keys.LOGGED_IN_USER_ID] = userId
            } else {
                prefs.remove(Keys.LOGGED_IN_USER_ID)
            }
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_CODE] = language.code
        }
    }

    suspend fun setDefaultAnalysisLanguage(language: AppLanguage) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_ANALYSIS_LANGUAGE_CODE] = language.code
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setTextSizeOption(option: TextSizeOption) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.TEXT_SIZE_OPTION] = option.name
        }
    }

    suspend fun setMaskPiiByDefault(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.MASK_PII_DEFAULT] = enabled
        }
    }

    suspend fun setStoreOriginalText(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.STORE_ORIGINAL_TEXT] = enabled
        }
    }

    suspend fun setFastApiBaseUrl(url: String) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.FASTAPI_BASE_URL] = url.trim()
        }
    }

    suspend fun setDocumentRetentionDays(days: Int) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.DOCUMENT_RETENTION_DAYS] = days.coerceAtLeast(0)
        }
    }

    suspend fun setExportIncludeRecommendations(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.EXPORT_INCLUDE_RECOMMENDATIONS] = enabled
        }
    }

    suspend fun setExportIncludePiiAudit(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.EXPORT_INCLUDE_PII_AUDIT] = enabled
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setNotifyHighRisk(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_HIGH_RISK] = enabled
        }
    }

    suspend fun setNotifyAnalysisComplete(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_ANALYSIS_COMPLETE] = enabled
        }
    }

    suspend fun setNotifyWeeklyDigest(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_WEEKLY_DIGEST] = enabled
        }
    }

    suspend fun setNotifyExpiry(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_EXPIRY] = enabled
        }
    }

    suspend fun setNotifyRenewal(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_RENEWAL] = enabled
        }
    }

    suspend fun setNotifyPayment(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_PAYMENT] = enabled
        }
    }

    suspend fun setReminderDaysBefore(days: Int) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.REMINDER_DAYS_BEFORE] = days.coerceIn(1, 30)
        }
    }
}
