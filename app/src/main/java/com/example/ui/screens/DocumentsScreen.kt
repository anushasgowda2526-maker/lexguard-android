package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.i18n.AppStrings
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.DocumentAnalysisStatus
import com.example.domain.util.LegalDocumentValidator
import com.example.ui.components.RiskBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLexGuardColors
import com.example.ui.viewmodel.DocumentsFilter
import com.example.ui.viewmodel.DocumentsViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DocumentsScreen(
    viewModel: DocumentsViewModel,
    strings: AppStrings,
    onOpenDocument: (Long) -> Unit,
    onNavigateToAnalyze: () -> Unit = {},
    onOpenCompare: () -> Unit = {}
) {
    val documents by viewModel.filteredDocuments.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedFilter.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val semantic = LocalLexGuardColors.current
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var viewingDocument by remember { mutableStateOf<DocumentAnalysis?>(null) }
    var deletingDocument by remember { mutableStateOf<DocumentAnalysis?>(null) }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        uri?.let { viewModel.savePendingPdfToUri(context, it) }
    }

    LaunchedEffect(actionState.pendingDownloadFileName) {
        val fileName = actionState.pendingDownloadFileName
        if (fileName != null) {
            createPdfLauncher.launch(fileName)
            viewModel.consumePendingDownload()
        }
    }

    LaunchedEffect(actionState.completedAnalysisDocId) {
        val docId = actionState.completedAnalysisDocId
        if (docId != null) {
            viewModel.consumeCompletedAnalysis()
            onOpenDocument(docId)
        }
    }

    LaunchedEffect(actionState.feedbackMessage) {
        val msg = actionState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeFeedback()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("documents_list"),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                    Text(
                        text = strings.navHistory,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Uploaded PDF & DOCX files and linked risk reports.",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.mutedText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onNavigateToAnalyze,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("documents_upload_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = strings.startAnalysisButton,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(strings.startAnalysisButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = onOpenCompare,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("documents_compare_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.CompareArrows,
                                contentDescription = "Compare Contracts",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Compare", maxLines = 1)
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = viewModel::onSearchChanged,
                        placeholder = { Text(strings.searchPlaceholder) },
                        leadingIcon = {
                            Icon(Icons.Outlined.Search, contentDescription = strings.searchPlaceholder)
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("documents_search_input")
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val chipColors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                        val filterItems = listOf(
                            DocumentsFilter.ALL to strings.filterAll,
                            DocumentsFilter.ANALYZED to "Analyzed",
                            DocumentsFilter.UPLOADED to "Uploaded",
                            DocumentsFilter.HIGH to strings.riskHigh,
                            DocumentsFilter.MEDIUM to strings.riskMedium,
                            DocumentsFilter.LOW to strings.riskLow
                        )
                        filterItems.forEach { (filter, label) ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { viewModel.onFilterSelected(filter) },
                                label = { Text(label) },
                                colors = chipColors,
                                modifier = Modifier.testTag("filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (documents.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxWidth()
                            .testTag("documents_empty_state"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_empty_vault),
                                contentDescription = strings.noHistoryTitle,
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Fit
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = strings.noHistoryTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = strings.noHistoryDesc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = semantic.mutedText
                            )
                        }
                    }
                }
            } else {
                items(documents, key = { it.id }) { doc ->
                    DocumentVaultCard(
                        doc = doc,
                        strings = strings,
                        isAnalyzingThis = actionState.analyzingDocId == doc.id,
                        isExportingPdfThis = actionState.exportingPdfDocId == doc.id,
                        onOpenViewer = { viewingDocument = doc },
                        onAnalyze = { viewModel.analyzeDocument(doc.id) },
                        onViewReport = { onOpenDocument(doc.id) },
                        onDownloadPdf = { viewModel.requestPdfDownload(context, doc) },
                        onRequestDelete = { deletingDocument = doc },
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }

    viewingDocument?.let { doc ->
        DocumentPreviewDialog(
            doc = doc,
            onDismiss = { viewingDocument = null }
        )
    }

    deletingDocument?.let { doc ->
        AlertDialog(
            onDismissRequest = { deletingDocument = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text("Delete Document?", color = MaterialTheme.colorScheme.primary)
            },
            text = {
                Text(
                    text = "Remove \"${doc.fileName}\" and any linked analysis report from your workspace? This cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            dismissButton = {
                TextButton(onClick = { deletingDocument = null }) {
                    Text(strings.cancelButton)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteDocument(doc.id)
                        deletingDocument = null
                    },
                    modifier = Modifier.testTag("confirm_delete_doc_button")
                ) {
                    Text("Delete", color = semantic.highRiskFg, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DocumentVaultCard(
    doc: DocumentAnalysis,
    strings: AppStrings,
    isAnalyzingThis: Boolean,
    isExportingPdfThis: Boolean,
    onOpenViewer: () -> Unit,
    onAnalyze: () -> Unit,
    onViewReport: () -> Unit,
    onDownloadPdf: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalLexGuardColors.current
    val dateStr = remember(doc.createdAt) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(doc.createdAt))
    }
    val hasUsableText = doc.originalText.trim().length >= 20 || doc.maskedText.trim().length >= 20
    val canAnalyze = hasUsableText && (
        doc.analysisStatus == DocumentAnalysisStatus.UPLOADED ||
            doc.analysisStatus == DocumentAnalysisStatus.FAILED ||
            doc.analysisStatus == DocumentAnalysisStatus.ANALYZED ||
            doc.analysisStatus == DocumentAnalysisStatus.UNDETERMINED
        )
    val canViewReport = doc.isValidLegalDocument && (
        doc.analysisStatus == DocumentAnalysisStatus.ANALYZED ||
            doc.analysisStatus == DocumentAnalysisStatus.UNDETERMINED
        )
    val canDownloadPdf = doc.isEligibleForAnalytics

    Card(
        modifier = modifier.testTag("doc_card_${doc.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Description,
                            contentDescription = doc.fileType,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = doc.fileName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${doc.fileType} • ${doc.pageCount}p • $dateStr",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                IconButton(
                    onClick = onRequestDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("delete_doc_${doc.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = strings.deleteDocumentDesc,
                        tint = semantic.highRiskFg.copy(alpha = 0.85f)
                    )
                }
            }

            // Status chip + optional risk level badge (only for completed valid analyses)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnalysisStatusBadge(status = doc.analysisStatus)
                if (doc.isEligibleForAnalytics) {
                    RiskBadge(
                        level = doc.overallRiskLevel,
                        label = "${strings.riskLabel(doc.overallRiskLevel)} (${doc.riskScore}/100)"
                    )
                } else if (doc.analysisStatus == DocumentAnalysisStatus.UNDETERMINED) {
                    Surface(
                        color = semantic.mediumRiskBg,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, semantic.mediumRiskBorder)
                    ) {
                        Text(
                            text = LegalDocumentValidator.UNABLE_TO_DETERMINE,
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.mediumRiskFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            val noteText = doc.errorMessage?.takeIf { it.isNotBlank() } ?: doc.summary
            Text(
                text = noteText,
                style = MaterialTheme.typography.bodySmall,
                color = if (doc.analysisStatus == DocumentAnalysisStatus.NOT_LEGAL ||
                    doc.analysisStatus == DocumentAnalysisStatus.UNREADABLE ||
                    doc.analysisStatus == DocumentAnalysisStatus.FAILED
                ) {
                    semantic.highRiskFg
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenViewer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("doc_open_${doc.id}")
                ) {
                    Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open", style = MaterialTheme.typography.labelMedium)
                }

                if (canAnalyze) {
                    OutlinedButton(
                        onClick = onAnalyze,
                        enabled = !isAnalyzingThis,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("doc_analyze_${doc.id}")
                    ) {
                        if (isAnalyzingThis) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        } else {
                            Icon(
                                Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (doc.analysisStatus == DocumentAnalysisStatus.UPLOADED ||
                                doc.analysisStatus == DocumentAnalysisStatus.FAILED
                            ) {
                                "Analyze"
                            } else {
                                "Re-analyze"
                            },
                            color = MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                if (canViewReport) {
                    Button(
                        onClick = onViewReport,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("doc_report_${doc.id}")
                    ) {
                        Icon(Icons.Outlined.Assessment, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("View Report", style = MaterialTheme.typography.labelMedium)
                    }
                }

                if (canDownloadPdf) {
                    OutlinedButton(
                        onClick = onDownloadPdf,
                        enabled = !isExportingPdfThis,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("doc_pdf_${doc.id}")
                    ) {
                        if (isExportingPdfThis) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text("PDF", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalysisStatusBadge(status: DocumentAnalysisStatus) {
    val semantic = LocalLexGuardColors.current
    val (bg, border, fg) = when (status) {
        DocumentAnalysisStatus.ANALYZED -> Triple(semantic.lowRiskBg, semantic.lowRiskBorder, semantic.lowRiskFg)
        DocumentAnalysisStatus.UPLOADED -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.outline,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
        DocumentAnalysisStatus.UNDETERMINED -> Triple(semantic.mediumRiskBg, semantic.mediumRiskBorder, semantic.mediumRiskFg)
        DocumentAnalysisStatus.NOT_LEGAL,
        DocumentAnalysisStatus.UNREADABLE,
        DocumentAnalysisStatus.FAILED -> Triple(semantic.highRiskBg, semantic.highRiskBorder, semantic.highRiskFg)
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun DocumentPreviewDialog(
    doc: DocumentAnalysis,
    onDismiss: () -> Unit
) {
    val semantic = LocalLexGuardColors.current
    val previewText = (if (doc.piiMaskingEnabled) doc.maskedText else doc.originalText).ifBlank {
        doc.errorMessage ?: "No readable text could be extracted from this file."
    }
    val dateStr = remember(doc.createdAt) {
        SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US).format(Date(doc.createdAt))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = doc.fileName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${doc.fileType} • ${doc.pageCount}p • ${doc.analysisStatus.label} • $dateStr",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.mutedText
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (doc.documentType.isNotBlank()) {
                    Text(
                        text = "Category: ${doc.documentType}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = previewText,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("doc_viewer_close_button")
            ) {
                Text("Close")
            }
        }
    )
}
