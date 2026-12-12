package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserEntity::class,
        DocumentAnalysisEntity::class,
        RiskClauseEntity::class,
        ContradictionEntity::class,
        QaMessageEntity::class,
        LegalObligationEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class LexGuardDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun documentDao(): DocumentDao
    abstract fun obligationDao(): ObligationDao

    companion object {
        @Volatile
        private var INSTANCE: LexGuardDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN photoPath TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `legal_obligations` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `userId` INTEGER NOT NULL,
                        `documentId` INTEGER,
                        `documentName` TEXT NOT NULL,
                        `obligationType` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `dueDateText` TEXT NOT NULL,
                        `dueTimestamp` INTEGER NOT NULL,
                        `reminderEnabled` INTEGER NOT NULL,
                        `reminderDaysBefore` INTEGER NOT NULL,
                        `isCompleted` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`documentId`) REFERENCES `document_analyses`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_obligations_userId` ON `legal_obligations` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_legal_obligations_documentId` ON `legal_obligations` (`documentId`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE document_analyses ADD COLUMN analysisStatus TEXT NOT NULL DEFAULT 'ANALYZED'")
                db.execSQL("ALTER TABLE document_analyses ADD COLUMN documentType TEXT NOT NULL DEFAULT 'Legal Agreement'")
                db.execSQL("ALTER TABLE document_analyses ADD COLUMN isValidLegalDocument INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE document_analyses ADD COLUMN errorMessage TEXT")
                db.execSQL("ALTER TABLE document_analyses ADD COLUMN storedFilePath TEXT")
                db.execSQL("ALTER TABLE risk_clauses ADD COLUMN pageNumber INTEGER")
                db.execSQL("ALTER TABLE risk_clauses ADD COLUMN sectionRef TEXT")
            }
        }

        fun getInstance(context: Context): LexGuardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LexGuardDatabase::class.java,
                    "lexguard_database.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
