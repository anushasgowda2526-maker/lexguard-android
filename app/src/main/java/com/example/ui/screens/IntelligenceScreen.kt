package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistAddCheck
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.model.CategoryCount
import com.example.domain.model.RiskTrendPoint
import com.example.ui.components.StatMetricCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLexGuardColors
import com.example.ui.viewmodel.IntelligenceViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntelligenceScreen(
    viewModel: IntelligenceViewModel,
    onBack: () -> Unit
) {
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val semantic = LocalLexGuardColors.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.primary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("intelligence_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                title = { Text("Legal Intelligence Dashboard") }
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
                Row(
                    modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatMetricCard(
                        label = "Avg Risk Score",
                        value = "${summary.averageRiskScore}",
                        icon = Icons.Outlined.Analytics,
                        accentColor = if (summary.averageRiskScore >= 60) semantic.highRiskFg else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        label = "Analyzed Docs",
                        value = summary.totalDocuments.toString(),
                        icon = Icons.Outlined.Description,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        label = "Open Deadlines",
                        value = summary.upcomingObligationsCount.toString(),
                        icon = Icons.Outlined.CalendarMonth,
                        accentColor = semantic.mediumRiskFg,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Historical Risk Trend Line Chart
            item {
                Card(
                    modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.BarChart, contentDescription = "Risk Trend", tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Historical Risk Trend",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        if (summary.riskTrend.isEmpty()) {
                            Text(
                                text = "Analyze documents to generate your historical risk trajectory.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.mutedText
                            )
                        } else {
                            RiskTrendLineChart(points = summary.riskTrend)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = summary.riskTrend.first().documentName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = summary.riskTrend.last().documentName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = semantic.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Frequent Risk Categories
            item {
                CategoryBreakdownCard(
                    title = "Most Frequent Risk Categories",
                    icon = Icons.Outlined.WarningAmber,
                    items = summary.frequentRiskCategories,
                    emptyText = "No risky clauses recorded across documents yet.",
                    barColor = semantic.highRiskFg
                )
            }

            // Common Missing Clauses
            item {
                CategoryBreakdownCard(
                    title = "Frequently Missing Protections",
                    icon = Icons.AutoMirrored.Outlined.PlaylistAddCheck,
                    items = summary.missingClauseStats,
                    emptyText = "Analyze documents to audit missing legal protections.",
                    barColor = semantic.mediumRiskFg
                )
            }

            // Document Category Summary
            item {
                CategoryBreakdownCard(
                    title = "Document Category Summary",
                    icon = Icons.Outlined.Description,
                    items = summary.documentTypeStats,
                    emptyText = "No classified documents in your vault yet.",
                    barColor = MaterialTheme.colorScheme.secondary
                )
            }
        }
    }
}

@Composable
private fun RiskTrendLineChart(points: List<RiskTrendPoint>) {
    val lineColor = MaterialTheme.colorScheme.secondary
    val dotColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outline

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
            ) {
                val padX = 16f
                val padY = 16f
                val chartW = (size.width - padX * 2).coerceAtLeast(1f)
                val chartH = (size.height - padY * 2).coerceAtLeast(1f)

                // Horizontal reference lines (0, 50, 100)
                listOf(0f, 0.5f, 1f).forEach { frac ->
                    val y = padY + chartH * frac
                    drawLine(
                        color = gridColor,
                        start = Offset(padX, y),
                        end = Offset(padX + chartW, y),
                        strokeWidth = 1.5f
                    )
                }

                val coords = points.mapIndexed { idx, pt ->
                    val x = if (points.size == 1) padX + chartW / 2f else padX + (idx.toFloat() / (points.size - 1)) * chartW
                    val y = padY + (1f - (pt.riskScore.coerceIn(0, 100) / 100f)) * chartH
                    Offset(x, y)
                }

                if (coords.size > 1) {
                    val path = Path().apply {
                        moveTo(coords.first().x, coords.first().y)
                        coords.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(
                        path = path,
                        color = lineColor,
                        style = Stroke(width = 5f, cap = StrokeCap.Round)
                    )
                }

                coords.forEach { offset ->
                    drawCircle(color = dotColor, radius = 8f, center = offset)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "0 (Low Risk)",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = LocalLexGuardColors.current.mutedText
                )
                Text(
                    text = "Latest: ${points.last().riskScore}/100",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "100 (High Risk)",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = LocalLexGuardColors.current.mutedText
                )
            }
        }
    }
}

@Composable
private fun CategoryBreakdownCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    items: List<CategoryCount>,
    emptyText: String,
    barColor: androidx.compose.ui.graphics.Color
) {
    val semantic = LocalLexGuardColors.current
    val maxCount = (items.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1)

    Card(
        modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = title, tint = barColor, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            }
            if (items.isEmpty()) {
                Text(emptyText, style = MaterialTheme.typography.bodySmall, color = semantic.mutedText)
            } else {
                items.forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = entry.category,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${entry.count}",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { (entry.count.toFloat() / maxCount.toFloat()).coerceIn(0.08f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }
    }
}
