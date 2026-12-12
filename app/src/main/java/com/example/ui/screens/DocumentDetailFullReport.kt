package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.domain.i18n.AppStrings
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel
import com.example.domain.util.TranslatedAnalysisReport
import com.example.domain.util.TranslatedContradiction
import com.example.domain.util.TranslatedMissingClause
import com.example.domain.util.TranslatedRiskFinding
import com.example.ui.components.RiskBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLexGuardColors

@Composable
internal fun SmartRiskExplanationDialog(
    finding: TranslatedRiskFinding,
    strings: AppStrings,
    onCopyAlternative: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val semantic = LocalLexGuardColors.current
    val clause = finding.sourceClause

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = finding.localizedTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                RiskBadge(level = clause.riskLevel, label = finding.localizedRiskLabel)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = strings.originalClauseLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (!finding.pageReference.isNullOrBlank()) {
                            Text(
                                text = finding.pageReference,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "\"${finding.originalExcerpt}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                PlainStepRow(strings.simpleMeaningLabel, finding.simpleMeaning)
                PlainStepRow(strings.whyRiskyLabel, "${finding.localizedExplanation} ${finding.whyItMatters}")
                PlainStepRow(strings.suggestedActionLabel, finding.localizedRecommendation)

                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = strings.saferWordingLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = finding.alternativeWordingSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.mutedText
                        )
                        Text(
                            text = "\"${finding.alternativeWording}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = finding.disclaimer,
                            style = MaterialTheme.typography.labelSmall,
                            color = semantic.mutedText
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onCopyAlternative(finding.alternativeWording) }) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(strings.copyWordingButton)
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("smart_explanation_close_button")
            ) {
                Text(strings.closeButton)
            }
        }
    )
}

@Composable
internal fun FullClausesReportTab(
    doc: DocumentAnalysis,
    report: TranslatedAnalysisReport,
    strings: AppStrings,
    onInspectClause: (RiskClause) -> Unit
) {
    val semantic = LocalLexGuardColors.current
    val activeText = if (doc.piiMaskingEnabled) doc.maskedText else doc.originalText

    val highlightedText = remember(activeText, doc.clauses, semantic) {
        buildAnnotatedString {
            append(activeText)
            doc.clauses.forEach { clause ->
                val start = clause.startOffset.coerceIn(0, activeText.length)
                val end = clause.endOffset.coerceIn(start, activeText.length)
                if (end > start) {
                    val bg = when (clause.riskLevel) {
                        RiskLevel.HIGH -> semantic.highRiskBg
                        RiskLevel.MEDIUM -> semantic.mediumRiskBg
                        RiskLevel.LOW -> semantic.lowRiskBg
                    }
                    val fg = when (clause.riskLevel) {
                        RiskLevel.HIGH -> semantic.highRiskFg
                        RiskLevel.MEDIUM -> semantic.mediumRiskFg
                        RiskLevel.LOW -> semantic.lowRiskFg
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
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = strings.highlightedDocumentTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = highlightedText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = strings.riskyClausesTitle,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()
            )
        }

        if (report.findings.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = strings.noRiskyFindingsDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = semantic.mutedText,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(report.findings) { finding ->
                Card(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                        .clickable { onInspectClause(finding.sourceClause) },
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
                                Text(
                                    text = finding.localizedTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val refSuffix = finding.pageReference?.let { " • $it" }.orEmpty()
                                Text(
                                    text = "${finding.localizedCategory} • ${finding.confidencePercent}% ${strings.pdfConfidenceShort}$refSuffix",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            RiskBadge(level = finding.sourceClause.riskLevel, label = finding.localizedRiskLabel)
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = strings.originalClauseLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "\"${finding.originalExcerpt}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        PlainStepRow(strings.simpleMeaningLabel, finding.simpleMeaning)
                        PlainStepRow(strings.whyRiskyLabel, "${finding.localizedExplanation} ${finding.whyItMatters}")
                        PlainStepRow(strings.suggestedActionLabel, finding.localizedRecommendation)
                    }
                }
            }
        }

        if (report.missingClauses.isNotEmpty()) {
            item {
                Text(
                    text = "${strings.missingClausesTitle} (${report.missingClauses.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()
                )
            }
            items(report.missingClauses, key = { it.source.id }) { missing ->
                MissingClauseTranslatedCard(missing = missing, strings = strings)
            }
        }
    }
}

@Composable
internal fun PlainStepRow(title: String, body: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun MissingClauseTranslatedCard(
    missing: TranslatedMissingClause,
    strings: AppStrings
) {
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
                Text(
                    text = missing.localizedTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                RiskBadge(level = missing.source.importance, label = missing.localizedImportanceLabel)
            }
            PlainStepRow(strings.whyRiskyLabel, "${missing.localizedProblem} ${missing.localizedWhyItMatters}")
            PlainStepRow(strings.suggestedActionLabel, missing.localizedAction)
        }
    }
}

@Composable
internal fun ContradictionsTab(
    report: TranslatedAnalysisReport,
    strings: AppStrings
) {
    val semantic = LocalLexGuardColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (report.contradictions.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = strings.noContradictionsTitle,
                            tint = semantic.lowRiskFg,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = strings.noContradictionsTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = strings.noContradictionsDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.mutedText
                        )
                    }
                }
            }
        } else {
            items(report.contradictions) { conflict ->
                TranslatedContradictionCard(conflict = conflict, strings = strings)
            }
        }
    }
}

@Composable
private fun TranslatedContradictionCard(conflict: TranslatedContradiction, strings: AppStrings) {
    val semantic = LocalLexGuardColors.current
    Card(
        modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, semantic.highRiskBorder),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = strings.contradictionsFoundTitle,
                        tint = semantic.highRiskFg,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = strings.contradictionsFoundTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.width(8.dp))
                RiskBadge(level = conflict.source.severity, label = conflict.localizedSeverityLabel)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = conflict.localizedDescription,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(strings.clauseALabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(conflict.originalClauseA, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                color = semantic.highRiskBg,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, semantic.highRiskBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(strings.clauseBLabel, style = MaterialTheme.typography.labelSmall, color = semantic.highRiskFg)
                    Text(conflict.originalClauseB, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
internal fun PiiMaskingTab(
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
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = strings.piiAuditTitle,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = strings.piiAuditTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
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
                            color = MaterialTheme.colorScheme.primary
                        )
                        Switch(
                            checked = showOriginal,
                            onCheckedChange = onToggleOriginal,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                                checkedTrackColor = MaterialTheme.colorScheme.secondary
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
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    text = if (showOriginal) doc.originalText else doc.maskedText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun PiiAuditStat(label: String, count: Int, modifier: Modifier = Modifier) {
    val semantic = LocalLexGuardColors.current
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(label, style = MaterialTheme.typography.labelSmall, color = semantic.mutedText)
        }
    }
}
