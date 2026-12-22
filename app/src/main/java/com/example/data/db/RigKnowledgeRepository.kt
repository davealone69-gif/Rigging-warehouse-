package com.example.data.db

import com.example.model.RigCategory
import kotlinx.coroutines.flow.Flow

class RigKnowledgeRepository(private val dao: RigKnowledgeDao) {

    val allRules: Flow<List<RigLearningRuleEntity>> = dao.observeAllRules()
    val recentReports: Flow<List<DiagnosticReportEntity>> = dao.observeRecentReports()

    suspend fun ensureBaselineRules() {
        val now = System.currentTimeMillis()
        val baselines = listOf(
            RigLearningRuleEntity(
                ruleKey = "ALL::CYCLE_HIERARCHY",
                category = "ALL",
                issueType = "CYCLE_HIERARCHY",
                problemSummary = "Circular or orphaned parent joint references break FK evaluation",
                correctionInstruction = "Guarantee a single root joint with parentId = null and strictly acyclic parent-child chains ordered root-first.",
                hitCount = 1,
                source = "BUILT_IN",
                updatedAtMs = now
            ),
            RigLearningRuleEntity(
                ruleKey = "ALL::GROUNDING",
                category = "ALL",
                issueType = "FLOATING_GROUND",
                problemSummary = "Lowest feet/boot geometry drifts above or below ground plane Y = 0",
                correctionInstruction = "Set standing pelvis restOffset near y=0.95 and symmetric leg offsets so feet/boots touch Y = 0 cleanly with zero floating gap.",
                hitCount = 1,
                source = "BUILT_IN",
                updatedAtMs = now
            ),
            RigLearningRuleEntity(
                ruleKey = "ALL::MIRROR_SYMMETRY",
                category = "ALL",
                issueType = "BAD_MIRROR",
                problemSummary = "Missing or asymmetric left/right limb mirror pairings",
                correctionInstruction = "Name symmetric bones consistently with _l / _r suffixes and populate exact mirrorId pairs with mirrored +/-X rest offsets.",
                hitCount = 1,
                source = "BUILT_IN",
                updatedAtMs = now
            ),
            RigLearningRuleEntity(
                ruleKey = "COSTUME_SHEET::ARMOR_FIT",
                category = "COSTUME_SHEET",
                issueType = "ARMOR_FIT",
                problemSummary = "Armor pauldrons, gorgets, or gauntlets float away from parent bone joints",
                correctionInstruction = "Anchor armor plates and arranged accessories tightly onto their bone offsets (helmet->head, gorget->neck, pauldrons->shoulders, gauntlets->forearms, greaves/sabatons->shins/feet) so joints overlap seamlessly.",
                hitCount = 1,
                source = "BUILT_IN",
                updatedAtMs = now
            )
        )
        // Seed every missing built-in rule independently. A partially populated database
        // must not permanently skip the remaining baseline knowledge.
        baselines.forEach { rule ->
            if (dao.getRuleByKey(rule.ruleKey) == null) {
                dao.insertRule(rule)
            }
        }
        ensureWingSkeletonRule(now)
    }

    private suspend fun ensureWingSkeletonRule(now: Long = System.currentTimeMillis()) {
        if (dao.getRuleByKey("ALL::WING_SKELETON") == null) {
            dao.insertRule(
                RigLearningRuleEntity(
                    ruleKey = "ALL::WING_SKELETON",
                    category = "ALL",
                    issueType = "WING_RIG",
                    problemSummary = "Human auto-riggers omit articulated wing skeletons or freeze wings rigidly to torso",
                    correctionInstruction = "Parent symmetric wing bones inside the character's chest/spine using WING_LEFT/WING_RIGHT groups: wing_root_{l,r} -> wing_upper_{l,r} -> wing_elbow_{l,r} -> wing_fore_{l,r} -> finger rays or feather rows (wing_ray_1/2/3_{l,r}) -> flexible wing_tip_{l,r}. Blend membrane weights between rays so Fold, Spread, and Flap deform cleanly.",
                    hitCount = 1,
                    source = "BUILT_IN",
                    updatedAtMs = now
                )
            )
        }
        if (dao.getRuleByKey("HEAD_CLONE::DENTAL_AND_ARKIT") == null) {
            dao.insertRule(
                RigLearningRuleEntity(
                    ruleKey = "HEAD_CLONE::DENTAL_AND_ARKIT",
                    category = "HEAD_CLONE",
                    issueType = "DENTAL_SEPARATION",
                    problemSummary = "Attaching all teeth to head_root causes lower teeth to float through the mouth when opening",
                    correctionInstruction = "Keep upper teeth/gums/fangs fixed under head_root (upper_teeth_root) and lower teeth/gums/fangs strictly under jaw_base (lower_teeth_root). Use a 3-bone deformable tongue (tongue_base -> tongue_mid -> tongue_tip) and preserve all 52 ARKit blendshape names alongside custom vampire/beast morph targets.",
                    hitCount = 1,
                    source = "BUILT_IN",
                    updatedAtMs = now
                )
            )
        }
    }

    suspend fun recordRiggingProblem(
        category: String,
        issueType: String,
        problemSummary: String,
        correctionInstruction: String,
        source: String
    ) {
        val normCategory = category.uppercase().ifBlank { "ALL" }
        val normType = issueType.uppercase().ifBlank { "CUSTOM" }
        val key = "$normCategory::$normType::${problemSummary.lowercase().take(40).replace(Regex("[^a-z0-9]+"), "_")}"
        val existing = dao.getRuleByKey(key)
        val now = System.currentTimeMillis()
        if (existing != null) {
            dao.updateRule(
                existing.copy(
                    hitCount = existing.hitCount + 1,
                    correctionInstruction = correctionInstruction.ifBlank { existing.correctionInstruction },
                    isActive = true,
                    updatedAtMs = now
                )
            )
        } else {
            dao.insertRule(
                RigLearningRuleEntity(
                    ruleKey = key,
                    category = normCategory,
                    issueType = normType,
                    problemSummary = problemSummary.trim(),
                    correctionInstruction = correctionInstruction.trim(),
                    hitCount = 1,
                    source = source,
                    isActive = true,
                    updatedAtMs = now
                )
            )
        }
    }

    suspend fun buildLearnedPromptBlock(category: RigCategory): String {
        ensureBaselineRules()
        val rules = dao.getActiveRulesForCategory(category.name, limit = 10)
        if (rules.isEmpty()) return ""
        return buildString {
            appendLine("LEARNED RIGGING CORRECTIONS FROM LOCAL KNOWLEDGE DATABASE (apply strictly):")
            rules.forEachIndexed { idx, r ->
                appendLine("${idx + 1}. [${r.issueType} | seen ${r.hitCount}×] ${r.correctionInstruction}")
            }
        }.trimEnd()
    }

    suspend fun toggleRule(id: Long, active: Boolean) {
        dao.setRuleActive(id, active)
    }

    suspend fun deleteRule(id: Long) {
        dao.deleteRuleById(id)
    }

    suspend fun saveReport(
        totalChecks: Int,
        passedChecks: Int,
        repairedChecks: Int,
        failedChecks: Int,
        targetModelTitle: String,
        summaryText: String,
        detailsJson: String
    ): Long {
        val id = dao.insertReport(
            DiagnosticReportEntity(
                timestampMs = System.currentTimeMillis(),
                totalChecks = totalChecks,
                passedChecks = passedChecks,
                repairedChecks = repairedChecks,
                failedChecks = failedChecks,
                targetModelTitle = targetModelTitle,
                summaryText = summaryText,
                detailsJson = detailsJson
            )
        )
        dao.pruneOldReports(keepLatest = 25)
        return id
    }

    suspend fun getCounts(): Pair<Int, Int> = dao.getActiveRuleCount() to dao.getReportCount()
    suspend fun getRuleCount(): Int = dao.getRuleCount()
}
