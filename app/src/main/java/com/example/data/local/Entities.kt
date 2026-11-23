package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(
    tableName = "users",
    indices = [Index(value = ["email"], unique = true)]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fullName: String,
    val email: String,
    val organization: String,
    val passwordHash: String,
    val salt: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "document_analyses",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["userId"])]
)
data class DocumentAnalysisEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val userId: Long,
    val fileName: String,
    val fileType: String,
    val pageCount: Int,
    val originalText: String,
    val maskedText: String,
    val piiMaskingEnabled: Boolean,
    val aadhaarCount: Int,
    val panCount: Int,
    val phoneCount: Int,
    val emailCount: Int,
    val overallRiskLevel: String,
    val riskScore: Int,
    val summary: String,
    val languageCode: String,
    val isSampleAi: Boolean,
    val aiSourceLabel: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "risk_clauses",
    foreignKeys = [
        ForeignKey(
            entity = DocumentAnalysisEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["documentId"])]
)
data class RiskClauseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val clauseTitle: String,
    val clauseExcerpt: String,
    val riskLevel: String,
    val category: String,
    val explanation: String,
    val recommendation: String,
    val startOffset: Int,
    val endOffset: Int
)

@Entity(
    tableName = "contradictions",
    foreignKeys = [
        ForeignKey(
            entity = DocumentAnalysisEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["documentId"])]
)
data class ContradictionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val clauseA: String,
    val clauseB: String,
    val description: String,
    val severity: String
)

@Entity(
    tableName = "qa_messages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentAnalysisEntity::class,
            parentColumns = ["id"],
            childColumns = ["documentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["documentId"])]
)
data class QaMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val documentId: Long,
    val text: String,
    val isUserMessage: Boolean,
    val languageCode: String,
    val isSampleNotice: Boolean,
    val createdAt: Long = System.currentTimeMillis()
)

data class DocumentWithDetails(
    @Embedded val document: DocumentAnalysisEntity,
    @Relation(parentColumn = "id", entityColumn = "documentId")
    val clauses: List<RiskClauseEntity>,
    @Relation(parentColumn = "id", entityColumn = "documentId")
    val contradictions: List<ContradictionEntity>,
    @Relation(parentColumn = "id", entityColumn = "documentId")
    val qaMessages: List<QaMessageEntity>
)
