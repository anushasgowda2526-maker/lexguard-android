package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.i18n.AppStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.Contradiction
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.QaMessage
import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel
import com.example.domain.model.UiState
import com.example.ui.components.RiskBadge
import com.example.ui.components.SampleAiNoticeBanner
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepPurpleText
import com.example.ui.theme.HighRiskBg
import com.example.ui.theme.HighRiskBorder
import com.example.ui.theme.HighRiskRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LavenderBorder
import com.example.ui.theme.LowRiskBg
import com.example.ui.theme.LowRiskEmerald
import com.example.ui.theme.MediumRiskAmber
import com.example.ui.theme.MediumRiskBg
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateBody
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SoftAlabaster
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SubtlePurple
import com.example.ui.viewmodel.DocumentDetailViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentDetailScreen(
    viewModel: DocumentDetailViewModel,
    strings: AppStrings,
    activeLanguage: AppLanguage,
    onBack: () -> Unit
) {
    val docState by viewModel.documentState.collectAsStateWithLifecycle()
    val actionState by viewModel.actionState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        uri?.let { viewModel.exportPdfToUri(context, it) }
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
            context.startActivity(Intent.createChooser(shareIntent, strings.sharePdfButton))
            viewModel.consumeShareUri()
        }
    }

    val loadedDoc = (docState as? UiState.Success)?.data

    Scaffold(
        containerColor = SoftAlabaster,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PureWhite,
                    titleContentColor = DeepNavy
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Navigate back",
                            tint = DeepNavy
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = loadedDoc?.fileName ?: "Document",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (loadedDoc != null) {
                            Text(
                                text = "${loadedDoc.fileType} • ${loadedDoc.pageCount}p • ${loadedDoc.riskScore}/100",
                                style = MaterialTheme.typography.bodySmall,
                                color = SlateMuted
                            )
                        }
                    }
                },
                actions = {
                    if (loadedDoc != null) {
                        IconButton(
                            onClick = {
                                val baseName = loadedDoc.fileName.substringBeforeLast('.')
                                createPdfLauncher.launch("${baseName}_LexGuard_Report.pdf")
                            },
                            enabled = !actionState.isExportingPdf,
                            modifier = Modifier.testTag("detail_save_pdf_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = strings.exportPdfButton,
                                tint = DeepNavy
                            )
                        }
                        IconButton(
                            onClick = { viewModel.prepareSharePdf(context) },
                            enabled = !actionState.isExportingPdf,
                            modifier = Modifier.testTag("detail_share_pdf_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = strings.sharePdfButton,
                                tint = SubtlePurple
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
                    CircularProgressIndicator(color = DeepNavy)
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
                        color = HighRiskRed,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }

            is UiState.Success -> {
                val doc = state.data
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = PureWhite,
                        contentColor = DeepNavy,
                        indicator = { tabPositions ->
                            TabRowDefaults.SecondaryIndicator(
                                modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                                color = SubtlePurple
                            )
                        }
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("${strings.tabOverviewClauses} (${doc.clauses.size})") },
                            modifier = Modifier.testTag("detail_tab_clauses")
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("${strings.tabContradictions} (${doc.contradictions.size})") },
                            modifier = Modifier.testTag("detail_tab_contradictions")
                        )
                        Tab(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            text = { Text("${strings.tabPiiMasking} (${doc.totalPiiMasked})") },
                            modifier = Modifier.testTag("detail_tab_pii")
                        )
                        Tab(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            text = { Text(strings.tabDocumentQa) },
                            modifier = Modifier.testTag("detail_tab_qa")
                        )
                    }

                    when (selectedTab) {
                        0 -> ClausesOverviewTab(
                            doc = doc,
                            strings = strings,
                            selectedClause = actionState.selectedClause,
                            onSelectClause = viewModel::selectClause
                        )

                        1 -> ContradictionsTab(
                            doc = doc,
                            strings = strings
                        )

                        2 -> PiiMaskingTab(
                            doc = doc,
                            strings = strings,
                            showOriginal = actionState.showUnmaskedText,
                            onToggleOriginal = viewModel::toggleShowUnmasked
                        )

                        3 -> DocumentQaTab(
                            doc = doc,
                            strings = strings,
                            draft = actionState.questionDraft,
                            isSending = actionState.isAskingQuestion,
                            activeLanguage = activeLanguage,
                            onDraftChanged = viewModel::onQuestionDraftChanged,
                            onSend = { overrideQ ->
                                viewModel.askQuestion(activeLanguage, overrideQ)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClausesOverviewTab(
    doc: DocumentAnalysis,
    strings: AppStrings,
    selectedClause: RiskClause?,
    onSelectClause: (RiskClause?) -> Unit
) {
    val activeText = if (doc.piiMaskingEnabled) doc.maskedText else doc.originalText
    val highlightedText = remember(activeText, doc.clauses) {
        buildAnnotatedString {
            append(activeText)
            doc.clauses.forEach { clause ->
                val start = clause.startOffset.coerceIn(0, activeText.length)
                val end = clause.endOffset.coerceIn(start, activeText.length)
                if (end > start) {
                    val bg = when (clause.riskLevel) {
                        RiskLevel.HIGH -> HighRiskBg
                        RiskLevel.MEDIUM -> MediumRiskBg
                        RiskLevel.LOW -> LowRiskBg
                    }
                    val fg = when (clause.riskLevel) {
                        RiskLevel.HIGH -> HighRiskRed
                        RiskLevel.MEDIUM -> MediumRiskAmber
                        RiskLevel.LOW -> LowRiskEmerald
                    }
                    addStyle(
                        style = SpanStyle(
                            background = bg,
                            color = fg,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = TextDecoration.Underline
                        ),
                        start = start,
                        end = end
                    )
                }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (doc.isSampleAi) {
            item {
                SampleAiNoticeBanner(
                    message = strings.sampleAiNoticeBanner,
                    modifier = Modifier.widthIn(max = 840.dp)
                )
            }
        }

        // Risk Score & Executive Summary Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = strings.overallRiskScoreLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = SlateMuted
                            )
                            Text(
                                text = "${doc.riskScore} / 100",
                                style = MaterialTheme.typography.displaySmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = DeepNavy
                            )
                        }
                        RiskBadge(
                            level = doc.overallRiskLevel,
                            label = strings.riskLabel(doc.overallRiskLevel)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = strings.executiveSummaryTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = DeepNavy
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = doc.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateBody
                    )
                }
            }
        }

        // Risky Clause Highlighted Document Viewer
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = strings.highlightedDocumentTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = DeepNavy
                    )
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = SoftAlabaster,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CrispBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = highlightedText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateBody,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }

        // Flagged Clauses List
        item {
            Text(
                text = strings.riskyClausesTitle,
                style = MaterialTheme.typography.titleLarge,
                color = DeepNavy,
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()
            )
        }

        items(doc.clauses) { clause ->
            val isSelected = selectedClause?.clauseTitle == clause.clauseTitle
            Card(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .clickable { onSelectClause(if (isSelected) null else clause) },
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) SubtlePurple else CrispBorder
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = clause.clauseTitle,
                                style = MaterialTheme.typography.titleMedium,
                                color = DeepNavy
                            )
                            Text(
                                text = clause.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = SubtlePurple
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        RiskBadge(
                            level = clause.riskLevel,
                            label = strings.riskLabel(clause.riskLevel)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = SoftAlabaster,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "\"${clause.clauseExcerpt}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = SlateMuted,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = clause.explanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateBody
                    )
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = SoftLavender,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, LavenderBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${strings.recommendationLabel}: ${clause.recommendation}",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepPurpleText,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContradictionsTab(
    doc: DocumentAnalysis,
    strings: AppStrings
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (doc.isSampleAi) {
            item {
                SampleAiNoticeBanner(
                    message = strings.sampleAiNoticeBanner,
                    modifier = Modifier.widthIn(max = 840.dp)
                )
            }
        }

        if (doc.contradictions.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, CrispBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = strings.noContradictionsTitle,
                            tint = LowRiskEmerald,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = strings.noContradictionsTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepNavy
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.noContradictionsDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted
                        )
                    }
                }
            }
        } else {
            items(doc.contradictions) { conflict ->
                ContradictionCard(conflict = conflict, strings = strings)
            }
        }
    }
}

@Composable
private fun ContradictionCard(conflict: Contradiction, strings: AppStrings) {
    Card(
        modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, HighRiskBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = strings.contradictionsFoundTitle,
                        tint = HighRiskRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = strings.contradictionsFoundTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = DeepNavy
                    )
                }
                RiskBadge(
                    level = conflict.severity,
                    label = strings.riskLabel(conflict.severity)
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = conflict.description,
                style = MaterialTheme.typography.bodyMedium,
                color = SlateBody
            )
            Spacer(Modifier.height(10.dp))
            Surface(
                color = SoftAlabaster,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, CrispBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(strings.clauseALabel, style = MaterialTheme.typography.labelSmall, color = DeepNavy)
                    Text(conflict.clauseA, style = MaterialTheme.typography.bodySmall, color = SlateBody)
                }
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                color = HighRiskBg,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, HighRiskBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(strings.clauseBLabel, style = MaterialTheme.typography.labelSmall, color = HighRiskRed)
                    Text(conflict.clauseB, style = MaterialTheme.typography.bodySmall, color = SlateBody)
                }
            }
        }
    }
}

@Composable
private fun PiiMaskingTab(
    doc: DocumentAnalysis,
    strings: AppStrings,
    showOriginal: Boolean,
    onToggleOriginal: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = strings.piiAuditTitle,
                            tint = SubtlePurple
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.piiAuditTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepNavy
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PiiAuditStat(strings.aadhaarLabel, doc.aadhaarCount, Modifier.weight(1f))
                        PiiAuditStat(strings.panLabel, doc.panCount, Modifier.weight(1f))
                        PiiAuditStat(strings.phoneLabel, doc.phoneCount, Modifier.weight(1f))
                        PiiAuditStat(strings.emailShortLabel, doc.emailCount, Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.showOriginalToggle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = DeepNavy
                        )
                        Switch(
                            checked = showOriginal,
                            onCheckedChange = onToggleOriginal,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = PureWhite,
                                checkedTrackColor = SubtlePurple
                            ),
                            modifier = Modifier.testTag("pii_show_original_switch")
                        )
                    }
                }
            }
        }

        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = if (showOriginal) doc.originalText else doc.maskedText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = SlateBody,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PiiAuditStat(label: String, count: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = SoftLavender,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, LavenderBorder)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                color = DeepPurpleText
            )
            Text(label, style = MaterialTheme.typography.labelSmall, color = SlateMuted)
        }
    }
}

@Composable
private fun DocumentQaTab(
    doc: DocumentAnalysis,
    strings: AppStrings,
    draft: String,
    isSending: Boolean,
    activeLanguage: AppLanguage,
    onDraftChanged: (String) -> Unit,
    onSend: (String?) -> Unit
) {
    val quickPrompts = remember(activeLanguage) {
        when (activeLanguage) {
            AppLanguage.EN -> listOf("What is the termination notice?", "Is liability capped?", "Which court has jurisdiction?")
            AppLanguage.KN -> listOf("ಒಪ್ಪಂದ ರದ್ದತಿ ನೋಟಿಸ್ ಅವಧಿ ಎಷ್ಟು?", "ಹೊಣೆಗಾರಿಕೆ ಮಿತಿ ಇದೆಯೇ?", "ನ್ಯಾಯವ್ಯಾಪ್ತಿ ಯಾವುದು?")
            AppLanguage.HI -> listOf("समाप्ति नोटिस अवधि क्या है?", "क्या देयता सीमित है?", "अधिकार क्षेत्र क्या है?")
            AppLanguage.TE -> listOf("రద్దు నోటీసు వ్యవధి ఎంత?", "బాధ్యత పరిమితి ఉందా?", "కోర్టు అధికార పరిధి ఏమిటి?")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                SampleAiNoticeBanner(
                    message = strings.sampleAiNoticeBanner,
                    modifier = Modifier.widthIn(max = 840.dp)
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPrompts.forEach { prompt ->
                        AssistChip(
                            onClick = { onSend(prompt) },
                            label = { Text(prompt, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            items(doc.qaMessages, key = { it.id }) { msg ->
                QaMessageBubble(message = msg)
            }

            if (isSending) {
                item {
                    Row(
                        modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Surface(
                            color = SoftLavender,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, LavenderBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = SubtlePurple
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Analyzing contract...", style = MaterialTheme.typography.bodySmall, color = DeepPurpleText)
                            }
                        }
                    }
                }
            }
        }

        Surface(
            color = PureWhite,
            border = BorderStroke(1.dp, CrispBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChanged,
                    placeholder = { Text(strings.askDocumentPlaceholder) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("qa_question_input")
                )
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = { onSend(null) },
                    enabled = draft.isNotBlank() && !isSending,
                    modifier = Modifier
                        .size(48.dp)
                        .background(DeepNavy, RoundedCornerShape(12.dp))
                        .testTag("qa_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = strings.sendQuestionDesc,
                        tint = PureWhite
                    )
                }
            }
        }
    }
}

@Composable
private fun QaMessageBubble(message: QaMessage) {
    Row(
        modifier = Modifier
            .widthIn(max = 840.dp)
            .fillMaxWidth(),
        horizontalArrangement = if (message.isUserMessage) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            color = if (message.isUserMessage) DeepNavy else PureWhite,
            shape = RoundedCornerShape(14.dp),
            border = if (message.isUserMessage) null else BorderStroke(1.dp, CrispBorder),
            modifier = Modifier.widthIn(max = 560.dp)
        ) {
            Text(
                text = message.text,
                color = if (message.isUserMessage) PureWhite else SlateBody,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}
