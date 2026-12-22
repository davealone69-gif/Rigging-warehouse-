package com.example.engine

import com.example.data.db.DiagnosticReportEntity
import com.example.data.db.RigLearningRuleEntity
import org.json.JSONArray
import org.json.JSONObject

object RigKnowledgeExporter {

    const val SCHEMA_VERSION = "rigforge.knowledge.v1"

    fun buildKnowledgeJson(
        rules: List<RigLearningRuleEntity>,
        reports: List<DiagnosticReportEntity>,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String {
        val activeCount = rules.count { it.isActive }

        val rulesArray = JSONArray().apply {
            rules.forEach { r ->
                put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("ruleKey", r.ruleKey)
                        put("category", r.category)
                        put("issueType", r.issueType)
                        put("problemSummary", r.problemSummary)
                        put("correctionInstruction", r.correctionInstruction)
                        put("hitCount", r.hitCount)
                        put("source", r.source)
                        put("isActive", r.isActive)
                        put("updatedAtMs", r.updatedAtMs)
                    }
                )
            }
        }

        val reportsArray = JSONArray().apply {
            reports.forEach { rep ->
                put(
                    JSONObject().apply {
                        put("id", rep.id)
                        put("timestampMs", rep.timestampMs)
                        put("targetModelTitle", rep.targetModelTitle)
                        put("totalChecks", rep.totalChecks)
                        put("passedChecks", rep.passedChecks)
                        put("repairedChecks", rep.repairedChecks)
                        put("failedChecks", rep.failedChecks)
                        put("summaryText", rep.summaryText)
                    }
                )
            }
        }

        val recipesArray = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("id", "elenith_vampire_74")
                    put("label", "Elenith Vampire Facial & Dental Rig")
                    put("jointCount", 74)
                    put("notes", "Upper teeth/fangs fixed under head_root; lower teeth/fangs fixed under jaw_base; 3-bone deformable tongue (tongue_base -> tongue_mid -> tongue_tip).")
                    put("arkit52Count", ArkitBlendshapes.standard52.size)
                    put("vampireCustomCount", ArkitBlendshapes.vampireCustom23.size)
                    put("arkit52Names", JSONArray(ArkitBlendshapes.arkit52Names))
                    put("vampireCustomNames", JSONArray(ArkitBlendshapes.vampireCustomNames))
                }
            )
            put(
                JSONObject().apply {
                    put("id", "head_clone_62")
                    put("label", "Cloned Head Portrait Rig")
                    put("jointCount", 62)
                    put("notes", "Symmetric facial rig for eye gaze, lids, brows, cheeks, lips, and jaw lip-sync close-up chat.")
                }
            )
            put(
                JSONObject().apply {
                    put("id", "wing_skeleton_18")
                    put("label", "Articulated Symmetric Wing Skeleton")
                    put("jointCount", 18)
                    put("variants", JSONArray(listOf("DEMON", "ANGEL", "VALKYRIE")))
                    put("chain", "chest -> wing_root_{l,r} -> wing_upper_{l,r} -> wing_elbow_{l,r} -> wing_fore_{l,r} -> wing_ray_1/2/3_{l,r} -> wing_tip_{l,r}")
                    put("testPoses", JSONArray(listOf("WING_FOLD", "WING_SPREAD", "WING_FLAP")))
                }
            )
        }

        val localLlmContract = JSONObject().apply {
            put("protocol", "openai_chat_completions")
            put("paths", JSONArray(listOf("/models", "/chat/completions")))
            put(
                "recommendedReplyFormat",
                "JSON object {\"reply\":\"1-2 concise sentences\",\"expression\":\"neutral|happy|surprised|thinking|curious|sad|vampire_grin|predator|snarl|feral_roar\"} or plain text"
            )
            put("compatibleServers", JSONArray(listOf("Ollama", "LM Studio", "llama.cpp server", "vLLM", "KoboldCpp")))
        }

        return JSONObject().apply {
            put("schema", SCHEMA_VERSION)
            put("exportedAtMs", exportedAtMs)
            put("summary", JSONObject().apply {
                put("totalRules", rules.size)
                put("activeRules", activeCount)
                put("reportCount", reports.size)
                put("arkitMorphCount", ArkitBlendshapes.standard52.size)
                put("vampireMorphCount", ArkitBlendshapes.vampireCustom23.size)
            })
            put("rules", rulesArray)
            put("diagnosticReports", reportsArray)
            put("skeletonRecipes", recipesArray)
            put("localLlmIntegration", localLlmContract)
        }.toString(2)
    }

    fun buildAgentSkillMarkdown(
        rules: List<RigLearningRuleEntity>,
        reports: List<DiagnosticReportEntity>
    ): String = buildString {
        val activeRules = rules.filter { it.isActive }
        appendLine("---")
        appendLine("name: rigforge-rigging-knowledge")
        appendLine("description: Exported RigForge AI rigging knowledge database, stress-pose verification checklist, and proven skeleton/morph recipes for local AI agents.")
        appendLine("---")
        appendLine()
        appendLine("# RigForge Rigging Knowledge & Agent Skill Pack")
        appendLine()
        appendLine("Use these learned corrections, stress-pose checks, and proven skeleton templates whenever generating, repairing, or auditing 3D characters, armor sets, wings, or facial rigs.")
        appendLine()
        appendLine("## Active Learned Rigging Rules (${activeRules.size})")
        appendLine()
        if (activeRules.isEmpty()) {
            appendLine("- No active custom rules recorded yet.")
        } else {
            activeRules.forEachIndexed { index, rule ->
                appendLine("${index + 1}. **[${rule.category} / ${rule.issueType} | seen ${rule.hitCount}×]** ${rule.problemSummary}")
                appendLine("   - Fix: ${rule.correctionInstruction}")
            }
        }
        appendLine()
        appendLine("## Proven Skeleton Recipes")
        appendLine()
        appendLine("- **Elenith Vampire Facial & Dental Rig (74 joints)**")
        appendLine("  - Parent upper teeth/gums/fangs strictly to `head_root` (`upper_teeth_root`) so they remain locked to the skull.")
        appendLine("  - Parent lower teeth/gums/fangs strictly to `jaw_base` (`lower_teeth_root`) so they follow the mandible cleanly.")
        appendLine("  - Use a 3-bone deformable tongue chain: `tongue_base -> tongue_mid -> tongue_tip`.")
        appendLine("  - Preserve all 52 ARKit blendshapes plus 23 custom vampire/beast morph targets.")
        appendLine("- **Cloned Head Portrait Rig (62 joints)**")
        appendLine("  - Symmetric eye gaze, eyelids, eyebrows, cheeks, lips, and jaw rig built for close-up chat and lip-sync.")
        appendLine("- **Articulated Wing Skeleton (18 joints, Demon / Angel / Valkyrie)**")
        appendLine("  - Chain: `chest -> wing_root_{l,r} -> wing_upper_{l,r} -> wing_elbow_{l,r} -> wing_fore_{l,r} -> wing_ray_1/2/3_{l,r} -> wing_tip_{l,r}`.")
        appendLine("  - Verify Fold, Spread, and Flap deformation before saving.")
        appendLine()
        appendLine("## Verify-Before-Save Stress Checklist")
        appendLine()
        appendLine("1. Single root joint (`parentId = null`), zero circular parent links, unique snake_case IDs.")
        appendLine("2. Left/right symmetry pairs (`_l` / `_r`) match with valid `mirrorId` links and mirrored X offsets.")
        appendLine("3. Feet/boots rest flush on floor plane `Y = 0` with no floating gap or clipping.")
        appendLine("4. Jaw wide-open pose moves lower teeth/fangs cleanly while upper teeth stay locked to skull.")
        appendLine("5. Wings deform cleanly across `WING_FOLD`, `WING_SPREAD`, and `WING_FLAP` without torso freeze.")
        appendLine("6. Skin weights are finite and normalized; PBR finishes distinguish steel (`metallic 0.82-0.96`) from cloth/skin (`metallic 0.0-0.08`).")
        appendLine()
        appendLine("## Blendshape Inventory (${ArkitBlendshapes.allSpecs.size} total)")
        appendLine()
        appendLine("- **ARKit 52:** ${ArkitBlendshapes.arkit52Names.joinToString(", ")}")
        appendLine("- **Vampire Custom 23:** ${ArkitBlendshapes.vampireCustomNames.joinToString(", ")}")
        if (reports.isNotEmpty()) {
            appendLine()
            appendLine("## Recent Diagnostic Runs (${reports.take(5).size})")
            appendLine()
            reports.take(5).forEach { rep ->
                appendLine("- **${rep.targetModelTitle}:** ${rep.summaryText} (${rep.passedChecks} pass / ${rep.repairedChecks} repaired / ${rep.failedChecks} fail)")
            }
        }
    }.trimEnd() + "\n"
}
