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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.i18n.AppStrings
import com.example.ui.components.LanguageSelectorChips
import com.example.ui.components.SampleAiNoticeBanner
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.HighRiskBg
import com.example.ui.theme.HighRiskBorder
import com.example.ui.theme.HighRiskRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LavenderBorder
import com.example.ui.theme.MediumRiskAmber
import com.example.ui.theme.MediumRiskBg
import com.example.ui.theme.MediumRiskBorder
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SoftAlabaster
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SubtlePurple
import com.example.ui.viewmodel.AnalyzeViewModel

@Composable
fun AnalyzeScreen(
    viewModel: AnalyzeViewModel,
    strings: AppStrings,
    onAnalysisComplete: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftAlabaster),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                Text(
                    text = strings.analyzeScreenTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = DeepNavy
                )
                Spacer(Modifier.height(8.dp))
                SampleAiNoticeBanner(message = strings.sampleAiNoticeBanner)
            }
        }

        // PDF & DOCX Upload Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = SoftLavender,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, LavenderBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = strings.uploadFileTitle,
                                tint = SubtlePurple,
                                modifier = Modifier.padding(8.dp).size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.uploadFileTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = DeepNavy
                            )
                            Text(
                                text = strings.uploadFileSubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = {
                            documentPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                    "text/plain"
                                )
                            )
                        },
                        enabled = !state.isExtracting && !state.isAnalyzing,
                        border = BorderStroke(1.dp, DeepNavy),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("analyze_pick_document_button")
                    ) {
                        if (state.isExtracting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = DeepNavy,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = strings.choosePdfDocxButton,
                                tint = DeepNavy,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(strings.choosePdfDocxButton, color = DeepNavy)
                    }

                    if (state.rawText.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = SoftAlabaster,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CrispBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Document loaded",
                                    tint = SubtlePurple,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${state.fileName} (${state.fileType}, ${state.pageCount}p • ${state.rawText.length} chars)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DeepNavy
                                )
                            }
                        }
                    }

                    if (state.warningMessage != null) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = MediumRiskBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MediumRiskBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.warningMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MediumRiskAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = state.fileName,
                        onValueChange = viewModel::onFileNameChanged,
                        label = { Text("Document Title") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analyze_filename_input")
                    )

                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = state.rawText,
                        onValueChange = viewModel::onRawTextChanged,
                        label = { Text(strings.pasteContractLabel) },
                        minLines = 6,
                        maxLines = 10,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("analyze_text_input")
                    )
                }
            }
        }

        // PII Masking Preview Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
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
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = strings.piiMaskingToggleTitle,
                                tint = SubtlePurple,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = strings.piiMaskingToggleTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DeepNavy
                                )
                                Text(
                                    text = strings.piiMaskingToggleDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SlateMuted
                                )
                            }
                        }
                        Switch(
                            checked = state.maskPiiEnabled,
                            onCheckedChange = viewModel::onMaskPiiToggled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PureWhite,
                                checkedTrackColor = SubtlePurple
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

        // Language Selection & Run Button
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = strings.analysisLanguageLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = DeepNavy
                    )
                    Spacer(Modifier.height(10.dp))
                    LanguageSelectorChips(
                        selectedLanguage = state.selectedLanguage,
                        onLanguageSelected = viewModel::onLanguageSelected
                    )

                    if (state.errorMessage != null) {
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = HighRiskBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, HighRiskBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.errorMessage.orEmpty(),
                                color = HighRiskRed,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    if (state.isAnalyzing) {
                        Spacer(Modifier.height(14.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = SubtlePurple,
                            trackColor = SoftLavender
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = strings.analyzingProgressLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = viewModel::runAnalysis,
                        enabled = !state.isAnalyzing && !state.isExtracting && state.rawText.trim().length >= 20,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = DeepNavy,
                            contentColor = PureWhite
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("analyze_run_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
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
private fun PiiCountChip(label: String, count: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = if (count > 0) SoftLavender else SoftAlabaster,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, if (count > 0) LavenderBorder else CrispBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                color = if (count > 0) SubtlePurple else SlateMuted
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = SlateMuted
            )
        }
    }
}
