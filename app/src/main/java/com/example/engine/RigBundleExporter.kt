package com.example.engine

import com.example.data.ArmoryCollectionStore
import com.example.data.db.DiagnosticReportEntity
import com.example.data.db.RigLearningRuleEntity
import com.example.model.CollectedArmoryItem
import com.example.model.PosePreset
import com.example.model.RiggedModel3D
import com.example.model.Vec3
import com.example.util.ExportUtils
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class RigBundleArchive(
    val fileName: String,
    val bytes: ByteArray,
    val entryCount: Int,
    val entryNames: List<String>
) {
    val sizeBytes: Long get() = bytes.size.toLong()
}

object RigBundleExporter {

    fun buildBundleZip(
        rules: List<RigLearningRuleEntity>,
        reports: List<DiagnosticReportEntity>,
        latestDiagnosticsJson: String?,
        activeModel: RiggedModel3D? = null,
        activePose: SolvedRigPose? = null,
        poseOverrides: Map<String, Vec3> = emptyMap(),
        armoryItems: List<CollectedArmoryItem> = emptyList(),
        exportedAtMs: Long = System.currentTimeMillis()
    ): RigBundleArchive {
        val entries = mutableListOf<String>()
        val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(exportedAtMs))
        val archiveName = if (activeModel != null) {
            ExportUtils.sanitizeFileName("${activeModel.title}_rigforge_$dateStamp", "zip")
        } else {
            "rigforge_agent_bundle_$dateStamp.zip"
        }

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun addTextEntry(path: String, content: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                entries.add(path)
            }

            fun addBinaryEntry(path: String, data: ByteArray) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(data)
                zip.closeEntry()
                entries.add(path)
            }

            // 1. AI Knowledge DB JSON & Agent Skill Markdown
            val knowledgeJson = RigKnowledgeExporter.buildKnowledgeJson(rules, reports, exportedAtMs)
            addTextEntry("knowledge/rigforge_knowledge_db.json", knowledgeJson)

            val skillMd = RigKnowledgeExporter.buildAgentSkillMarkdown(rules, reports)
            addTextEntry("knowledge/rigforge_agent_skill.md", skillMd)

            // 2. Active 3D Model (.obj + .rig.json) when loaded
            if (activeModel != null) {
                val poseForExport = activePose ?: RigFkSolver.solve(activeModel, poseOverrides, PosePreset.T_POSE, 0f)
                val objFileName = ExportUtils.sanitizeFileName(activeModel.title, "obj")
                val rigFileName = ExportUtils.sanitizeFileName(activeModel.title, "rig.json")

                val objText = MeshBuilder.exportToWavefrontObj(activeModel, poseForExport)
                addTextEntry("model/$objFileName", objText)

                val rigJson = RigSerializer.exportRigToJson(activeModel, poseOverrides)
                addTextEntry("model/$rigFileName", rigJson)
            }

            // 3. Saved Armory Collection JSON & available thumbnail files
            var includedThumbs = 0
            if (armoryItems.isNotEmpty()) {
                val armoryJson = ArmoryCollectionStore.serializeItemsJson(armoryItems)
                addTextEntry("armory/armory_collection.json", armoryJson)

                armoryItems.forEach { item ->
                    val path = item.thumbnailPath
                    if (path.isNotBlank()) {
                        val file = File(path)
                        if (file.exists() && file.isFile && file.canRead() && file.length() in 1L..(8L * 1024L * 1024L)) {
                            runCatching { file.readBytes() }.getOrNull()?.let { imgBytes ->
                                val ext = file.extension.lowercase().ifBlank { "jpg" }
                                val thumbName = ExportUtils.sanitizeFileName(item.id, ext)
                                addBinaryEntry("armory/thumbnails/$thumbName", imgBytes)
                                includedThumbs++
                            }
                        }
                    }
                }
            }

            // 4. Latest Diagnostic Report JSON (live run or most recent saved DB report)
            val diagJson = latestDiagnosticsJson?.takeIf { it.isNotBlank() }
                ?: reports.firstOrNull()?.detailsJson?.takeIf { it.isNotBlank() }
            if (diagJson != null) {
                addTextEntry("diagnostics/latest_diagnostics.json", diagJson)
            }

            // 5. Manifest README.md (added last so it lists exact packed entries)
            val readme = buildReadmeMarkdown(
                archiveName = archiveName,
                exportedAtMs = exportedAtMs,
                activeModel = activeModel,
                rules = rules,
                reports = reports,
                armoryCount = armoryItems.size,
                includedThumbs = includedThumbs,
                hasDiagnosticsJson = diagJson != null,
                includedEntries = entries + "README.md"
            )
            addTextEntry("README.md", readme)
        }

        return RigBundleArchive(
            fileName = archiveName,
            bytes = out.toByteArray(),
            entryCount = entries.size,
            entryNames = entries
        )
    }

    fun formatByteSize(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> "${(safe / 1024L).coerceAtLeast(1L)} KB"
            else -> String.format(Locale.US, "%.1f MB", safe / (1024.0 * 1024.0))
        }
    }

    private fun buildReadmeMarkdown(
        archiveName: String,
        exportedAtMs: Long,
        activeModel: RiggedModel3D?,
        rules: List<RigLearningRuleEntity>,
        reports: List<DiagnosticReportEntity>,
        armoryCount: Int,
        includedThumbs: Int,
        hasDiagnosticsJson: Boolean,
        includedEntries: List<String>
    ): String = buildString {
        val isoDate = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(exportedAtMs))
        val activeRules = rules.count { it.isActive }

        appendLine("# RigForge Export Bundle")
        appendLine()
        appendLine("- **Archive:** `$archiveName`")
        appendLine("- **Exported:** $isoDate")
        appendLine("- **AI Knowledge Rules:** ${rules.size} stored ($activeRules active)")
        appendLine("- **Diagnostic Reports:** ${reports.size} saved")
        appendLine("- **Active 3D Model:** ${activeModel?.let { "${it.title} (${it.joints.size} joints, ${it.meshParts.size} parts)" } ?: "None loaded (knowledge & diagnostics pack)"}")
        appendLine("- **Armory Items:** $armoryCount ($includedThumbs thumbnail image(s) included)")
        appendLine("- **Latest Diagnostics JSON:** ${if (hasDiagnosticsJson) "Included" else "None recorded yet"}")
        appendLine()
        appendLine("## Contents")
        appendLine()
        includedEntries.forEach { path ->
            appendLine("- `$path`")
        }
        appendLine()
        appendLine("## Connect Your Local LLM (Ollama / LM Studio / llama.cpp)")
        appendLine()
        appendLine("1. Run an OpenAI-compatible local server on your PC (e.g. Ollama on port `11434`, LM Studio on port `1234`, or `llama.cpp` server on port `8080`).")
        appendLine("2. Open **RigForge → Diagnostics & AI DB → Plug-In Local LLM**.")
        appendLine("3. Enter your server base URL (ending in `/v1`), tap **Test Connection**, pick your model, and toggle **Use Local AI for all rigging and chat**. Set a separate vision model for image-to-rig, head cloning and armory extraction.")
        appendLine("4. Feed `knowledge/rigforge_agent_skill.md` and `knowledge/rigforge_knowledge_db.json` into your local agent's memory or system prompt.")
        appendLine()
        appendLine("## Full Android Source Project ZIP")
        appendLine()
        appendLine("To download the complete RigForge Android Studio source project, open the AI Studio **Settings** menu and choose **Export as ZIP** (or connect GitHub to sync the repo).")
    }.trimEnd() + "\n"
}
