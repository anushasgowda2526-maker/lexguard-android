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

    @Query("UPDATE users SET fullName = :fullName, organization = :organization WHERE id = :userId")
    suspend fun updateProfile(userId: Long, fullName: String, organization: String)

    @Query("UPDATE users SET photoPath = :photoPath WHERE id = :userId")
    suspend fun updatePhotoPath(userId: Long, photoPath: String?)

    @Query("UPDATE users SET passwordHash = :passwordHash, salt = :salt WHERE id = :userId")
    suspend fun updatePassword(userId: Long, passwordHash: String, salt: String)

    @Query("DELETE FROM users WHERE id = :userId")
    suspend fun deleteUserById(userId: Long)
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

    @Query("DELETE FROM risk_clauses WHERE documentId = :documentId")
    suspend fun deleteClausesForDocument(documentId: Long)

    @Query("DELETE FROM contradictions WHERE documentId = :documentId")
    suspend fun deleteContradictionsForDocument(documentId: Long)

    @Transaction
    suspend fun replaceAnalysisForDocument(
        document: DocumentAnalysisEntity,
        clauses: List<RiskClauseEntity>,
        contradictions: List<ContradictionEntity>
    ): Long {
        val docId = insertDocument(document)
        deleteClausesForDocument(docId)
        deleteContradictionsForDocument(docId)
        if (clauses.isNotEmpty()) {
            insertClauses(clauses.map { it.copy(documentId = docId) })
        }
        if (contradictions.isNotEmpty()) {
            insertContradictions(contradictions.map { it.copy(documentId = docId) })
        }
        return docId
    }

    @Query("SELECT storedFilePath FROM document_analyses WHERE userId = :userId AND storedFilePath IS NOT NULL")
    suspend fun getStoredFilePathsForUser(userId: Long): List<String>

    @Query("SELECT storedFilePath FROM document_analyses WHERE id = :documentId AND userId = :userId LIMIT 1")
    suspend fun getStoredFilePath(documentId: Long, userId: Long): String?

    @Query("DELETE FROM document_analyses WHERE id = :documentId AND userId = :userId")
    suspend fun deleteDocument(documentId: Long, userId: Long)

    @Query("DELETE FROM document_analyses WHERE userId = :userId AND createdAt < :cutoffTimestamp")
    suspend fun deleteDocumentsOlderThan(userId: Long, cutoffTimestamp: Long): Int

    @Query("DELETE FROM document_analyses WHERE userId = :userId")
    suspend fun deleteAllDocumentsForUser(userId: Long): Int
}

@Dao
interface ObligationDao {
    @Query("SELECT * FROM legal_obligations WHERE userId = :userId ORDER BY isCompleted ASC, dueTimestamp ASC")
    fun observeObligationsForUser(userId: Long): Flow<List<LegalObligationEntity>>

    @Query("SELECT * FROM legal_obligations WHERE documentId = :documentId ORDER BY dueTimestamp ASC")
    fun observeObligationsForDocument(documentId: Long): Flow<List<LegalObligationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertObligation(obligation: LegalObligationEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertObligations(obligations: List<LegalObligationEntity>)

    @Query("UPDATE legal_obligations SET isCompleted = :completed WHERE id = :id AND userId = :userId")
    suspend fun setCompleted(id: Long, userId: Long, completed: Boolean)

    @Query("UPDATE legal_obligations SET reminderEnabled = :enabled, reminderDaysBefore = :daysBefore WHERE id = :id AND userId = :userId")
    suspend fun updateReminder(id: Long, userId: Long, enabled: Boolean, daysBefore: Int)

    @Query("DELETE FROM legal_obligations WHERE id = :id AND userId = :userId")
    suspend fun deleteObligation(id: Long, userId: Long)
}
