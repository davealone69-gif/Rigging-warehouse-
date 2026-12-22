package com.example.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "rig_learning_rules",
    indices = [Index(value = ["ruleKey"], unique = true)]
)
data class RigLearningRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ruleKey: String,
    val category: String,
    val issueType: String,
    val problemSummary: String,
    val correctionInstruction: String,
    val hitCount: Int = 1,
    val source: String = "AUTO_REPAIR",
    val isActive: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "diagnostic_reports")
data class DiagnosticReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
    val totalChecks: Int,
    val passedChecks: Int,
    val repairedChecks: Int,
    val failedChecks: Int,
    val targetModelTitle: String,
    val summaryText: String,
    val detailsJson: String
)
