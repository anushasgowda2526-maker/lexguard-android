package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UserEntity::class,
        DocumentAnalysisEntity::class,
        RiskClauseEntity::class,
        ContradictionEntity::class,
        QaMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class LexGuardDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun documentDao(): DocumentDao

    companion object {
        @Volatile
        private var INSTANCE: LexGuardDatabase? = null

        fun getInstance(context: Context): LexGuardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LexGuardDatabase::class.java,
                    "lexguard_database.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
