package com.example.domain.util

import android.graphics.Bitmap
import android.util.Log
import com.example.data.local.SessionPreferences
import com.example.data.remote.FastApiClientProvider
import com.example.domain.model.AppLanguage
import com.example.domain.model.OcrResult
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

interface OcrEngine {
    suspend fun recognizeText(bitmap: Bitmap, language: AppLanguage): Result<OcrResult>
}

interface MlKitOcrRunner {
    suspend fun recognize(bitmap: Bitmap, useDevanagari: Boolean): OcrResult
}

class DefaultMlKitOcrRunner : MlKitOcrRunner {
    override suspend fun recognize(bitmap: Bitmap, useDevanagari: Boolean): OcrResult {
        val recognizer = if (useDevanagari) {
            TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        } else {
            TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        }
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        return try {
            val visionText = awaitTask(recognizer.process(inputImage))
            val confidences = visionText.textBlocks
                .flatMap { it.lines }
                .flatMap { it.elements }
                .mapNotNull { el ->
                    val c = el.confidence
                    if (c in 0f..1f) c else null
                }
            val avgConfidence = if (confidences.isNotEmpty()) {
                confidences.average().toFloat()
            } else {
                estimateHeuristicQuality(visionText.text)
            }
            OcrResult(
                text = visionText.text.trim(),
                averageConfidence = avgConfidence,
                blockCount = visionText.textBlocks.size,
                engineName = if (useDevanagari) "ML Kit Devanagari OCR" else "ML Kit Latin OCR",
                warning = if (visionText.text.isNotBlank() && avgConfidence != null && avgConfidence < 0.65f) {
                    "Low OCR confidence (${(avgConfidence * 100).toInt()}%). Please verify the extracted text before analysis."
                } else null
            )
        } finally {
            recognizer.close()
        }
    }

    private suspend fun awaitTask(task: com.google.android.gms.tasks.Task<Text>): Text =
        suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }.addOnFailureListener { exc ->
                if (cont.isActive) cont.resumeWithException(exc)
            }
        }

    private fun estimateHeuristicQuality(text: String): Float? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        val readable = trimmed.count { it.isLetterOrDigit() || it.isWhitespace() || it in ".,;:-()/%₹$" }
        return (readable.toFloat() / trimmed.length.toFloat()).coerceIn(0f, 1f)
    }
}

class HybridOcrEngine(
    private val preferences: SessionPreferences,
    private val mlKitRunner: MlKitOcrRunner = DefaultMlKitOcrRunner()
) : OcrEngine {

    override suspend fun recognizeText(bitmap: Bitmap, language: AppLanguage): Result<OcrResult> =
        withContext(Dispatchers.Default) {
            val fastApiUrl = preferences.fastApiBaseUrl.first().trim()
            if (fastApiUrl.startsWith("http://") || fastApiUrl.startsWith("https://")) {
                return@withContext runBackendOcr(fastApiUrl, bitmap, language)
            }

            // On-device ML Kit OCR: supports English (Latin) and Hindi (Devanagari).
            // Kannada and Telugu scripts are NOT natively supported by on-device ML Kit Text Recognition.
            val useDevanagari = language == AppLanguage.HI
            val scriptNotice = when (language) {
                AppLanguage.KN, AppLanguage.TE ->
                    "On-device OCR supports English (Latin) and Hindi (Devanagari) only. ${language.englishName} script OCR requires connecting a FastAPI OCR backend; running Latin fallback."
                else -> null
            }

            try {
                val result = mlKitRunner.recognize(bitmap, useDevanagari = useDevanagari)
                val combinedWarning = listOfNotNull(scriptNotice, result.warning)
                    .joinToString(" ")
                    .ifBlank { null }
                Result.success(result.copy(warning = combinedWarning))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "On-device ML Kit OCR failed", e)
                Result.failure(IllegalStateException("OCR failed: ${e.localizedMessage ?: "Unable to recognize text"}"))
            }
        }

    private suspend fun runBackendOcr(
        baseUrl: String,
        bitmap: Bitmap,
        language: AppLanguage
    ): Result<OcrResult> = withContext(Dispatchers.IO) {
        try {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            val bytes = stream.toByteArray()
            val body = bytes.toRequestBody("image/png".toMediaType())
            val part = MultipartBody.Part.createFormData("image", "page.png", body)
            val langBody = language.code.toRequestBody("text/plain".toMediaType())

            val response = FastApiClientProvider.create(baseUrl).extractOcrFromImage(part, langBody)
            val conf = response.confidence
            val warn = if (conf != null && conf < 0.65f) {
                "Low backend OCR confidence (${(conf * 100).toInt()}%). Please verify the extracted text."
            } else null

            Result.success(
                OcrResult(
                    text = response.text.trim(),
                    averageConfidence = response.confidence,
                    blockCount = if (response.text.isBlank()) 0 else response.text.lines().size,
                    engineName = response.engine,
                    warning = warn
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "FastAPI backend OCR failed", e)
            Result.failure(IllegalStateException("Backend OCR failed: ${e.localizedMessage ?: "Network error"}"))
        }
    }

    private companion object {
        const val TAG = "HybridOcrEngine"
    }
}
