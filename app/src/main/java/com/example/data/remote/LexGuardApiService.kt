package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class HealthResponseDto(
    @Json(name = "status") val status: String,
    @Json(name = "service") val service: String? = null,
    @Json(name = "version") val version: String? = null
)

@JsonClass(generateAdapter = true)
data class AuthLoginRequestDto(
    @Json(name = "email") val email: String,
    @Json(name = "password") val password: String
)

@JsonClass(generateAdapter = true)
data class AuthRegisterRequestDto(
    @Json(name = "full_name") val fullName: String,
    @Json(name = "organization") val organization: String,
    @Json(name = "email") val email: String,
    @Json(name = "password") val password: String
)

@JsonClass(generateAdapter = true)
data class AuthTokenResponseDto(
    @Json(name = "access_token") val accessToken: String,
    @Json(name = "token_type") val tokenType: String = "bearer",
    @Json(name = "user_id") val userId: String
)

@JsonClass(generateAdapter = true)
data class AnalyzeDocumentRequestDto(
    @Json(name = "file_name") val fileName: String,
    @Json(name = "masked_text") val maskedText: String,
    @Json(name = "language") val language: String
)

@JsonClass(generateAdapter = true)
data class RemoteRiskClauseDto(
    @Json(name = "clause_title") val clauseTitle: String,
    @Json(name = "clause_excerpt") val clauseExcerpt: String,
    @Json(name = "risk_level") val riskLevel: String,
    @Json(name = "category") val category: String,
    @Json(name = "explanation") val explanation: String,
    @Json(name = "recommendation") val recommendation: String,
    @Json(name = "start_offset") val startOffset: Int = 0,
    @Json(name = "end_offset") val endOffset: Int = 0
)

@JsonClass(generateAdapter = true)
data class RemoteContradictionDto(
    @Json(name = "clause_a") val clauseA: String,
    @Json(name = "clause_b") val clauseB: String,
    @Json(name = "description") val description: String,
    @Json(name = "severity") val severity: String
)

@JsonClass(generateAdapter = true)
data class AnalyzeDocumentResponseDto(
    @Json(name = "overall_risk_level") val overallRiskLevel: String,
    @Json(name = "risk_score") val riskScore: Int,
    @Json(name = "summary") val summary: String,
    @Json(name = "clauses") val clauses: List<RemoteRiskClauseDto> = emptyList(),
    @Json(name = "contradictions") val contradictions: List<RemoteContradictionDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DocumentQaRequestDto(
    @Json(name = "masked_text") val maskedText: String,
    @Json(name = "summary") val summary: String,
    @Json(name = "question") val question: String,
    @Json(name = "language") val language: String
)

@JsonClass(generateAdapter = true)
data class DocumentQaResponseDto(
    @Json(name = "answer") val answer: String
)

@JsonClass(generateAdapter = true)
data class OcrExtractResponseDto(
    @Json(name = "text") val text: String,
    @Json(name = "confidence") val confidence: Float? = null,
    @Json(name = "language") val language: String = "en",
    @Json(name = "engine") val engine: String = "fastapi-ocr"
)

/**
 * Retrofit contract prepared for integration with a secure Python FastAPI backend.
 */
interface LexGuardApiService {
    @GET("health")
    suspend fun checkHealth(): HealthResponseDto

    @POST("api/v1/auth/login")
    suspend fun login(@Body request: AuthLoginRequestDto): AuthTokenResponseDto

    @POST("api/v1/auth/register")
    suspend fun register(@Body request: AuthRegisterRequestDto): AuthTokenResponseDto

    @POST("api/v1/documents/analyze")
    suspend fun analyzeDocument(@Body request: AnalyzeDocumentRequestDto): AnalyzeDocumentResponseDto

    @POST("api/v1/documents/{documentId}/qa")
    suspend fun askDocumentQuestion(
        @Path("documentId") documentId: String,
        @Body request: DocumentQaRequestDto
    ): DocumentQaResponseDto

    @Multipart
    @POST("api/v1/ocr/extract")
    suspend fun extractOcrFromImage(
        @Part image: MultipartBody.Part,
        @Part("language") language: RequestBody
    ): OcrExtractResponseDto
}

object FastApiClientProvider {
    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    fun create(baseUrl: String): LexGuardApiService {
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(LexGuardApiService::class.java)
    }
}
