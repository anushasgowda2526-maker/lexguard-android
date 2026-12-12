package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.i18n.AppStrings
import com.example.domain.model.DashboardStats
import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.UserProfile
import com.example.ui.components.UserProfileAvatar
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalLexGuardColors
import com.example.ui.viewmodel.DashboardViewModel
import java.util.Calendar
import kotlin.math.roundToInt

internal fun timeBasedGreeting(hourOfDay: Int): String = when {
    hourOfDay < 12 -> "Good morning"
    hourOfDay < 17 -> "Good afternoon"
    else -> "Good evening"
}

private data class DashboardFeatureDestination(
    val id: String,
    val title: String,
    val keywords: String,
    val icon: ImageVector,
    val onNavigate: () -> Unit
)

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    user: UserProfile,
    strings: AppStrings,
    selectedDocument: DocumentAnalysis? = null,
    currentHourOfDay: Int = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) },
    onOpenProfile: () -> Unit,
    onOpenAnalyze: () -> Unit = {},
    onOpenDocuments: () -> Unit = {},
    onOpenAskLexGuard: (Long?) -> Unit,
    onOpenRiskAnalytics: () -> Unit,
    onOpenCompare: () -> Unit,
    onOpenClauseSearch: () -> Unit
) {
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val semantic = LocalLexGuardColors.current
    val greeting = remember(currentHourOfDay) { timeBasedGreeting(currentHourOfDay) }
    var featureSearchQuery by rememberSaveable { mutableStateOf("") }

    val searchableFeatures = remember(
        onOpenRiskAnalytics,
        onOpenCompare,
        onOpenClauseSearch,
        onOpenAnalyze,
        onOpenDocuments,
        onOpenProfile,
        selectedDocument?.id
    ) {
        listOf(
            DashboardFeatureDestination(
                id = "risk_analytics",
                title = "Risk Analytics",
                keywords = "risk analytics charts trends insights summary",
                icon = Icons.Outlined.Analytics,
                onNavigate = onOpenRiskAnalytics
            ),
            DashboardFeatureDestination(
                id = "contract_comparison",
                title = "Contract Comparison",
                keywords = "compare versions contract diff changes",
                icon = Icons.AutoMirrored.Outlined.CompareArrows,
                onNavigate = onOpenCompare
            ),
            DashboardFeatureDestination(
                id = "clause_similarity",
                title = "Clause Similarity Search",
                keywords = "clause similarity search liability indemnity",
                icon = Icons.Outlined.FindInPage,
                onNavigate = onOpenClauseSearch
            ),
            DashboardFeatureDestination(
                id = "document_analysis",
                title = "Document Analysis",
                keywords = "upload pdf docx scan ocr analyze",
                icon = Icons.Outlined.UploadFile,
                onNavigate = onOpenAnalyze
            ),
            DashboardFeatureDestination(
                id = "documents",
                title = "Documents",
                keywords = "documents vault files pdf reports",
                icon = Icons.Outlined.FolderOpen,
                onNavigate = onOpenDocuments
            ),
            DashboardFeatureDestination(
                id = "ask_lexguard",
                title = "Ask LexGuard",
                keywords = "ask question chat assistant legal qa",
                icon = Icons.Outlined.Forum,
                onNavigate = { onOpenAskLexGuard(selectedDocument?.id) }
            ),
            DashboardFeatureDestination(
                id = "profile",
                title = "Profile",
                keywords = "profile account settings password language theme",
                icon = Icons.Outlined.Person,
                onNavigate = onOpenProfile
            )
        )
    }

    val filteredFeatures = remember(featureSearchQuery, searchableFeatures) {
        val q = featureSearchQuery.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            searchableFeatures.filter { item ->
                item.title.contains(q, ignoreCase = true) ||
                    item.keywords.contains(q, ignoreCase = true)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("dashboard_list"),
        contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. TOP BRAND HEADER + PROFILE AVATAR
        item {
            Row(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("dashboard_brand_header"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = strings.appName,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = strings.appName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                UserProfileAvatar(
                    fullName = user.fullName,
                    photoPath = user.photoPath,
                    size = 48.dp,
                    onClick = onOpenProfile,
                    modifier = Modifier.testTag("dashboard_profile_avatar")
                )
            }
        }

        // 2. LARGE PERSONALIZED WELCOME GREETING
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("dashboard_welcome_section"),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.testTag("dashboard_greeting_text")
                )
                Text(
                    text = user.fullName,
                    fontSize = 28.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("dashboard_user_name")
                )
                Text(
                    text = "Your legal workspace is ready.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = semantic.mutedText
                )
            }
        }

        // 3. INTERACTIVE SEARCH BAR & ASK LEXGUARD TRIGGER
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = featureSearchQuery,
                    onValueChange = { featureSearchQuery = it },
                    placeholder = {
                        Text(
                            text = "Search features...",
                            color = semantic.mutedText
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search features",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    },
                    trailingIcon = {
                        if (featureSearchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { featureSearchQuery = "" },
                                modifier = Modifier.testTag("dashboard_search_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search",
                                    tint = semantic.mutedText
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.secondary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_feature_search_input")
                )

                if (featureSearchQuery.isNotBlank()) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_search_results_card"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        if (filteredFeatures.isEmpty()) {
                            Text(
                                text = "No matching features found.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.mutedText,
                                modifier = Modifier.padding(14.dp)
                            )
                        } else {
                            Column {
                                filteredFeatures.forEachIndexed { idx, feature ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clickable {
                                                featureSearchQuery = ""
                                                feature.onNavigate()
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp)
                                            .testTag("dashboard_search_result_${feature.id}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = feature.icon,
                                            contentDescription = feature.title,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = feature.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (idx < filteredFeatures.lastIndex) {
                                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                    }
                                }
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_ask_section"),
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
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Forum,
                                    contentDescription = "Ask LexGuard",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Ask LexGuard",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (selectedDocument != null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = selectedDocument.fileName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .widthIn(max = 160.dp)
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                            .testTag("dashboard_ask_context_badge")
                                    )
                                }
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onOpenAskLexGuard(selectedDocument?.id) }
                                .testTag("dashboard_ask_input_trigger")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Ask anything about your legal documents...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = semantic.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.Send,
                                    contentDescription = "Open Ask LexGuard chat",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 4. LEGAL INTELLIGENCE TOOLS (EXACTLY 3 ICON + NAME ONLY CARDS)
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("dashboard_tools_section"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Legal Intelligence Tools",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )

                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    if (maxWidth >= 320.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IntelligenceToolCard(
                                icon = Icons.Outlined.Analytics,
                                title = "Risk Analytics",
                                onClick = onOpenRiskAnalytics,
                                testTag = "tool_risk_analytics",
                                compactHorizontal = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            IntelligenceToolCard(
                                icon = Icons.AutoMirrored.Outlined.CompareArrows,
                                title = "Contract Comparison",
                                onClick = onOpenCompare,
                                testTag = "tool_contract_comparison",
                                compactHorizontal = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            IntelligenceToolCard(
                                icon = Icons.Outlined.FindInPage,
                                title = "Clause Similarity Search",
                                onClick = onOpenClauseSearch,
                                testTag = "tool_clause_similarity_search",
                                compactHorizontal = false,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            IntelligenceToolCard(
                                icon = Icons.Outlined.Analytics,
                                title = "Risk Analytics",
                                onClick = onOpenRiskAnalytics,
                                testTag = "tool_risk_analytics",
                                compactHorizontal = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            IntelligenceToolCard(
                                icon = Icons.AutoMirrored.Outlined.CompareArrows,
                                title = "Contract Comparison",
                                onClick = onOpenCompare,
                                testTag = "tool_contract_comparison",
                                compactHorizontal = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            IntelligenceToolCard(
                                icon = Icons.Outlined.FindInPage,
                                title = "Clause Similarity Search",
                                onClick = onOpenClauseSearch,
                                testTag = "tool_clause_similarity_search",
                                compactHorizontal = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // 5. IMPORTANT RISK SUMMARY
        item {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("dashboard_risk_summary_section"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Important Risk Summary",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryStatTile(
                        label = "Total Documents",
                        value = stats.totalDocuments.toString(),
                        icon = Icons.Outlined.Description,
                        accentColor = MaterialTheme.colorScheme.primary,
                        testTag = "summary_total_documents",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    SummaryStatTile(
                        label = "High-Risk Documents",
                        value = stats.highRiskDocuments.toString(),
                        icon = Icons.Outlined.Gavel,
                        accentColor = semantic.highRiskFg,
                        testTag = "summary_high_risk_documents",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    SummaryStatTile(
                        label = "Contradictions Detected",
                        value = stats.totalContradictions.toString(),
                        icon = Icons.Outlined.WarningAmber,
                        accentColor = semantic.mediumRiskFg,
                        testTag = "summary_contradictions_detected",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        // 6. PORTFOLIO RISK DISTRIBUTION
        item {
            PortfolioRiskDistributionCard(
                stats = stats,
                strings = strings,
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .testTag("dashboard_distribution_section")
            )
        }
    }
}

@Composable
private fun IntelligenceToolCard(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    testTag: String,
    compactHorizontal: Boolean,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp)
    ) {
        if (compactHorizontal) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SummaryStatTile(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val semantic = LocalLexGuardColors.current
    Card(
        modifier = modifier.testTag(testTag),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = semantic.mutedText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PortfolioRiskDistributionCard(
    stats: DashboardStats,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val semantic = LocalLexGuardColors.current
    val totalDocs = stats.totalDocuments

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Portfolio Risk Distribution",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )

            if (totalDocs == 0) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("distribution_empty_state")
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PieChart,
                            contentDescription = "No risk distribution data",
                            tint = semantic.mutedText,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "No analyzed documents yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Upload and analyze a PDF or DOCX contract in the Analysis tab to view Low, Medium, and High risk percentages.",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.mutedText
                        )
                    }
                }
            } else {
                val lowPct = ((stats.lowRiskDocuments * 100f) / totalDocs).roundToInt()
                val medPct = ((stats.mediumRiskDocuments * 100f) / totalDocs).roundToInt()
                val highPct = ((stats.highRiskDocuments * 100f) / totalDocs).roundToInt()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("distribution_chart_content"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    Box(
                        modifier = Modifier.size(116.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val lowColor = semantic.lowRiskFg
                        val medColor = semantic.mediumRiskFg
                        val highColor = semantic.highRiskFg
                        val trackColor = MaterialTheme.colorScheme.outline

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokePx = 18.dp.toPx()
                            val diameter = size.minDimension - strokePx
                            val topLeft = Offset(strokePx / 2f, strokePx / 2f)
                            val arcSize = Size(diameter, diameter)

                            drawArc(
                                color = trackColor,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx)
                            )

                            val segments = listOf(
                                stats.lowRiskDocuments to lowColor,
                                stats.mediumRiskDocuments to medColor,
                                stats.highRiskDocuments to highColor
                            ).filter { it.first > 0 }

                            var startAngle = -90f
                            segments.forEach { (count, color) ->
                                val sweep = (count.toFloat() / totalDocs.toFloat()) * 360f
                                drawArc(
                                    color = color,
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokePx, cap = StrokeCap.Butt)
                                )
                                startAngle += sweep
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$totalDocs",
                                style = MaterialTheme.typography.titleLarge,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = if (totalDocs == 1) "Doc" else "Docs",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.mutedText
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RiskTierRow(
                            label = strings.riskLow,
                            count = stats.lowRiskDocuments,
                            percent = lowPct,
                            color = semantic.lowRiskFg,
                            testTag = "distribution_low_row"
                        )
                        RiskTierRow(
                            label = strings.riskMedium,
                            count = stats.mediumRiskDocuments,
                            percent = medPct,
                            color = semantic.mediumRiskFg,
                            testTag = "distribution_medium_row"
                        )
                        RiskTierRow(
                            label = strings.riskHigh,
                            count = stats.highRiskDocuments,
                            percent = highPct,
                            color = semantic.highRiskFg,
                            testTag = "distribution_high_row"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RiskTierRow(
    label: String,
    count: Int,
    percent: Int,
    color: Color,
    testTag: String
) {
    val semantic = LocalLexGuardColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Text(
            text = "$percent% ($count)",
            style = MaterialTheme.typography.labelMedium,
            fontFamily = JetBrainsMonoFontFamily,
            color = semantic.mutedText
        )
    }
}
