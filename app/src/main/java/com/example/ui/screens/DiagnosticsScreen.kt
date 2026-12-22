package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.LocalLlmConfig
import com.example.data.db.DiagnosticReportEntity
import com.example.data.db.RigLearningRuleEntity
import com.example.engine.DiagnosticCheckResult
import com.example.engine.DiagnosticStatus
import com.example.engine.ReportedRigIssueTemplate
import com.example.engine.RigDiagnosticsEngine
import com.example.ui.theme.RigAmber
import com.example.ui.theme.RigCoral
import com.example.ui.theme.RigCyan
import com.example.ui.theme.RigMint
import com.example.ui.theme.StudioCard
import com.example.ui.theme.StudioCardElevated
import com.example.ui.theme.StudioOutline
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioVoid
import com.example.viewmodel.RigStudioScreenState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DiagnosticsScreen(
    state: RigStudioScreenState,
    onClose: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onExportReport: () -> Unit,
    onReportTemplate: (ReportedRigIssueTemplate) -> Unit,
    onAddCustomRule: (problem: String, correction: String) -> Unit,
    onToggleRule: (Long, Boolean) -> Unit,
    onDeleteRule: (Long) -> Unit,
    onExportKnowledgeJson: () -> Unit,
    onExportAgentSkillMd: () -> Unit,
    onCopyKnowledgeJson: () -> Unit,
    onExportBundleZip: () -> Unit,
    onSaveLocalLlm: (LocalLlmConfig) -> Unit,
    onTestLocalLlm: (LocalLlmConfig) -> Unit,
    onClearLocalLlm: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showCustomForm by remember { mutableStateOf(false) }
    var customProblem by remember { mutableStateOf("") }
    var customFix by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<DiagnosticStatus?>(null) }
    var pendingDeleteRule by remember { mutableStateOf<RigLearningRuleEntity?>(null) }
    val latest = state.latestDiagnostics
    val activeRulesCount = remember(state.learningRules) { state.learningRules.count { it.isActive } }
    val filteredChecks = remember(latest, statusFilter) {
        latest?.checks?.filter { statusFilter == null || it.status == statusFilter }.orEmpty()
    }

    pendingDeleteRule?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteRule = null },
            containerColor = StudioCard,
            title = { Text("Delete AI Rule?", color = MaterialTheme.colorScheme.onSurface) },
            text = {
                Text(
                    text = "Remove '${target.problemSummary}' from the AI Knowledge Database?",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteRule(target.id)
                        pendingDeleteRule = null
                    }
                ) {
                    Text("Delete", color = RigCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteRule = null }) {
                    Text("Cancel", color = RigCyan)
                }
            }
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(StudioVoid),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "diag_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("diagnostics_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.diagnostics_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = stringResource(R.string.diagnostics_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = RigCyan
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = RigMint.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, RigMint.copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "$activeRulesCount RULES",
                            style = MaterialTheme.typography.labelSmall,
                            color = RigMint,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            item(key = "diag_summary") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = StudioCard),
                    border = BorderStroke(1.dp, RigCyan.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.HealthAndSafety,
                                contentDescription = null,
                                tint = RigCyan,
                                modifier = Modifier.size(26.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (latest != null) "Last Check: ${latest.summaryText}" else "13-Point App Health Suite",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Tests rigging math, grounding, 74-joint vampire dental & ARKit 52 morphs, articulated wings, exports, scraper SSRF guard & Room DB.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (latest != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DiagStatBadge("Passed", latest.passedCount.toString(), RigMint, Modifier.weight(1f))
                                DiagStatBadge("Repaired", latest.repairedCount.toString(), RigAmber, Modifier.weight(1f))
                                DiagStatBadge("Failed", latest.failedCount.toString(), RigCoral, Modifier.weight(1f))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onRunDiagnostics,
                                enabled = !state.isRunningDiagnostics,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RigCyan,
                                    contentColor = StudioVoid
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("run_diagnostics_button")
                            ) {
                                if (state.isRunningDiagnostics) {
                                    CircularProgressIndicator(
                                        color = StudioVoid,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Testing & Repairing…")
                                } else {
                                    Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.action_run_diagnostics),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = onExportReport,
                                enabled = latest != null || state.diagnosticReports.isNotEmpty(),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, StudioOutline),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("export_diagnostics_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.action_export_report),
                                    tint = RigAmber,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Live Diagnostic Results with status filter chips
            if (latest != null) {
                item(key = "results_title") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Test Results (${filteredChecks.size}/${latest.checks.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val chips = listOf(
                                null to "All",
                                DiagnosticStatus.PASS to "Pass (${latest.passedCount})",
                                DiagnosticStatus.REPAIRED to "Repaired (${latest.repairedCount})",
                                DiagnosticStatus.FAILED to "Fail (${latest.failedCount})"
                            )
                            items(chips) { (filter, label) ->
                                val selected = statusFilter == filter
                                val accent = when (filter) {
                                    DiagnosticStatus.PASS -> RigMint
                                    DiagnosticStatus.REPAIRED -> RigAmber
                                    DiagnosticStatus.FAILED -> RigCoral
                                    null -> RigCyan
                                }
                                Surface(
                                    onClick = { statusFilter = filter },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) accent.copy(alpha = 0.2f) else StudioSurface,
                                    border = BorderStroke(1.dp, if (selected) accent else StudioOutline),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("diag_filter_${filter?.name?.lowercase() ?: "all"}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                items(filteredChecks, key = { it.id }) { check ->
                    DiagnosticCheckCard(check)
                }
            }

            // Teach AI / Report Rigging Problem
            item(key = "report_issue_card") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = StudioCard),
                    border = BorderStroke(1.dp, RigAmber.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Psychology, contentDescription = null, tint = RigAmber, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.label_report_rig_issue),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            OutlinedButton(
                                onClick = { showCustomForm = !showCustomForm },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, StudioOutline),
                                contentPadding = PaddingValues(horizontal = 10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("toggle_custom_rule_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = RigCyan, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Custom", style = MaterialTheme.typography.labelMedium, color = RigCyan)
                            }
                        }
                        Text(
                            text = "Tap any rigging issue below to store a correction rule in the local Room database. Active rules are retrieved and added to supported image-analysis prompts and local chat. This is retrieval-based guidance, not model training: it does not fine-tune an LLM or change model weights.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(RigDiagnosticsEngine.quickIssueTemplates, key = { it.id }) { tpl ->
                                Surface(
                                    onClick = { onReportTemplate(tpl) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = StudioSurface,
                                    border = BorderStroke(1.dp, RigAmber.copy(alpha = 0.5f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("report_issue_${tpl.id}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    ) {
                                        Text(
                                            text = "+ ${tpl.label}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = RigAmber
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = showCustomForm) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = customProblem,
                                    onValueChange = { customProblem = it },
                                    label = { Text("Rigging problem observed") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = RigCyan,
                                        unfocusedBorderColor = StudioOutline,
                                        focusedContainerColor = StudioSurface,
                                        unfocusedContainerColor = StudioSurface
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("custom_rule_problem_input")
                                )
                                OutlinedTextField(
                                    value = customFix,
                                    onValueChange = { customFix = it },
                                    label = { Text("Correction rule for AI to apply") },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = RigCyan,
                                        unfocusedBorderColor = StudioOutline,
                                        focusedContainerColor = StudioSurface,
                                        unfocusedContainerColor = StudioSurface
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("custom_rule_fix_input")
                                )
                                Button(
                                    onClick = {
                                        onAddCustomRule(customProblem, customFix)
                                        customProblem = ""
                                        customFix = ""
                                        showCustomForm = false
                                    },
                                    enabled = customProblem.isNotBlank() && customFix.isNotBlank(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RigAmber, contentColor = StudioVoid),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("save_custom_rule_button")
                                ) {
                                    Text("Save Rule to AI Knowledge DB")
                                }
                            }
                        }
                    }
                }
            }

            // Plug-In Local LLM Endpoint Card (add Ollama / LM Studio / llama.cpp anytime)
            item(key = "local_llm_settings_card") {
                LocalLlmSettingsCard(
                    savedConfig = state.localLlmConfig,
                    isTesting = state.isTestingLocalLlm,
                    testStatus = state.localLlmTestStatus,
                    testSuccess = state.localLlmTestSuccess,
                    discoveredModels = state.discoveredLocalModels,
                    onSave = onSaveLocalLlm,
                    onTest = onTestLocalLlm,
                    onClear = onClearLocalLlm
                )
            }

            // Room AI Knowledge Database Rules Header + Export Pack
            item(key = "db_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Storage, contentDescription = null, tint = RigCyan, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.label_ai_knowledge_db),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Text(
                            text = "${state.learningRules.size} STORED",
                            style = MaterialTheme.typography.labelSmall,
                            color = RigCyan
                        )
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = StudioSurface),
                        border = BorderStroke(1.dp, RigCyan.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.label_export_for_local_ai),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val includedNote = buildString {
                                append("${state.learningRules.size} rules")
                                if (state.currentModel != null) append(" • ${state.currentModel.title}")
                                if (state.armoryItems.isNotEmpty()) append(" • ${state.armoryItems.size} armory")
                                if (state.latestDiagnostics != null || state.diagnosticReports.isNotEmpty()) append(" • diagnostics")
                            }
                            Text(
                                text = "One-tap ZIP includes $includedNote, Agent Skill (.md), and Local LLM setup README.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = onExportBundleZip,
                                enabled = !state.isExportingZip,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RigMint,
                                    contentColor = StudioVoid
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("export_bundle_zip_button")
                            ) {
                                if (state.isExportingZip) {
                                    CircularProgressIndicator(
                                        color = StudioVoid,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(stringResource(R.string.status_packaging_zip))
                                } else {
                                    Icon(Icons.Rounded.FolderZip, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.action_export_bundle_zip),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = onExportKnowledgeJson,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RigCyan,
                                        contentColor = StudioVoid
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_knowledge_json_button")
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.action_export_knowledge_json),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = onExportAgentSkillMd,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RigAmber.copy(alpha = 0.6f)),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("export_agent_skill_md_button")
                                ) {
                                    Icon(Icons.Rounded.Description, contentDescription = null, tint = RigAmber, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.action_export_agent_skill),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RigAmber,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = onCopyKnowledgeJson,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, StudioOutline),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("copy_knowledge_json_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = stringResource(R.string.action_copy_knowledge_json),
                                        tint = RigMint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(state.learningRules, key = { it.id }) { rule ->
                LearningRuleCard(
                    rule = rule,
                    onToggle = { active -> onToggleRule(rule.id, active) },
                    onDelete = { pendingDeleteRule = rule }
                )
            }

            // Recent Diagnostic Report History
            if (state.diagnosticReports.isNotEmpty()) {
                item(key = "history_header") {
                    Text(
                        text = "Recent Diagnostic Reports (${state.diagnosticReports.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                items(state.diagnosticReports.take(6), key = { "rep_${it.id}" }) { report ->
                    ReportHistoryRow(report)
                }
            }

            item(key = "diag_bottom_space") { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun DiagStatBadge(label: String, value: String, accent: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 8.dp)
        ) {
            Text(text = value, style = MaterialTheme.typography.titleLarge, color = accent)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun DiagnosticCheckCard(check: DiagnosticCheckResult) {
    val (color, icon) = when (check.status) {
        DiagnosticStatus.PASS -> RigMint to Icons.Rounded.CheckCircle
        DiagnosticStatus.REPAIRED -> RigAmber to Icons.Rounded.AutoFixHigh
        DiagnosticStatus.FAILED -> RigCoral to Icons.Rounded.ErrorOutline
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = StudioSurface),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(imageVector = icon, contentDescription = check.status.label, tint = color, modifier = Modifier.size(18.dp))
                Text(
                    text = check.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${check.durationMs}ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = color.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = check.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = color,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = check.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            check.repairNotes.forEach { note ->
                Text(
                    text = "• $note",
                    style = MaterialTheme.typography.labelSmall,
                    color = RigAmber
                )
            }
        }
    }
}

@Composable
private fun LearningRuleCard(
    rule: RigLearningRuleEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = if (rule.isActive) StudioCardElevated else StudioSurface),
        border = BorderStroke(1.dp, if (rule.isActive) RigCyan.copy(alpha = 0.35f) else StudioOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("learning_rule_${rule.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(shape = RoundedCornerShape(6.dp), color = RigCyan.copy(alpha = 0.14f)) {
                    Text(
                        text = rule.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = RigCyan,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(6.dp), color = RigAmber.copy(alpha = 0.16f)) {
                    Text(
                        text = "${rule.hitCount}×",
                        style = MaterialTheme.typography.labelSmall,
                        color = RigAmber,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = rule.source,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Switch(
                    checked = rule.isActive,
                    onCheckedChange = onToggle,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = StudioVoid,
                        checkedTrackColor = RigCyan
                    ),
                    modifier = Modifier.testTag("toggle_rule_${rule.id}")
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_rule_${rule.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete rule",
                        tint = RigCoral,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = rule.problemSummary,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "AI Rule: ${rule.correctionInstruction}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReportHistoryRow(report: DiagnosticReportEntity) {
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }
    val dateStr = remember(report.timestampMs) { fmt.format(Date(report.timestampMs)) }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StudioSurface,
        border = BorderStroke(1.dp, StudioOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = report.targetModelTitle,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = report.summaryText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (report.failedChecks > 0) RigCoral else RigMint
                )
            }
            Text(
                text = dateStr,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
