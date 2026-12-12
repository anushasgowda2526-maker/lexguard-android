package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.i18n.AppStrings
import com.example.domain.i18n.LocalizedStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel
import com.example.domain.model.UiState
import com.example.domain.util.TranslatedAnalysisReport
import com.example.domain.util.VerifiedPdfReport
import com.example.ui.components.RiskBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLexGuardColors
import com.example.ui.theme.rememberReportFontFamily
import com.example.ui.viewmodel.DocumentDetailViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailScreen(
    viewModel: DocumentDetailViewModel,
    strings: AppStrings,
    onAskAboutDocument: (Long) -> Unit,
    onBack: () -> Unit
) {
    val docState by viewModel.documentState.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val reportLanguage by viewModel.reportLanguage.collectAsStateWithLifecycle()
    val translatedReport by viewModel.translatedReport.collectAsStateWithLifecycle()

    val reportStrings = remember(reportLanguage) { LocalizedStrings.get(reportLanguage) }
    val reportFontFamily = rememberReportFontFamily(reportLanguage)
    val baseTypography = MaterialTheme.typography
    val reportTypography = remember(baseTypography, reportFontFamily) {
        baseTypography.withReportFontFamily(reportFontFamily)
    }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    val semantic = LocalLexGuardColors.current

    var showFullReport by rememberSaveable { mutableStateOf(false) }
    var fullReportTab by rememberSaveable { mutableIntStateOf(0) }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        uri?.let { viewModel.savePendingPdfToUri(context, it) }
    }

    // Launch SAF file creation ONLY after the A4 PDF has been generated & verified
    LaunchedEffect(actionState.pendingDownloadFileName) {
        val verifiedFileName = actionState.pendingDownloadFileName
        if (verifiedFileName != null) {
            createPdfLauncher.launch(verifiedFileName)
            viewModel.consumePendingDownload()
        }
    }

    LaunchedEffect(actionState.feedbackMessage) {
        val msg = actionState.feedbackMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeFeedback()
        }
    }

    LaunchedEffect(actionState.shareUri) {
        val uri = actionState.shareUri
        if (uri != null) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, reportStrings.sharePdfButton))
            viewModel.consumeShareUri()
        }
    }

    val loadedDoc = (docState as? UiState.Success)?.data
    val activeReport = translatedReport

    MaterialTheme(
        colorScheme = MaterialTheme.colorScheme,
        typography = reportTypography,
        shapes = MaterialTheme.shapes
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.primary
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("detail_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Navigate back",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = loadedDoc?.fileName ?: reportStrings.analysisReportTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (loadedDoc != null) {
                                val scoreLabel = if (loadedDoc.riskScore >= 0) {
                                    "${loadedDoc.riskScore}/100"
                                } else {
                                    com.example.domain.util.LegalDocumentValidator.UNABLE_TO_DETERMINE
                                }
                                Text(
                                    text = "${loadedDoc.fileType} • ${loadedDoc.pageCount} ${reportStrings.pdfPagesUnit} • $scoreLabel",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.mutedText
                                )
                            }
                        }
                    },
                    actions = {
                        if (loadedDoc != null) {
                            IconButton(
                                onClick = { onAskAboutDocument(loadedDoc.id) },
                                modifier = Modifier.testTag("detail_ask_lexguard_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Forum,
                                    contentDescription = reportStrings.navAskLexGuard,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                            }
                            IconButton(
                                onClick = { viewModel.requestVerifiedPdfDownload(context) },
                                enabled = !actionState.isExportingPdf,
                                modifier = Modifier.testTag("detail_save_pdf_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PictureAsPdf,
                                    contentDescription = reportStrings.downloadPdfReportButton,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { viewModel.prepareSharePdf(context) },
                                enabled = !actionState.isExportingPdf,
                                modifier = Modifier.testTag("detail_share_pdf_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = reportStrings.sharePdfButton,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                )
            }
        ) { innerPadding ->
            when (val state = docState) {
                UiState.Idle, UiState.Loading -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.message,
                            color = semantic.highRiskFg,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

                is UiState.Success -> {
                    val doc = state.data
                    val report = activeReport ?: return@Scaffold
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        // Clearly visible 4-language selector bar above both Simple and Full report views
                        ReportLanguageSelectorBar(
                            selectedLanguage = reportLanguage,
                            label = reportStrings.reportLanguageLabel,
                            onSelectLanguage = viewModel::selectReportLanguage
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        if (!showFullReport) {
                            SimpleAnalysisReportView(
                                report = report,
                                strings = reportStrings,
                                isVerifyingPdf = actionState.isVerifyingPdf,
                                verifiedPdf = actionState.verifiedPdf?.takeIf { it.language == reportLanguage },
                                pdfVerificationError = actionState.pdfVerificationError,
                                onFindingClicked = { viewModel.selectClause(it) },
                                onDownloadPdfClicked = { viewModel.requestVerifiedPdfDownload(context) },
                                onViewFullReport = { showFullReport = true },
                                onAskLexGuard = { onAskAboutDocument(doc.id) },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            Column(modifier = Modifier.weight(1f)) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = reportStrings.fullAnalysisReportTitle,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            TextButton(
                                                onClick = { viewModel.requestVerifiedPdfDownload(context) },
                                                enabled = !actionState.isExportingPdf,
                                                modifier = Modifier.testTag("full_report_download_pdf_button")
                                            ) {
                                                Icon(
                                                    Icons.Outlined.Download,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(reportStrings.exportPdfButton)
                                            }
                                            TextButton(
                                                onClick = { showFullReport = false },
                                                modifier = Modifier.testTag("detail_back_to_simple_button")
                                            ) {
                                                Text(reportStrings.simpleSummaryButton)
                                            }
                                        }
                                    }
                                }

                                TabRow(
                                    selectedTabIndex = fullReportTab,
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.primary,
                                    indicator = { tabPositions ->
                                        TabRowDefaults.SecondaryIndicator(
                                            modifier = Modifier.tabIndicatorOffset(tabPositions[fullReportTab]),
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                ) {
                                    Tab(
                                        selected = fullReportTab == 0,
                                        onClick = { fullReportTab = 0 },
                                        text = { Text("${reportStrings.tabOverviewClauses} (${doc.clauses.size})", maxLines = 1) },
                                        modifier = Modifier.testTag("detail_tab_clauses")
                                    )
                                    Tab(
                                        selected = fullReportTab == 1,
                                        onClick = { fullReportTab = 1 },
                                        text = { Text("${reportStrings.tabContradictions} (${doc.contradictions.size})", maxLines = 1) },
                                        modifier = Modifier.testTag("detail_tab_contradictions")
                                    )
                                    Tab(
                                        selected = fullReportTab == 2,
                                        onClick = { fullReportTab = 2 },
                                        text = { Text("${reportStrings.tabPiiMasking} (${doc.totalPiiMasked})", maxLines = 1) },
                                        modifier = Modifier.testTag("detail_tab_pii")
                                    )
                                }

                                when (fullReportTab) {
                                    0 -> FullClausesReportTab(
                                        doc = doc,
                                        report = report,
                                        strings = reportStrings,
                                        onInspectClause = { viewModel.selectClause(it) }
                                    )
                                    1 -> ContradictionsTab(report = report, strings = reportStrings)
                                    2 -> PiiMaskingTab(
                                        doc = doc,
                                        strings = reportStrings,
                                        showOriginal = actionState.showUnmaskedText,
                                        onToggleOriginal = viewModel::toggleShowUnmasked
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Smart Risk Explanation Modal using translated finding + original contract excerpt
        val inspectedClause = actionState.selectedClause
        val inspectedFinding = remember(inspectedClause, activeReport) {
            inspectedClause?.let { target ->
                activeReport?.findings?.firstOrNull { it.sourceClause == target }
                    ?: activeReport?.findings?.firstOrNull {
                        it.sourceClause.clauseTitle == target.clauseTitle &&
                            it.sourceClause.startOffset == target.startOffset
                    }
            }
        }
        if (inspectedFinding != null) {
            SmartRiskExplanationDialog(
                finding = inspectedFinding,
                strings = reportStrings,
                onCopyAlternative = { wording ->
                    clipboard.setText(AnnotatedString(wording))
                    viewModel.selectClause(null)
                    coroutineScope.launch {
                        snackbarHostState.showSnackbar(reportStrings.copiedWordingMessage)
                    }
                },
                onDismiss = { viewModel.selectClause(null) }
            )
        }
    }
}

@Composable
private fun ReportLanguageSelectorBar(
    selectedLanguage: AppLanguage,
    label: String,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detail_language_selector")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Translate,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppLanguage.entries.forEach { lang ->
                    val isSelected = lang == selectedLanguage
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectLanguage(lang) },
                        label = {
                            Text(
                                text = lang.nativeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = MaterialTheme.colorScheme.outline,
                            selectedBorderColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("report_lang_${lang.code}")
                    )
                }
            }
        }
    }
}

@Composable
private fun SimpleAnalysisReportView(
    report: TranslatedAnalysisReport,
    strings: AppStrings,
    isVerifyingPdf: Boolean,
    verifiedPdf: VerifiedPdfReport?,
    pdfVerificationError: String?,
    onFindingClicked: (RiskClause) -> Unit,
    onDownloadPdfClicked: () -> Unit,
    onViewFullReport: () -> Unit,
    onAskLexGuard: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semantic = LocalLexGuardColors.current

    val importantFindings = remember(report.findings) {
        report.findings
            .sortedWith(
                compareByDescending<com.example.domain.util.TranslatedRiskFinding> { it.sourceClause.riskLevel.weight }
                    .thenBy { it.sourceClause.startOffset }
            )
            .distinctBy { "${it.sourceClause.category}_${it.sourceClause.clauseTitle}" }
            .take(5)
    }

    val importantMissing = remember(report.missingClauses) {
        report.missingClauses
            .filter { it.source.importance != RiskLevel.LOW }
            .take(4)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("simple_report_list"),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // A. Overall Risk Score
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("simple_report_risk_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.overallRiskScoreLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = semantic.mutedText
                            )
                            Text(
                                text = if (report.riskScore >= 0) {
                                    "${report.riskScore} / 100"
                                } else {
                                    report.localizedRiskLevelLabel
                                },
                                style = if (report.riskScore >= 0) {
                                    MaterialTheme.typography.displaySmall
                                } else {
                                    MaterialTheme.typography.headlineSmall
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = report.localizedDocumentCategory,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        RiskBadge(
                            level = report.overallRiskLevel,
                            label = report.localizedRiskLevelLabel
                        )
                    }
                    Text(
                        text = report.localizedScoreExplanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // B. Prominent Verified PDF Export Card
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("pdf_export_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onDownloadPdfClicked,
                        enabled = !isVerifyingPdf,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("detail_download_pdf_button")
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isVerifyingPdf) strings.verifyingPdfLabel else strings.downloadPdfReportButton,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isVerifyingPdf) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    if (verifiedPdf != null) {
                        Surface(
                            color = semantic.lowRiskBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, semantic.lowRiskBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pdf_verified_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Verified,
                                    contentDescription = strings.pdfVerifiedBadge,
                                    tint = semantic.lowRiskFg,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = strings.pdfVerifiedBadge,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = semantic.lowRiskFg
                                    )
                                    Text(
                                        text = "${verifiedPdf.pageCount} ${strings.pdfPagesUnit} • ${verifiedPdf.language.nativeLabel} • A4",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (pdfVerificationError != null) {
                        Text(
                            text = pdfVerificationError,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.highRiskFg
                        )
                    }
                }
            }
        }

        // C. Important Risk Findings
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("simple_report_findings_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.importantFindingsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (importantFindings.isEmpty()) {
                        Text(
                            text = strings.noRiskyFindingsDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.mutedText
                        )
                    } else {
                        Text(
                            text = strings.tapFindingHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.mutedText
                        )
                        importantFindings.forEachIndexed { idx, finding ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onFindingClicked(finding.sourceClause) }
                                    .testTag("simple_finding_item_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = finding.localizedTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            RiskBadge(
                                                level = finding.sourceClause.riskLevel,
                                                label = finding.localizedRiskLabel
                                            )
                                        }
                                        if (!finding.pageReference.isNullOrBlank()) {
                                            Text(
                                                text = finding.pageReference,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.secondary,
                                                modifier = Modifier.testTag("simple_finding_page_ref_$idx")
                                            )
                                        }
                                        Text(
                                            text = finding.simpleMeaning,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${strings.originalClauseLabel}: \"${finding.originalExcerpt}\"",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semantic.mutedText,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                                        contentDescription = strings.simpleMeaningLabel,
                                        tint = semantic.mutedText
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // D. Important Contradictions (shown prominently when detected)
        if (report.contradictions.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                        .testTag("simple_report_contradictions_card"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, semantic.highRiskBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = strings.contradictionsFoundTitle,
                                tint = semantic.highRiskFg,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "${strings.contradictionsFoundTitle} (${report.contradictions.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        report.contradictions.forEachIndexed { idx, conflict ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = conflict.localizedDescription,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    RiskBadge(
                                        level = conflict.source.severity,
                                        label = conflict.localizedSeverityLabel
                                    )
                                }
                                Text(
                                    text = "${strings.clauseALabel}: \"${conflict.originalClauseA}\"",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.mutedText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${strings.clauseBLabel}: \"${conflict.originalClauseB}\"",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.highRiskFg,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (idx < report.contradictions.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
            }
        }

        // E. Practical Recommendations
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("simple_report_checklist_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.practicalRecommendationsTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    report.practicalRecommendations.forEach { step ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TaskAlt,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp).padding(top = 2.dp)
                            )
                            Text(
                                text = step,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // F. Missing Clauses
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("simple_report_missing_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = strings.missingClausesTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (importantMissing.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = strings.missingClausesTitle,
                                tint = semantic.lowRiskFg,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = strings.essentialClausesCoveredDesc,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        importantMissing.forEachIndexed { idx, missing ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = missing.localizedTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    RiskBadge(
                                        level = missing.source.importance,
                                        label = missing.localizedImportanceLabel
                                    )
                                }
                                Text(
                                    text = "${missing.localizedProblem} ${missing.localizedWhyItMatters}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (idx < importantMissing.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            }
                        }
                    }
                }
            }
        }

        // G. Document Summary
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("simple_report_summary_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.documentSummaryTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = report.localizedSummary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // H. Secondary Actions: Ask LexGuard & View Full Report
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAskLexGuard,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("simple_report_ask_button")
                ) {
                    Icon(Icons.Outlined.Forum, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.navAskLexGuard, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onViewFullReport,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("detail_toggle_full_report_button")
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.viewFullReportButton, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun Typography.withReportFontFamily(fontFamily: FontFamily): Typography {
    return copy(
        displaySmall = displaySmall.copy(fontFamily = fontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = fontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = fontFamily),
        titleLarge = titleLarge.copy(fontFamily = fontFamily),
        titleMedium = titleMedium.copy(fontFamily = fontFamily),
        titleSmall = titleSmall.copy(fontFamily = fontFamily),
        bodyLarge = bodyLarge.copy(fontFamily = fontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = fontFamily),
        bodySmall = bodySmall.copy(fontFamily = fontFamily),
        labelLarge = labelLarge.copy(fontFamily = fontFamily),
        labelMedium = labelMedium.copy(fontFamily = fontFamily),
        labelSmall = labelSmall.copy(fontFamily = fontFamily)
    )
}
