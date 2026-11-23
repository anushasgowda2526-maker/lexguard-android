package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.domain.model.RiskLevel
import com.example.ui.components.DocumentSummaryCard
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.HighRiskRed
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SoftAlabaster
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SubtlePurple
import com.example.ui.viewmodel.HistoryViewModel

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    strings: AppStrings,
    onOpenDocument: (Long) -> Unit
) {
    val documents by viewModel.filteredDocuments.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.selectedRiskFilter.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftAlabaster),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                Text(
                    text = strings.historyTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = DeepNavy
                )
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
                        .background(PureWhite, RoundedCornerShape(14.dp))
                        .testTag("history_search_input")
                )
                Spacer(Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val chipColors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DeepNavy,
                        selectedLabelColor = PureWhite,
                        containerColor = PureWhite
                    )
                    FilterChip(
                        selected = selectedFilter == null,
                        onClick = { viewModel.onRiskFilterSelected(null) },
                        label = { Text(strings.filterAll) },
                        colors = chipColors,
                        modifier = Modifier.testTag("filter_all")
                    )
                    RiskLevel.entries.forEach { level ->
                        FilterChip(
                            selected = selectedFilter == level,
                            onClick = { viewModel.onRiskFilterSelected(level) },
                            label = { Text(strings.riskLabel(level)) },
                            colors = chipColors,
                            modifier = Modifier.testTag("filter_${level.name.lowercase()}")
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
                            contentDescription = strings.noHistoryTitle,
                            modifier = Modifier
                                .size(130.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Fit
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = strings.noHistoryTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepNavy
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = strings.noHistoryDesc,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SlateMuted
                        )
                    }
                }
            }
        } else {
            items(documents, key = { it.id }) { doc ->
                Box(modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()) {
                    DocumentSummaryCard(
                        document = doc,
                        strings = strings,
                        onClick = { onOpenDocument(doc.id) }
                    )
                    IconButton(
                        onClick = { viewModel.deleteDocument(doc.id) },
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .testTag("delete_doc_${doc.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = strings.deleteDocumentDesc,
                            tint = HighRiskRed.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }
    }
}
