package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        RigLearningRuleEntity::class,
        DiagnosticReportEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RigDiagnosticsDatabase : RoomDatabase() {

    abstract fun knowledgeDao(): RigKnowledgeDao

    companion object {
        @Volatile
        private var INSTANCE: RigDiagnosticsDatabase? = null

        fun getInstance(context: Context): RigDiagnosticsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RigDiagnosticsDatabase::class.java,
                    "rigforge_ai_knowledge.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
