package com.example.di

import android.content.Context
import com.example.data.local.LexGuardDatabase
import com.example.data.local.SessionPreferences
import com.example.data.repository.AuthRepository
import com.example.data.repository.DocumentRepository
import com.example.data.repository.LegalAiRepository
import com.example.data.repository.RoutingLegalAiRepository
import com.example.domain.util.DocumentTextExtractor
import com.example.domain.util.HybridOcrEngine
import com.example.domain.util.OcrEngine

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: LexGuardDatabase by lazy {
        LexGuardDatabase.getInstance(appContext)
    }

    val preferences: SessionPreferences by lazy {
        SessionPreferences(appContext)
    }

    val ocrEngine: OcrEngine by lazy {
        HybridOcrEngine(preferences)
    }

    val documentExtractor: DocumentTextExtractor by lazy {
        DocumentTextExtractor(ocrEngine)
    }

    val legalAiRepository: LegalAiRepository by lazy {
        RoutingLegalAiRepository(preferences)
    }

    val authRepository: AuthRepository by lazy {
        AuthRepository(
            userDao = database.userDao(),
            preferences = preferences
        )
    }

    val documentRepository: DocumentRepository by lazy {
        DocumentRepository(
            documentDao = database.documentDao(),
            obligationDao = database.obligationDao(),
            legalAiRepository = legalAiRepository,
            preferences = preferences,
            filesDir = appContext.filesDir
        )
    }
}
