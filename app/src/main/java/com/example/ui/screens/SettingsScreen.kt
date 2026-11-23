package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Api
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.i18n.AppStrings
import com.example.domain.model.UserProfile
import com.example.ui.components.LanguageSelectorChips
import com.example.ui.theme.CrispBorder
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.HighRiskBg
import com.example.ui.theme.HighRiskBorder
import com.example.ui.theme.HighRiskRed
import com.example.ui.theme.LowRiskBg
import com.example.ui.theme.LowRiskBorder
import com.example.ui.theme.LowRiskEmerald
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SlateMuted
import com.example.ui.theme.SoftAlabaster
import com.example.ui.theme.SubtlePurple
import com.example.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    user: UserProfile,
    strings: AppStrings
) {
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val maskPiiDefault by viewModel.maskPiiByDefault.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftAlabaster),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = DeepNavy,
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth()
            )
        }

        // Account Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Person, contentDescription = strings.accountSection, tint = DeepNavy)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.accountSection, style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(user.fullName, style = MaterialTheme.typography.titleLarge, color = DeepNavy)
                    Text(user.email, style = MaterialTheme.typography.bodyMedium, color = SlateMuted)
                    Text(user.organization, style = MaterialTheme.typography.bodySmall, color = SubtlePurple)
                }
            }
        }

        // Language Selection Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Language, contentDescription = strings.languageSection, tint = SubtlePurple)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.languageSection, style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                    }
                    Spacer(Modifier.height(12.dp))
                    LanguageSelectorChips(
                        selectedLanguage = selectedLanguage,
                        onLanguageSelected = viewModel::selectLanguage
                    )
                }
            }
        }

        // PII Masking Default Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Shield, contentDescription = strings.privacyMaskingSection, tint = SubtlePurple)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(strings.privacyMaskingSection, style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                            Text(strings.piiMaskingToggleDesc, style = MaterialTheme.typography.bodySmall, color = SlateMuted)
                        }
                    }
                    Switch(
                        checked = maskPiiDefault,
                        onCheckedChange = viewModel::setMaskPiiDefault,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureWhite,
                            checkedTrackColor = SubtlePurple
                        ),
                        modifier = Modifier.testTag("settings_pii_switch")
                    )
                }
            }
        }

        // Python FastAPI Backend Configuration Card
        item {
            Card(
                modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                border = BorderStroke(1.dp, CrispBorder),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Api, contentDescription = strings.backendArchitectureSection, tint = DeepNavy)
                        Spacer(Modifier.width(8.dp))
                        Text(strings.backendArchitectureSection, style = MaterialTheme.typography.titleMedium, color = DeepNavy)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Configure your Python FastAPI server base URL (endpoints: /health, /api/v1/documents/analyze, /api/v1/documents/{id}/qa). Leave blank to use local sample mode.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = uiState.fastApiUrlInput,
                        onValueChange = viewModel::onFastApiUrlChanged,
                        label = { Text(strings.fastApiUrlLabel) },
                        placeholder = { Text("https://api.lexguard.example.com") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_fastapi_url_input")
                    )

                    if (uiState.statusMessage != null) {
                        Spacer(Modifier.height(10.dp))
                        val ok = uiState.isConnectionSuccess == true
                        Surface(
                            color = if (ok) LowRiskBg else HighRiskBg,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (ok) LowRiskBorder else HighRiskBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = uiState.statusMessage.orEmpty(),
                                color = if (ok) LowRiskEmerald else HighRiskRed,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = viewModel::saveFastApiUrl,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_save_url_button")
                        ) {
                            Text(strings.saveConfigButton, color = DeepNavy)
                        }
                        Button(
                            onClick = viewModel::testFastApiConnection,
                            enabled = !uiState.isTestingConnection && uiState.fastApiUrlInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepNavy, contentColor = PureWhite),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_ping_button")
                        ) {
                            if (uiState.isTestingConnection) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = PureWhite, strokeWidth = 2.dp)
                            } else {
                                Text(strings.testConnectionButton)
                            }
                        }
                    }
                }
            }
        }

        // Sign Out Button
        item {
            OutlinedButton(
                onClick = viewModel::signOut,
                border = BorderStroke(1.dp, HighRiskBorder),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = HighRiskRed),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("settings_sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = strings.signOutButton,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(strings.signOutButton, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
