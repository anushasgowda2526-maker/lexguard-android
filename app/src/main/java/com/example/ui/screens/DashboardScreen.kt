package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.i18n.AppStrings
import com.example.domain.model.UserProfile
import com.example.ui.components.DocumentSummaryCard
import com.example.ui.components.LexGuardBrandHeader
import com.example.ui.components.RiskDistributionBar
import com.example.ui.components.StatMetricCard
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.HighRiskRed
import com.example.ui.theme.LavenderBorder
import com.example.ui.theme.MediumRiskAmber
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SoftAlabaster
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SubtlePurple
import com.example.ui.viewmodel.DashboardViewModel

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    user: UserProfile,
    strings: AppStrings,
    onNavigateToAnalyze: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onOpenDocument: (Long) -> Unit
) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val recentDocs by viewModel.recentDocuments.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftAlabaster),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LexGuardBrandHeader(
                        title = strings.dashboardWelcome,
                        subtitle = "${user.fullName} • ${user.organization}"
                    )
                }
            }
        }

        // Quick Upload Banner Card
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = DeepNavy),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = SubtlePurple.copy(alpha = 0.25f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SubtlePurple.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "PDF & DOCX • PII SHIELD",
                                style = MaterialTheme.typography.labelSmall,
                                color = PureWhite,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = strings.quickUploadTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        color = PureWhite
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = strings.quickUploadSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = PureWhite.copy(alpha = 0.8f)
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = onNavigateToAnalyze,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SubtlePurple,
                            contentColor = PureWhite
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("dashboard_upload_cta")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.UploadFile,
                            contentDescription = strings.startAnalysisButton,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.startAnalysisButton, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 2x2 Real Statistics Grid
        item {
            Column(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatMetricCard(
                        label = strings.statsTotalDocs,
                        value = stats.totalDocuments.toString(),
                        icon = Icons.Rounded.Description,
                        accentColor = DeepNavy,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        label = strings.statsHighRiskClauses,
                        value = stats.totalHighRiskClauses.toString(),
                        icon = Icons.Rounded.Gavel,
                        accentColor = HighRiskRed,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    StatMetricCard(
                        label = strings.statsContradictions,
                        value = stats.totalContradictions.toString(),
                        icon = Icons.Rounded.WarningAmber,
                        accentColor = MediumRiskAmber,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        label = strings.statsPiiMasked,
                        value = stats.totalPiiMasked.toString(),
                        icon = Icons.Rounded.Shield,
                        accentColor = SubtlePurple,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Portfolio Risk Distribution Card
        item {
            Card(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth(),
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
                        Text(
                            text = strings.riskDistributionTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepNavy
                        )
                        Surface(
                            color = SoftLavender,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, LavenderBorder)
                        ) {
                            Text(
                                text = "Avg ${stats.averageRiskScore}/100",
                                style = MaterialTheme.typography.labelSmall,
                                color = SubtlePurple,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    RiskDistributionBar(
                        highCount = stats.highRiskDocuments,
                        mediumCount = stats.mediumRiskDocuments,
                        lowCount = stats.lowRiskDocuments,
                        strings = strings
                    )
                }
            }
        }

        // Recent Documents Header
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.recentDocumentsTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = DeepNavy
                )
                if (recentDocs.isNotEmpty()) {
                    TextButton(
                        onClick = onNavigateToHistory,
                        modifier = Modifier.testTag("dashboard_view_all_button")
                    ) {
                        Text(strings.viewAllButton, color = SubtlePurple)
                    }
                }
            }
        }

        if (recentDocs.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = PureWhite),
                    border = BorderStroke(1.dp, CrispBorder),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_empty_vault),
                            contentDescription = strings.emptyDashboardTitle,
                            modifier = Modifier
                                .size(130.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = strings.emptyDashboardTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepNavy
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = strings.emptyDashboardDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted
                        )
                    }
                }
            }
        } else {
            items(recentDocs, key = { it.id }) { doc ->
                DocumentSummaryCard(
                    document = doc,
                    strings = strings,
                    onClick = { onOpenDocument(doc.id) },
                    modifier = Modifier.widthIn(max = 840.dp)
                )
            }
        }
    }
}
