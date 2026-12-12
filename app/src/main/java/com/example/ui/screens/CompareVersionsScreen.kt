package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.ClauseDiffItem
import com.example.domain.model.ClauseDiffStatus
import com.example.domain.model.DocumentAnalysis
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLexGuardColors
import com.example.ui.viewmodel.CompareViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompareVersionsScreen(
    viewModel: CompareViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedDocs by viewModel.savedDocuments.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val semantic = LocalLexGuardColors.current

    var pickingForA by remember { mutableStateOf<Boolean?>(null) }

    val fileLauncherA = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.pickFileForVersion(context, it, isVersionA = true) }
    }
    val fileLauncherB = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.pickFileForVersion(context, it, isVersionA = false) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.primary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("compare_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                title = { Text("Compare Contract Versions") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                VersionInputCard(
                    label = "Version A (Original / Baseline)",
                    title = state.titleA,
                    text = state.textA,
                    isExtracting = state.isExtractingA,
                    hasSavedDocs = savedDocs.isNotEmpty(),
                    onTextChanged = viewModel::onTextAChanged,
                    onPickSaved = { pickingForA = true },
                    onPickFile = {
                        fileLauncherA.launch(
                            arrayOf(
                                "application/pdf",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                "text/plain"
                            )
                        )
                    }
                )
            }

            item {
                VersionInputCard(
                    label = "Version B (Revised / New Draft)",
                    title = state.titleB,
                    text = state.textB,
                    isExtracting = state.isExtractingB,
                    hasSavedDocs = savedDocs.isNotEmpty(),
                    onTextChanged = viewModel::onTextBChanged,
                    onPickSaved = { pickingForA = false },
                    onPickFile = {
                        fileLauncherB.launch(
                            arrayOf(
                                "application/pdf",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                "text/plain"
                            )
                        )
                    }
                )
            }

            if (state.errorMessage != null) {
                item {
                    Surface(
                        color = semantic.highRiskBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, semantic.highRiskBorder),
                        modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            color = semantic.highRiskFg,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            item {
                Button(
                    onClick = viewModel::runComparison,
                    enabled = !state.isExtractingA && !state.isExtractingB,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("compare_run_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.CompareArrows, contentDescription = "Compare contracts", modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Compare Versions", style = MaterialTheme.typography.labelLarge)
                }
            }

            val result = state.result
            if (result != null) {
                item {
                    Card(
                        modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Comparison Summary",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Risk Score: ${result.riskScoreA} -> ${result.riskScoreB}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val deltaLabel = if (result.riskDelta > 0) "+${result.riskDelta} risk"
                                else if (result.riskDelta < 0) "${result.riskDelta} risk"
                                else "No score change"
                                Surface(
                                    color = when {
                                        result.riskDelta > 0 -> semantic.highRiskBg
                                        result.riskDelta < 0 -> semantic.lowRiskBg
                                        else -> MaterialTheme.colorScheme.surfaceVariant
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = deltaLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when {
                                            result.riskDelta > 0 -> semantic.highRiskFg
                                            result.riskDelta < 0 -> semantic.lowRiskFg
                                            else -> semantic.mutedText
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DiffCountBadge("Added", result.addedCount, semantic.lowRiskFg, Modifier.weight(1f))
                                DiffCountBadge("Modified", result.modifiedCount, semantic.mediumRiskFg, Modifier.weight(1f))
                                DiffCountBadge("Removed", result.removedCount, semantic.highRiskFg, Modifier.weight(1f))
                            }

                            if (result.penaltyChanges.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                Text("Penalty Changes", style = MaterialTheme.typography.labelMedium, color = semantic.highRiskFg)
                                result.penaltyChanges.forEach {
                                    Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (result.paymentChanges.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                Text("Payment Changes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                result.paymentChanges.forEach {
                                    Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (result.obligationChanges.isNotEmpty()) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                Text("Obligation Changes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                                result.obligationChanges.forEach {
                                    Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                items(result.diffs) { diff ->
                    ClauseDiffCard(diff = diff)
                }
            }
        }
    }

    pickingForA?.let { isA ->
        SavedDocumentPickerDialog(
            documents = savedDocs,
            onDismiss = { pickingForA = null },
            onSelect = { doc ->
                if (isA) viewModel.selectDocumentForA(doc) else viewModel.selectDocumentForB(doc)
                pickingForA = null
            }
        )
    }
}

@Composable
private fun VersionInputCard(
    label: String,
    title: String,
    text: String,
    isExtracting: Boolean,
    hasSavedDocs: Boolean,
    onTextChanged: (String) -> Unit,
    onPickSaved: () -> Unit,
    onPickFile: () -> Unit
) {
    val semantic = LocalLexGuardColors.current
    Card(
        modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isExtracting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPickFile,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.UploadFile, contentDescription = "Pick file", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick File", maxLines = 1)
                }
                if (hasSavedDocs) {
                    OutlinedButton(
                        onClick = onPickSaved,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = "Saved doc", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("From Vault", maxLines = 1)
                    }
                }
            }
            OutlinedTextField(
                value = text,
                onValueChange = onTextChanged,
                placeholder = { Text("Paste contract text or pick a PDF/DOCX/saved document...") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = "${text.length} characters",
                style = MaterialTheme.typography.labelSmall,
                color = semantic.mutedText
            )
        }
    }
}

@Composable
private fun DiffCountBadge(
    label: String,
    count: Int,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(count.toString(), style = MaterialTheme.typography.titleMedium, fontFamily = JetBrainsMonoFontFamily, color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = LocalLexGuardColors.current.mutedText)
        }
    }
}

@Composable
private fun ClauseDiffCard(diff: ClauseDiffItem) {
    val semantic = LocalLexGuardColors.current
    val (badgeFg, badgeBg) = when (diff.status) {
        ClauseDiffStatus.ADDED -> semantic.lowRiskFg to semantic.lowRiskBg
        ClauseDiffStatus.REMOVED -> semantic.highRiskFg to semantic.highRiskBg
        ClauseDiffStatus.MODIFIED -> semantic.mediumRiskFg to semantic.mediumRiskBg
        ClauseDiffStatus.UNCHANGED -> semantic.mutedText to MaterialTheme.colorScheme.surfaceVariant
    }

    Card(
        modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(diff.category, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = diff.status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Text(diff.impactNote, style = MaterialTheme.typography.bodySmall, color = semantic.mutedText)
            if (!diff.textA.isNullOrBlank()) {
                Surface(
                    color = semantic.highRiskBg.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "- Version A: ${diff.textA}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            if (!diff.textB.isNullOrBlank()) {
                Surface(
                    color = semantic.lowRiskBg.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "+ Version B: ${diff.textB}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedDocumentPickerDialog(
    documents: List<DocumentAnalysis>,
    onDismiss: () -> Unit,
    onSelect: (DocumentAnalysis) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Select Document from Vault", color = MaterialTheme.colorScheme.primary) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(documents, key = { it.id }) { doc ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(doc) }
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(doc.fileName, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Text("${doc.fileType} • Risk ${doc.riskScore}/100", style = MaterialTheme.typography.labelSmall, color = LocalLexGuardColors.current.mutedText)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
