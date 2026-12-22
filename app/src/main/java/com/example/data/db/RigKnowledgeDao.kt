package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RigKnowledgeDao {

    @Query("SELECT * FROM rig_learning_rules ORDER BY isActive DESC, hitCount DESC, updatedAtMs DESC")
    fun observeAllRules(): Flow<List<RigLearningRuleEntity>>

    @Query("SELECT * FROM diagnostic_reports ORDER BY timestampMs DESC LIMIT 20")
    fun observeRecentReports(): Flow<List<DiagnosticReportEntity>>

    @Query(
        """
        SELECT * FROM rig_learning_rules
        WHERE isActive = 1 AND (category = 'ALL' OR UPPER(category) = UPPER(:category))
        ORDER BY hitCount DESC, updatedAtMs DESC
        LIMIT :limit
        """
    )
    suspend fun getActiveRulesForCategory(category: String, limit: Int = 10): List<RigLearningRuleEntity>

    @Query("SELECT * FROM rig_learning_rules WHERE ruleKey = :ruleKey LIMIT 1")
    suspend fun getRuleByKey(ruleKey: String): RigLearningRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: RigLearningRuleEntity): Long

    @Update
    suspend fun updateRule(rule: RigLearningRuleEntity)

    @Query("UPDATE rig_learning_rules SET isActive = :active, updatedAtMs = :nowMs WHERE id = :id")
    suspend fun setRuleActive(id: Long, active: Boolean, nowMs: Long = System.currentTimeMillis())

    @Query("DELETE FROM rig_learning_rules WHERE id = :id")
    suspend fun deleteRuleById(id: Long)

    @Query("SELECT COUNT(*) FROM rig_learning_rules")
    suspend fun getRuleCount(): Int

    @Query("SELECT COUNT(*) FROM rig_learning_rules WHERE isActive = 1")
    suspend fun getActiveRuleCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReport(report: DiagnosticReportEntity): Long

    @Query("SELECT COUNT(*) FROM diagnostic_reports")
    suspend fun getReportCount(): Int

    @Query(
        """
        DELETE FROM diagnostic_reports
        WHERE id NOT IN (SELECT id FROM diagnostic_reports ORDER BY timestampMs DESC LIMIT :keepLatest)
        """
    )
    suspend fun pruneOldReports(keepLatest: Int = 25)
}
