package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: UserEntity): Long

    @Query("SELECT * FROM users WHERE LOWER(email) = LOWER(:email) LIMIT 1")
    suspend fun findByEmail(email: String): UserEntity?

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    fun observeUserById(userId: Long): Flow<UserEntity?>

    @Query("SELECT * FROM users WHERE id = :userId LIMIT 1")
    suspend fun getUserById(userId: Long): UserEntity?
}

@Dao
interface DocumentDao {
    @Transaction
    @Query("SELECT * FROM document_analyses WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeDocumentsForUser(userId: Long): Flow<List<DocumentWithDetails>>

    @Transaction
    @Query("SELECT * FROM document_analyses WHERE id = :documentId LIMIT 1")
    fun observeDocumentById(documentId: Long): Flow<DocumentWithDetails?>

    @Transaction
    @Query("SELECT * FROM document_analyses WHERE id = :documentId LIMIT 1")
    suspend fun getDocumentById(documentId: Long): DocumentWithDetails?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(doc: DocumentAnalysisEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClauses(clauses: List<RiskClauseEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContradictions(contradictions: List<ContradictionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQaMessage(message: QaMessageEntity): Long

    @Transaction
    suspend fun insertFullAnalysis(
        document: DocumentAnalysisEntity,
        clauses: List<RiskClauseEntity>,
        contradictions: List<ContradictionEntity>
    ): Long {
        val docId = insertDocument(document)
        if (clauses.isNotEmpty()) {
            insertClauses(clauses.map { it.copy(documentId = docId) })
        }
        if (contradictions.isNotEmpty()) {
            insertContradictions(contradictions.map { it.copy(documentId = docId) })
        }
        return docId
    }

    @Query("DELETE FROM document_analyses WHERE id = :documentId AND userId = :userId")
    suspend fun deleteDocument(documentId: Long, userId: Long)
}
