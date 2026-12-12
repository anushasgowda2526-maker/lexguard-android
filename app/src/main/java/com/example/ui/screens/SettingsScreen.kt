package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.domain.i18n.AppStrings
import com.example.domain.model.AppLanguage
import com.example.domain.model.ThemeMode
import com.example.domain.model.UserProfile
import com.example.domain.util.DeadlineNotificationHelper
import com.example.ui.theme.LocalLexGuardColors
import com.example.ui.viewmodel.SettingsViewModel

private enum class MinimalSettingsDialog {
    NONE,
    EDIT_PROFILE,
    LANGUAGE,
    APPEARANCE,
    NOTIFICATIONS,
    PRIVACY,
    ABOUT_LEXGUARD,
    LOGOUT_CONFIRM
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    user: UserProfile,
    strings: AppStrings,
    onOpenDeveloperSettings: () -> Unit,
    onBack: () -> Unit = {}
) {
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val maskPiiDefault by viewModel.maskPiiByDefault.collectAsStateWithLifecycle()
    val notifyExpiry by viewModel.notifyExpiry.collectAsStateWithLifecycle()
    val notifyRenewal by viewModel.notifyRenewal.collectAsStateWithLifecycle()
    val notifyPayment by viewModel.notifyPayment.collectAsStateWithLifecycle()
    val reminderDaysBefore by viewModel.reminderDaysBefore.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val semantic = LocalLexGuardColors.current
    var activeDialog by remember { mutableStateOf(MinimalSettingsDialog.NONE) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.showFeedback("Notification permission denied. Reminders stay saved locally.", isError = true)
        }
    }

    fun requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !DeadlineNotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.primary
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                title = { Text(strings.settingsTitle) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("settings_list"),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (uiState.settingsFeedbackMessage != null) {
                item {
                    val isErr = uiState.isSettingsFeedbackError
                    Surface(
                        color = if (isErr) semantic.highRiskBg else semantic.lowRiskBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isErr) semantic.highRiskBorder else semantic.lowRiskBorder),
                        modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.settingsFeedbackMessage.orEmpty(),
                                color = if (isErr) semantic.highRiskFg else semantic.lowRiskFg,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = viewModel::consumeSettingsFeedback) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            // ONLY the 7 clean, minimal Settings options
            item {
                Card(
                    modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        // 1. Edit Profile
                        SettingsOptionRow(
                            icon = Icons.Outlined.Edit,
                            title = "Edit Profile",
                            subtitle = "${user.fullName} • ${user.organization}",
                            onClick = { activeDialog = MinimalSettingsDialog.EDIT_PROFILE },
                            testTag = "settings_edit_profile_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // 2. Language
                        SettingsOptionRow(
                            icon = Icons.Outlined.Language,
                            title = "Language",
                            subtitle = "${selectedLanguage.englishName} (${selectedLanguage.nativeLabel})",
                            onClick = { activeDialog = MinimalSettingsDialog.LANGUAGE },
                            testTag = "settings_language_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // 3. Appearance
                        SettingsOptionRow(
                            icon = Icons.Outlined.DarkMode,
                            title = "Appearance",
                            subtitle = themeMode.label,
                            onClick = { activeDialog = MinimalSettingsDialog.APPEARANCE },
                            testTag = "settings_appearance_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // 4. Notifications
                        val notifStatus = if (notifyExpiry || notifyRenewal || notifyPayment) {
                            "Enabled ($reminderDaysBefore day(s) before)"
                        } else {
                            "Muted"
                        }
                        SettingsOptionRow(
                            icon = Icons.Outlined.Notifications,
                            title = "Notifications",
                            subtitle = notifStatus,
                            onClick = { activeDialog = MinimalSettingsDialog.NOTIFICATIONS },
                            testTag = "settings_notifications_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // 5. Privacy
                        SettingsOptionRow(
                            icon = Icons.Outlined.Policy,
                            title = "Privacy",
                            subtitle = if (maskPiiDefault) "PII masking active" else "Document privacy & PII settings",
                            onClick = { activeDialog = MinimalSettingsDialog.PRIVACY },
                            testTag = "settings_privacy_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // 6. About LexGuard
                        SettingsOptionRow(
                            icon = Icons.Outlined.Info,
                            title = "About LexGuard",
                            subtitle = "Version ${BuildConfig.VERSION_NAME}",
                            onClick = { activeDialog = MinimalSettingsDialog.ABOUT_LEXGUARD },
                            testTag = "settings_about_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                        // 7. Logout
                        SettingsOptionRow(
                            icon = Icons.AutoMirrored.Outlined.Logout,
                            title = "Logout",
                            subtitle = "Sign out of ${user.email}",
                            isDestructive = true,
                            onClick = { activeDialog = MinimalSettingsDialog.LOGOUT_CONFIRM },
                            testTag = "settings_logout_row"
                        )
                    }
                }
            }
        }
    }

    when (activeDialog) {
        MinimalSettingsDialog.NONE -> Unit

        MinimalSettingsDialog.EDIT_PROFILE -> {
            EditProfileModal(
                initialName = user.fullName,
                initialOrganization = user.organization,
                strings = strings,
                isSaving = uiState.isUpdatingProfile,
                onDismiss = { activeDialog = MinimalSettingsDialog.NONE },
                onSave = { name, org ->
                    viewModel.updateProfile(user.id, name, org)
                    activeDialog = MinimalSettingsDialog.NONE
                }
            )
        }

        MinimalSettingsDialog.LANGUAGE -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MinimalSettingsDialog.NONE },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("Language", color = MaterialTheme.colorScheme.primary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            val selected = selectedLanguage == lang
                            Surface(
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectLanguage(lang)
                                        viewModel.selectDefaultAnalysisLanguage(lang)
                                        activeDialog = MinimalSettingsDialog.NONE
                                    }
                                    .testTag("language_option_${lang.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${lang.englishName} (${lang.nativeLabel})",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (selected) {
                                        Text(
                                            text = "Active",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = MinimalSettingsDialog.NONE }) {
                        Text("Close")
                    }
                }
            )
        }

        MinimalSettingsDialog.APPEARANCE -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MinimalSettingsDialog.NONE },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("Appearance", color = MaterialTheme.colorScheme.primary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = themeMode == mode
                            Surface(
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.setThemeMode(mode)
                                        activeDialog = MinimalSettingsDialog.NONE
                                    }
                                    .testTag("theme_chip_${mode.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (selected) {
                                        Text(
                                            text = "Active",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = MinimalSettingsDialog.NONE }) {
                        Text("Close")
                    }
                }
            )
        }

        MinimalSettingsDialog.NOTIFICATIONS -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MinimalSettingsDialog.NONE },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("Notifications", color = MaterialTheme.colorScheme.primary) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSwitchRow(
                            title = "Contract Expiry Alerts",
                            checked = notifyExpiry,
                            onCheckedChange = {
                                if (it) requestNotifPermissionIfNeeded()
                                viewModel.setNotifyExpiry(it)
                            }
                        )
                        SettingsSwitchRow(
                            title = "Renewal Notice Alerts",
                            checked = notifyRenewal,
                            onCheckedChange = {
                                if (it) requestNotifPermissionIfNeeded()
                                viewModel.setNotifyRenewal(it)
                            }
                        )
                        SettingsSwitchRow(
                            title = "Payment Deadline Alerts",
                            checked = notifyPayment,
                            onCheckedChange = {
                                if (it) requestNotifPermissionIfNeeded()
                                viewModel.setNotifyPayment(it)
                            }
                        )
                        Text(
                            text = "Remind me before due date",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 3, 7, 14).forEach { days ->
                                FilterChip(
                                    selected = reminderDaysBefore == days,
                                    onClick = { viewModel.setReminderDaysBefore(days) },
                                    label = { Text("${days}d") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = MinimalSettingsDialog.NONE }) {
                        Text("Done")
                    }
                }
            )
        }

        MinimalSettingsDialog.PRIVACY -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MinimalSettingsDialog.NONE },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("Privacy", color = MaterialTheme.colorScheme.primary) },
                text = {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SettingsSwitchRow(
                            title = "Mask Sensitive PII by Default",
                            checked = maskPiiDefault,
                            onCheckedChange = viewModel::setMaskPiiDefault
                        )
                        Text(
                            text = "LexGuard automatically redacts Aadhaar numbers, PAN cards, phone numbers, and email addresses before analyzing documents.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Your documents, analysis reports, and chat messages are stored privately per user account on this device with zero ad tracking.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = MinimalSettingsDialog.NONE }) {
                        Text("Close")
                    }
                }
            )
        }

        MinimalSettingsDialog.ABOUT_LEXGUARD -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MinimalSettingsDialog.NONE },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text("About LexGuard", color = MaterialTheme.colorScheme.primary) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "LexGuard v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Text(
                            text = "LexGuard is an AI-powered legal document analysis and assistant platform built to explain contracts in clear everyday language, highlight risks and contradictions, track deadlines, compare revisions, and mask sensitive PII.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Disclaimer: LexGuard provides automated review support for informational purposes and does not replace formal legal advice.",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.mutedText
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        TextButton(
                            onClick = {
                                activeDialog = MinimalSettingsDialog.NONE
                                onOpenDeveloperSettings()
                            },
                            modifier = Modifier.testTag("about_open_developer_settings")
                        ) {
                            Text("Backend Service Configuration", color = semantic.mutedText)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { activeDialog = MinimalSettingsDialog.NONE }) {
                        Text("Close")
                    }
                }
            )
        }

        MinimalSettingsDialog.LOGOUT_CONFIRM -> {
            AlertDialog(
                onDismissRequest = { activeDialog = MinimalSettingsDialog.NONE },
                containerColor = MaterialTheme.colorScheme.surface,
                title = { Text(strings.logoutConfirmTitle, color = MaterialTheme.colorScheme.primary) },
                text = { Text(strings.logoutConfirmMessage, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                dismissButton = {
                    TextButton(onClick = { activeDialog = MinimalSettingsDialog.NONE }) {
                        Text(strings.cancelButton)
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            activeDialog = MinimalSettingsDialog.NONE
                            viewModel.signOut()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = semantic.highRiskFg,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.testTag("confirm_logout_button")
                    ) {
                        Text("Logout")
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingsOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val semantic = LocalLexGuardColors.current
    val tint = if (isDestructive) semantic.highRiskFg else MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = tint
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.mutedText
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = semantic.mutedText
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

@Composable
private fun EditProfileModal(
    initialName: String,
    initialOrganization: String,
    strings: AppStrings,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var organization by remember(initialOrganization) { mutableStateOf(initialOrganization) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Edit Profile", color = MaterialTheme.colorScheme.primary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.fullNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = organization,
                    onValueChange = { organization = it },
                    label = { Text(strings.organizationLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancelButton) }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, organization) },
                enabled = !isSaving && name.trim().length >= 2,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(strings.saveButton)
            }
        }
    )
}
