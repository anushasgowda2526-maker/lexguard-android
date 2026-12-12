package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.i18n.AppStrings
import com.example.domain.model.ExtractionStatus
import com.example.ui.components.LanguageSelectorChips
import com.example.ui.components.SampleAiNoticeBanner
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLexGuardColors
import com.example.ui.viewmodel.AnalyzeUiState
import com.example.ui.viewmodel.AnalyzeViewModel

@Composable
fun AnalyzeScreen(
    viewModel: AnalyzeViewModel,
    strings: AppStrings,
    onAnalysisComplete: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val semantic = LocalLexGuardColors.current

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { viewModel.onDocumentPicked(context, it) }
    }

    LaunchedEffect(state.completedDocumentId) {
        val docId = state.completedDocumentId
        if (docId != null) {
            viewModel.consumeNavigation()
            onAnalysisComplete(docId)
        }
    }

    val currentStep = when {
        state.isAnalyzing || state.completedDocumentId != null -> 3
        state.rawText.trim().length >= 20 -> 2
        else -> 1
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                Text(
                    text = strings.analyzeScreenTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(10.dp))
                SimpleThreeStepIndicator(currentStep = currentStep)
                Spacer(Modifier.height(10.dp))
                SampleAiNoticeBanner(message = strings.ruleBasedNoticeBanner)
            }
        }

        // Step 1: Upload, Extraction Progress & Text Verification Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.UploadFile,
                                contentDescription = strings.uploadFileTitle,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.padding(8.dp).size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.uploadFileTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = strings.uploadFileSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.mutedText
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                documentPickerLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "text/plain",
                                        "image/jpeg",
                                        "image/png"
                                    )
                                )
                            },
                            enabled = !state.isExtracting && !state.isAnalyzing,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("analyze_pick_document_button")
                        ) {
                            if (state.isExtracting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(Modifier.width(8.dp))
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = strings.choosePdfDocxButton,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(strings.choosePdfDocxButton, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        }

                        if (state.canRetryExtraction && !state.isExtracting) {
                            TextButton(
                                onClick = { viewModel.retryExtraction(context) },
                                enabled = !state.isAnalyzing,
                                modifier = Modifier.testTag("analyze_retry_extraction_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = "Retry extraction",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Retry", color = MaterialTheme.colorScheme.secondary)
                            }
                        }

                        if ((state.rawText.isNotBlank() || state.fileName.isNotBlank()) && !state.isExtracting) {
                            TextButton(
                                onClick = viewModel::clearDocument,
                                enabled = !state.isAnalyzing,
                                modifier = Modifier.testTag("analyze_clear_document_button")
                            ) {
                                Text("Clear", color = semantic.mutedText)
                            }
                        }
                    }

                    if (state.isExtracting) {
                        val prog = state.extractionProgress
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (prog.status == ExtractionStatus.RUNNING_OCR) "Running OCR..." else "Extracting Document...",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    if (prog.totalPages > 0) {
                                        Text(
                                            text = "Page ${prog.currentPage} of ${prog.totalPages}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                if (prog.totalPages > 0) {
                                    LinearProgressIndicator(
                                        progress = { (prog.currentPage.toFloat() / prog.totalPages.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = MaterialTheme.colorScheme.secondary,
                                        trackColor = MaterialTheme.colorScheme.surface
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = MaterialTheme.colorScheme.secondary,
                                        trackColor = MaterialTheme.colorScheme.surface
                                    )
                                }
                                if (prog.message.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = prog.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = semantic.mutedText
                                    )
                                }
                            }
                        }
                    }

                    if (!state.isExtracting && state.extractionStatus != ExtractionStatus.IDLE) {
                        Spacer(Modifier.height(12.dp))
                        ExtractionStatusBanner(state = state)
                    }

                    if (state.warnings.isNotEmpty() || state.pageErrors.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = semantic.mediumRiskBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, semantic.mediumRiskBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = "Extraction warning",
                                        tint = semantic.mediumRiskFg,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Extraction & OCR Notices",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = semantic.mediumRiskFg
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                (state.warnings + state.pageErrors).forEach { msg ->
                                    Text(
                                        text = "• $msg",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = state.fileName,
                        onValueChange = viewModel::onFileNameChanged,
                        label = { Text("Document Title") },
                        placeholder = { Text("Upload a file or enter document title") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analyze_filename_input")
                    )

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Verify & Edit Extracted Text",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "${state.rawText.length} chars",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = semantic.mutedText,
                            modifier = Modifier.testTag("analyze_char_count")
                        )
                    }
                    Spacer(Modifier.height(6.dp))

                    OutlinedTextField(
                        value = state.rawText,
                        onValueChange = viewModel::onRawTextChanged,
                        label = { Text(strings.pasteContractLabel) },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analyze_text_input")
                    )
                }
            }
        }

        // Step 2: PII Masking Preview Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = strings.piiMaskingToggleTitle,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = strings.piiMaskingToggleTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = strings.piiMaskingToggleDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.mutedText
                                )
                            }
                        }
                        Switch(
                            checked = state.maskPiiEnabled,
                            onCheckedChange = viewModel::onMaskPiiToggled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                checkedTrackColor = MaterialTheme.colorScheme.secondary
                            ),
                            modifier = Modifier.testTag("analyze_pii_switch")
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PiiCountChip(strings.aadhaarLabel, state.maskingPreview.aadhaarCount, Modifier.weight(1f))
                        PiiCountChip(strings.panLabel, state.maskingPreview.panCount, Modifier.weight(1f))
                        PiiCountChip(strings.phoneLabel, state.maskingPreview.phoneCount, Modifier.weight(1f))
                        PiiCountChip(strings.emailShortLabel, state.maskingPreview.emailCount, Modifier.weight(1f))
                    }
                }
            }
        }

        // Step 2/3: Language Selection & Run Analysis Button
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = strings.analysisLanguageLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(10.dp))
                    LanguageSelectorChips(
                        selectedLanguage = state.selectedLanguage,
                        onLanguageSelected = viewModel::onLanguageSelected
                    )

                    if (state.errorMessage != null) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = semantic.highRiskBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, semantic.highRiskBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                color = semantic.highRiskFg,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (state.isAnalyzing) {
                        Spacer(Modifier.height(14.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.secondary,
                            trackColor = MaterialTheme.colorScheme.secondaryContainer
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = strings.analyzingProgressLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.mutedText
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = viewModel::runAnalysis,
                        enabled = !state.isAnalyzing && !state.isExtracting && state.rawText.trim().length >= 20,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("analyze_run_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = strings.runRiskAnalysisButton,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.runRiskAnalysisButton, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleThreeStepIndicator(currentStep: Int) {
    val steps = listOf("1. Select File", "2. Review & Analyze", "3. Plain Report")
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        steps.forEachIndexed { idx, label ->
            val stepNum = idx + 1
            val active = stepNum <= currentStep
            Surface(
                modifier = Modifier.weight(1f),
                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    1.dp,
                    if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                )
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else LocalLexGuardColors.current.mutedText,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ExtractionStatusBanner(state: AnalyzeUiState) {
    val semantic = LocalLexGuardColors.current
    val (bg, border, tint, icon, label) = when (state.extractionStatus) {
        ExtractionStatus.COMPLETED -> Tuple5(
            semantic.lowRiskBg, semantic.lowRiskBorder, semantic.lowRiskFg, Icons.Outlined.CheckCircle,
            if (state.ocrUsed) "Extracted via OCR" else "Digital Text Extracted"
        )
        ExtractionStatus.PARTIAL_SUCCESS -> Tuple5(
            semantic.mediumRiskBg, semantic.mediumRiskBorder, semantic.mediumRiskFg, Icons.Outlined.WarningAmber,
            "Partial Extraction (Verify Text)"
        )
        ExtractionStatus.SCANNED_NO_TEXT -> Tuple5(
            semantic.highRiskBg, semantic.highRiskBorder, semantic.highRiskFg, Icons.Outlined.ErrorOutline,
            "Scanned Document — No Text Found"
        )
        ExtractionStatus.EMPTY_DOCUMENT -> Tuple5(
            semantic.highRiskBg, semantic.highRiskBorder, semantic.highRiskFg, Icons.Outlined.ErrorOutline,
            "Empty Document"
        )
        ExtractionStatus.CORRUPTED_FILE -> Tuple5(
            semantic.highRiskBg, semantic.highRiskBorder, semantic.highRiskFg, Icons.Outlined.ErrorOutline,
            "Corrupted or Invalid File"
        )
        ExtractionStatus.PASSWORD_PROTECTED -> Tuple5(
            semantic.highRiskBg, semantic.highRiskBorder, semantic.highRiskFg, Icons.Outlined.Lock,
            "Password-Protected Document"
        )
        ExtractionStatus.UNSUPPORTED_FORMAT -> Tuple5(
            semantic.highRiskBg, semantic.highRiskBorder, semantic.highRiskFg, Icons.Outlined.ErrorOutline,
            "Unsupported File Format"
        )
        ExtractionStatus.SIZE_LIMIT_EXCEEDED -> Tuple5(
            semantic.highRiskBg, semantic.highRiskBorder, semantic.highRiskFg, Icons.Outlined.ErrorOutline,
            "File Exceeds 15 MB Limit"
        )
        ExtractionStatus.OCR_FAILED -> Tuple5(
            semantic.highRiskBg, semantic.highRiskBorder, semantic.highRiskFg, Icons.Outlined.ErrorOutline,
            "OCR Failed"
        )
        else -> return
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("analyze_extraction_status")
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    color = tint
                )
            }
            Spacer(Modifier.height(4.dp))
            val confStr = state.ocrConfidence?.let { " • OCR confidence ${(it * 100).toInt()}%" }.orEmpty()
            val engineStr = state.ocrEngineLabel?.let { " • $it" }.orEmpty()
            Text(
                text = "${state.fileName} (${state.fileType}, ${state.pageCount}p • ${state.rawText.length} chars$engineStr$confStr)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

private data class Tuple5<A, B, C, D, E>(val first: A, val second: B, val third: C, val fourth: D, val fifth: E)

@Composable
private fun PiiCountChip(label: String, count: Int, modifier: Modifier = Modifier) {
    val semantic = LocalLexGuardColors.current
    Surface(
        modifier = modifier,
        color = if (count > 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            if (count > 0) MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                color = if (count > 0) MaterialTheme.colorScheme.secondary else semantic.mutedText
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = semantic.mutedText
            )
        }
    }
}
