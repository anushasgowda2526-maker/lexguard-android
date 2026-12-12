package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.i18n.AppStrings
import com.example.domain.model.UserProfile
import com.example.ui.components.UserProfileAvatar
import com.example.ui.theme.LocalLexGuardColors
import com.example.ui.viewmodel.ProfileViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class ProfileDialog {
    NONE,
    EDIT_PROFILE,
    CHANGE_PASSWORD,
    LOGOUT_CONFIRM,
    DELETE_ACCOUNT,
    LANGUAGE,
    APPEARANCE,
    SECURITY_PRIVACY,
    HELP_SUPPORT,
    TERMS,
    REPORT_PROBLEM
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    user: UserProfile,
    strings: AppStrings,
    onBack: (() -> Unit)? = null
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val maskPiiDefault by viewModel.maskPiiByDefault.collectAsStateWithLifecycle()
    val biometricLockEnabled by viewModel.biometricLockEnabled.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val semantic = LocalLexGuardColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    var activeDialog by remember { mutableStateOf(ProfileDialog.NONE) }

    val joiningDate = remember(user.createdAt) {
        SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(user.createdAt))
    }

    val openDialog: (ProfileDialog) -> Unit = { dialog ->
        snackbarHostState.currentSnackbarData?.dismiss()
        viewModel.consumeFeedback()
        activeDialog = dialog
    }

    // Zero-permission Android Photo Picker per Google Play policy
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.updatePhoto(context, it) }
    }

    LaunchedEffect(state.actionSuccessSignal) {
        if (state.actionSuccessSignal > 0 && activeDialog in setOf(
                ProfileDialog.EDIT_PROFILE,
                ProfileDialog.CHANGE_PASSWORD,
                ProfileDialog.REPORT_PROBLEM
            )
        ) {
            activeDialog = ProfileDialog.NONE
        }
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage
        if (msg != null && !state.isError) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeFeedback()
        }
    }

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
                    if (onBack != null) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("profile_back_button")) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                title = { Text(strings.navProfile) }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .testTag("profile_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 84.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top Profile Information Header (non-clickable info: photo, name, email, joining date)
            item {
                Card(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .testTag("profile_header_card"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        UserProfileAvatar(
                            fullName = user.fullName,
                            photoPath = user.photoPath,
                            size = 88.dp,
                            modifier = Modifier.testTag("profile_avatar_large")
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = user.fullName,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("profile_header_name")
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = user.email,
                            style = MaterialTheme.typography.bodyMedium,
                            color = semantic.mutedText,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("profile_header_email")
                        )
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.testTag("profile_joining_date_info")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CalendarToday,
                                    contentDescription = "Joined date",
                                    tint = semantic.mutedText,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Joined $joiningDate",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // ACCOUNT
            item {
                ProfileSectionGroup(title = "ACCOUNT") {
                    ProfileOptionRow(
                        icon = Icons.Outlined.Edit,
                        title = "Edit Profile",
                        subtitle = "${user.fullName} • ${user.organization}",
                        onClick = { openDialog(ProfileDialog.EDIT_PROFILE) },
                        testTag = "profile_row_edit_profile"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileOptionRow(
                        icon = Icons.Outlined.LockReset,
                        title = "Change Password",
                        subtitle = "Update your account password",
                        onClick = { openDialog(ProfileDialog.CHANGE_PASSWORD) },
                        testTag = "profile_row_change_password"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileOptionRow(
                        icon = Icons.AutoMirrored.Outlined.Logout,
                        title = "Log Out",
                        subtitle = "Sign out of this device",
                        onClick = { openDialog(ProfileDialog.LOGOUT_CONFIRM) },
                        testTag = "profile_row_logout"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileOptionRow(
                        icon = Icons.Outlined.DeleteForever,
                        title = "Delete Account",
                        subtitle = "Permanently remove account and legal data",
                        isDestructive = true,
                        onClick = { openDialog(ProfileDialog.DELETE_ACCOUNT) },
                        testTag = "profile_row_delete_account"
                    )
                }
            }

            // PREFERENCES
            item {
                ProfileSectionGroup(title = "PREFERENCES") {
                    ProfileOptionRow(
                        icon = Icons.Outlined.Language,
                        title = "Language Preference",
                        subtitle = "${selectedLanguage.englishName} (${selectedLanguage.nativeLabel})",
                        onClick = { openDialog(ProfileDialog.LANGUAGE) },
                        testTag = "profile_row_language"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileOptionRow(
                        icon = Icons.Outlined.DarkMode,
                        title = "Appearance",
                        subtitle = themeMode.label,
                        onClick = { openDialog(ProfileDialog.APPEARANCE) },
                        testTag = "profile_row_appearance"
                    )
                }
            }

            // SUPPORT & INFORMATION
            item {
                ProfileSectionGroup(title = "SUPPORT & INFORMATION") {
                    ProfileOptionRow(
                        icon = Icons.Outlined.VerifiedUser,
                        title = "Security & Privacy",
                        subtitle = if (maskPiiDefault) "PII protection active" else "Privacy & device lock",
                        onClick = { openDialog(ProfileDialog.SECURITY_PRIVACY) },
                        testTag = "profile_row_security_privacy"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileOptionRow(
                        icon = Icons.AutoMirrored.Outlined.HelpOutline,
                        title = "Help & Support",
                        subtitle = "FAQs and support contact",
                        onClick = { openDialog(ProfileDialog.HELP_SUPPORT) },
                        testTag = "profile_row_help_support"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileOptionRow(
                        icon = Icons.Outlined.Description,
                        title = "Terms & Conditions",
                        subtitle = "Usage terms and legal disclaimer",
                        onClick = { openDialog(ProfileDialog.TERMS) },
                        testTag = "profile_row_terms"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    ProfileOptionRow(
                        icon = Icons.Outlined.ReportProblem,
                        title = "Report a Problem",
                        subtitle = "Send feedback or report an issue",
                        onClick = { openDialog(ProfileDialog.REPORT_PROBLEM) },
                        testTag = "profile_row_report_problem"
                    )
                }
            }
        }
    }

    val dialogError = if (state.isError) state.feedbackMessage else null

    when (activeDialog) {
        ProfileDialog.NONE -> Unit

        ProfileDialog.EDIT_PROFILE -> EditProfileAccountDialog(
            user = user,
            strings = strings,
            isSaving = state.isSaving,
            onPickPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onRemovePhoto = viewModel::removePhoto,
            onSave = viewModel::saveProfile,
            onDismiss = {
                viewModel.consumeFeedback()
                activeDialog = ProfileDialog.NONE
            }
        )

        ProfileDialog.CHANGE_PASSWORD -> ChangePasswordDialog(
            isSaving = state.isSaving,
            errorMessage = dialogError,
            onSave = viewModel::changePassword,
            onDismiss = {
                viewModel.consumeFeedback()
                activeDialog = ProfileDialog.NONE
            }
        )

        ProfileDialog.LOGOUT_CONFIRM -> LogoutConfirmDialog(
            userEmail = user.email,
            strings = strings,
            onConfirmLogout = {
                activeDialog = ProfileDialog.NONE
                viewModel.logout()
            },
            onDismiss = { activeDialog = ProfileDialog.NONE }
        )

        ProfileDialog.DELETE_ACCOUNT -> DeleteAccountDialog(
            userEmail = user.email,
            isSaving = state.isSaving,
            errorMessage = dialogError,
            onConfirmDelete = viewModel::deleteAccount,
            onDismiss = {
                viewModel.consumeFeedback()
                activeDialog = ProfileDialog.NONE
            }
        )

        ProfileDialog.LANGUAGE -> LanguagePreferenceDialog(
            selectedLanguage = selectedLanguage,
            onSelectLanguage = viewModel::selectLanguage,
            onDismiss = { activeDialog = ProfileDialog.NONE }
        )

        ProfileDialog.APPEARANCE -> AppearanceDialog(
            selectedTheme = themeMode,
            onSelectTheme = viewModel::setThemeMode,
            onDismiss = { activeDialog = ProfileDialog.NONE }
        )

        ProfileDialog.SECURITY_PRIVACY -> SecurityAndPrivacyDialog(
            maskPiiDefault = maskPiiDefault,
            biometricLockEnabled = biometricLockEnabled,
            onToggleMaskPii = viewModel::setMaskPiiDefault,
            onToggleBiometricLock = { enabled -> viewModel.setBiometricLock(context, enabled) },
            onDismiss = { activeDialog = ProfileDialog.NONE }
        )

        ProfileDialog.HELP_SUPPORT -> HelpAndSupportDialog(
            onDismiss = { activeDialog = ProfileDialog.NONE }
        )

        ProfileDialog.TERMS -> TermsAndConditionsDialog(
            onDismiss = { activeDialog = ProfileDialog.NONE }
        )

        ProfileDialog.REPORT_PROBLEM -> ReportProblemDialog(
            errorMessage = dialogError,
            onSubmit = viewModel::submitProblemReport,
            onDismiss = {
                viewModel.consumeFeedback()
                activeDialog = ProfileDialog.NONE
            }
        )
    }
}

@Composable
private fun ProfileSectionGroup(
    title: String,
    content: @Composable () -> Unit
) {
    val semantic = LocalLexGuardColors.current
    Column(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = semantic.mutedText,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(vertical = 2.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun ProfileOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isDestructive: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    val semantic = LocalLexGuardColors.current
    val tint = if (isDestructive) semantic.highRiskFg else MaterialTheme.colorScheme.primary
    val badgeBg = if (isDestructive) semantic.highRiskBg else MaterialTheme.colorScheme.secondaryContainer
    val iconTint = if (isDestructive) semantic.highRiskFg else MaterialTheme.colorScheme.secondary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            tint = semantic.mutedText,
            modifier = Modifier.size(20.dp)
        )
    }
}
