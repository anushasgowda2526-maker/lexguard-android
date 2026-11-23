package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.lexGuardDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lexguard_session_prefs"
)

class SessionPreferences(private val context: Context) {

    private object Keys {
        val LOGGED_IN_USER_ID = longPreferencesKey("logged_in_user_id")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val MASK_PII_DEFAULT = booleanPreferencesKey("mask_pii_default")
        val FASTAPI_BASE_URL = stringPreferencesKey("fastapi_base_url")
    }

    val loggedInUserId: Flow<Long?> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.LOGGED_IN_USER_ID]?.takeIf { it > 0L }
    }

    val selectedLanguage: Flow<AppLanguage> = context.lexGuardDataStore.data.map { prefs ->
        AppLanguage.fromCode(prefs[Keys.LANGUAGE_CODE])
    }

    val maskPiiByDefault: Flow<Boolean> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.MASK_PII_DEFAULT] ?: true
    }

    val fastApiBaseUrl: Flow<String> = context.lexGuardDataStore.data.map { prefs ->
        prefs[Keys.FASTAPI_BASE_URL] ?: ""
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

    suspend fun setMaskPiiByDefault(enabled: Boolean) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.MASK_PII_DEFAULT] = enabled
        }
    }

    suspend fun setFastApiBaseUrl(url: String) {
        context.lexGuardDataStore.edit { prefs ->
            prefs[Keys.FASTAPI_BASE_URL] = url.trim()
        }
    }
}
