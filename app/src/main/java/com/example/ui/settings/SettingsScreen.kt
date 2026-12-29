package com.example.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.backup.BackupErrorReason
import com.example.backup.BackupManager
import com.example.data.repository.RestoreMode
import com.example.security.BiometricAuthHelper
import com.example.security.LockScope
import com.example.ui.theme.MediumPurpleButton
import com.example.ui.theme.VaultEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onLockAppNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val biometricAvailable = remember(context) { BiometricAuthHelper.isBiometricAvailable(context) }

    var showSetupLockDialog by remember { mutableStateOf(false) }
    var generatedCodeForSetup by remember { mutableStateOf("") }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showDisableLockDialog by remember { mutableStateOf(false) }

    var showExportDialog by remember { mutableStateOf(false) }
    var pendingExportPassword by remember { mutableStateOf<String?>(null) }
    var pendingImportUri by remember { mutableStateOf<Uri?>(null) }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BackupManager.BACKUP_MIME_TYPE)
    ) { destinationUri ->
        val password = pendingExportPassword
        pendingExportPassword = null
        if (destinationUri != null && password != null) {
            viewModel.exportBackup(
                contentResolver = context.contentResolver,
                destinationUri = destinationUri,
                password = password,
            )
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { sourceUri ->
        if (sourceUri != null) {
            viewModel.clearFeedback()
            pendingImportUri = sourceUri
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(color = colorScheme.background)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            colorScheme.primary.copy(alpha = 0.22f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.08f),
                        radius = size.minDimension * 0.72f,
                    ),
                    radius = size.minDimension * 0.72f,
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                )
            },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("settings_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.nav_back_cd),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = colorScheme.onBackground,
                    navigationIconContentColor = colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .testTag("settings_list"),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Status Feedback Banner
                item(key = "feedback_banner") {
                    AnimatedVisibility(
                        visible = uiState.feedback != null || uiState.isProcessingBackup,
                        enter = fadeIn(animationSpec = spring()),
                    ) {
                        if (uiState.isProcessingBackup) {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.dp,
                                        color = colorScheme.primary,
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_section_backup),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = colorScheme.onSurface,
                                    )
                                }
                            }
                        } else {
                            uiState.feedback?.let { feedback ->
                                SettingsFeedbackBanner(feedback = feedback)
                            }
                        }
                    }
                }

                // Section 1: App Lock & Biometric Security
                item(key = "lock_section") {
                    SectionLabel(text = stringResource(R.string.settings_section_lock))
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Enable / Disable App Lock
                        SettingsToggleCard(
                            icon = Icons.Filled.Lock,
                            iconTint = colorScheme.primary,
                            title = stringResource(R.string.settings_lock_enable_title),
                            description = stringResource(
                                if (uiState.lockConfig.isEnabled) {
                                    R.string.settings_lock_enabled_desc
                                } else {
                                    R.string.settings_lock_disabled_desc
                                }
                            ),
                            checked = uiState.lockConfig.isEnabled,
                            enabled = true,
                            switchTestTag = "app_lock_enable_switch",
                            onCheckedChange = { shouldEnable ->
                                viewModel.clearFeedback()
                                if (shouldEnable) {
                                    generatedCodeForSetup = viewModel.generateRecoveryCode()
                                    showSetupLockDialog = true
                                } else {
                                    showDisableLockDialog = true
                                }
                            },
                        )

                        if (uiState.lockConfig.isEnabled) {
                            // Lock Scope Selector
                            Card(
                                shape = MaterialTheme.shapes.medium,
                                colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer),
                                border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_lock_mode_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colorScheme.onSurface,
                                    )
                                    RestoreModeOptionCard(
                                        title = stringResource(R.string.settings_lock_mode_app_launch),
                                        description = stringResource(R.string.settings_lock_mode_app_launch_desc),
                                        selected = uiState.lockConfig.lockScope == LockScope.ON_APP_LAUNCH,
                                        isDestructive = false,
                                        enabled = true,
                                        testTag = "lock_mode_app_launch",
                                        onClick = { viewModel.setLockScope(LockScope.ON_APP_LAUNCH) },
                                    )
                                    RestoreModeOptionCard(
                                        title = stringResource(R.string.settings_lock_mode_credentials_only),
                                        description = stringResource(R.string.settings_lock_mode_credentials_only_desc),
                                        selected = uiState.lockConfig.lockScope == LockScope.CREDENTIALS_ONLY,
                                        isDestructive = false,
                                        enabled = true,
                                        testTag = "lock_mode_credentials_only",
                                        onClick = { viewModel.setLockScope(LockScope.CREDENTIALS_ONLY) },
                                    )
                                }
                            }

                            // Biometric Toggle
                            SettingsToggleCard(
                                icon = Icons.Filled.Fingerprint,
                                iconTint = colorScheme.secondary,
                                title = stringResource(R.string.settings_biometric_title),
                                description = stringResource(
                                    if (biometricAvailable) {
                                        R.string.settings_biometric_available_desc
                                    } else {
                                        R.string.settings_biometric_unavailable_desc
                                    }
                                ),
                                checked = uiState.lockConfig.biometricEnabled && biometricAvailable,
                                enabled = biometricAvailable,
                                switchTestTag = "biometric_enable_switch",
                                onCheckedChange = viewModel::setBiometricEnabled,
                            )

                            // Change Password Action
                            SettingsActionCard(
                                icon = Icons.Filled.Password,
                                iconTint = colorScheme.primary,
                                title = stringResource(R.string.settings_change_password_title),
                                description = stringResource(R.string.settings_change_password_desc),
                                enabled = true,
                                testTag = "change_lock_password_card",
                                onClick = {
                                    viewModel.clearFeedback()
                                    showChangePasswordDialog = true
                                },
                            )

                            // Lock Now button (when app-launch mode is active)
                            if (uiState.lockConfig.lockScope == LockScope.ON_APP_LAUNCH) {
                                SettingsActionCard(
                                    icon = Icons.Filled.Lock,
                                    iconTint = colorScheme.tertiary,
                                    title = stringResource(R.string.settings_lock_now_title),
                                    description = stringResource(R.string.settings_lock_now_desc),
                                    enabled = true,
                                    testTag = "lock_now_card",
                                    onClick = onLockAppNow,
                                )
                            }
                        }
                    }
                }

                // Section 2: Browser Preference (External Browser vs Internal Custom Tabs)
                item(key = "browser_section") {
                    SectionLabel(text = stringResource(R.string.settings_section_browser))
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleCard(
                        icon = Icons.Filled.OpenInBrowser,
                        iconTint = colorScheme.secondary,
                        title = stringResource(R.string.settings_custom_tabs_title),
                        description = stringResource(
                            if (uiState.useCustomTabs) {
                                R.string.settings_custom_tabs_enabled_desc
                            } else {
                                R.string.settings_custom_tabs_disabled_desc
                            }
                        ),
                        checked = uiState.useCustomTabs,
                        enabled = true,
                        switchTestTag = "custom_tabs_switch",
                        onCheckedChange = viewModel::setUseCustomTabs,
                    )
                }

                // Section 3: Encrypted Backup & Restore (SAF)
                item(key = "backup_section") {
                    SectionLabel(text = stringResource(R.string.settings_section_backup))
                    Spacer(modifier = Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EnhancedEncryption,
                                    contentDescription = null,
                                    tint = colorScheme.secondary,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = stringResource(R.string.settings_backup_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colorScheme.onPrimaryContainer,
                                )
                            }
                        }

                        SettingsActionCard(
                            icon = Icons.Filled.Upload,
                            iconTint = colorScheme.primary,
                            title = stringResource(R.string.settings_export_title),
                            description = stringResource(R.string.settings_export_desc, uiState.totalSiteCount),
                            enabled = !uiState.isProcessingBackup,
                            testTag = "export_backup_card",
                            onClick = {
                                viewModel.clearFeedback()
                                showExportDialog = true
                            },
                        )

                        SettingsActionCard(
                            icon = Icons.Filled.Download,
                            iconTint = colorScheme.secondary,
                            title = stringResource(R.string.settings_import_title),
                            description = stringResource(R.string.settings_import_desc),
                            enabled = !uiState.isProcessingBackup,
                            testTag = "import_backup_card",
                            onClick = {
                                viewModel.clearFeedback()
                                openBackupLauncher.launch(
                                    arrayOf(
                                        BackupManager.BACKUP_MIME_TYPE,
                                        "application/octet-stream",
                                        "*/*",
                                    )
                                )
                            },
                        )
                    }
                }

                // Section 4: Offline Security Guarantee
                item(key = "security_info") {
                    SectionLabel(text = stringResource(R.string.settings_section_security))
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(VaultEmerald.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CloudOff,
                                    contentDescription = null,
                                    tint = VaultEmerald,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(R.string.settings_offline_info_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.settings_offline_info_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSetupLockDialog) {
        SetupAppLockDialog(
            generatedRecoveryCode = generatedCodeForSetup,
            biometricAvailable = biometricAvailable,
            onDismiss = { showSetupLockDialog = false },
            onConfirmWithQuestion = { password, scope, bio, question, answer ->
                showSetupLockDialog = false
                viewModel.enableLockWithQuestion(password, scope, bio, question, answer)
            },
            onConfirmWithCode = { password, scope, bio, code ->
                showSetupLockDialog = false
                viewModel.enableLockWithRecoveryCode(password, scope, bio, code)
            },
        )
    }

    if (showChangePasswordDialog) {
        ChangeLockPasswordDialog(
            onDismiss = { showChangePasswordDialog = false },
            onChangePassword = viewModel::changeLockPassword,
        )
    }

    if (showDisableLockDialog) {
        DisableAppLockDialog(
            onDismiss = { showDisableLockDialog = false },
            onConfirmDisable = viewModel::disableLock,
        )
    }

    if (showExportDialog) {
        ExportBackupPasswordDialog(
            onDismiss = { showExportDialog = false },
            onPasswordConfirmed = { password ->
                showExportDialog = false
                pendingExportPassword = password
                createBackupLauncher.launch(viewModel.suggestedBackupFilename())
            },
        )
    }

    pendingImportUri?.let { sourceUri ->
        ImportBackupDialog(
            isProcessing = uiState.isProcessingBackup,
            errorFeedback = uiState.feedback as? SettingsFeedback.BackupFailure,
            onDismiss = {
                if (!uiState.isProcessingBackup) {
                    pendingImportUri = null
                }
            },
            onConfirmImport = { password, mode ->
                viewModel.importBackup(
                    contentResolver = context.contentResolver,
                    sourceUri = sourceUri,
                    password = password,
                    mode = mode,
                    onCompleted = { succeeded ->
                        if (succeeded) {
                            pendingImportUri = null
                        }
                    },
                )
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SettingsToggleCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean,
    switchTestTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(iconTint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            }

            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colorScheme.onBackground,
                    checkedTrackColor = MediumPurpleButton,
                    uncheckedThumbColor = colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = colorScheme.surfaceContainerHigh,
                ),
                modifier = Modifier.testTag(switchTestTag),
            )
        }
    }
}

@Composable
private fun SettingsActionCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    description: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(iconTint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsFeedbackBanner(feedback: SettingsFeedback) {
    val colorScheme = MaterialTheme.colorScheme
    val isSuccess = feedback !is SettingsFeedback.BackupFailure
    val accent = if (isSuccess) VaultEmerald else colorScheme.error
    val message = when (feedback) {
        is SettingsFeedback.ExportSuccess ->
            stringResource(R.string.backup_export_success, feedback.exportedCount)

        is SettingsFeedback.ImportSuccess -> when (feedback.mode) {
            RestoreMode.MERGE -> stringResource(
                R.string.backup_import_merge_success,
                feedback.importedCount,
                feedback.skippedDuplicates,
            )

            RestoreMode.REPLACE_ALL -> stringResource(
                R.string.backup_import_replace_success,
                feedback.importedCount,
            )
        }

        is SettingsFeedback.BackupFailure -> backupErrorMessage(feedback.reason)
        SettingsFeedback.LockEnabled -> stringResource(R.string.lock_enabled_success)
        SettingsFeedback.LockDisabled -> stringResource(R.string.lock_disabled_success)
        SettingsFeedback.PasswordChanged -> stringResource(R.string.lock_password_changed_success)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = accent.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("backup_feedback_banner"),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (isSuccess) Icons.Filled.CheckCircle else Icons.Filled.Error,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun backupErrorMessage(reason: BackupErrorReason): String {
    return when (reason) {
        BackupErrorReason.PASSWORD_TOO_SHORT -> stringResource(R.string.backup_error_password_short)
        BackupErrorReason.WRONG_PASSWORD -> stringResource(R.string.backup_error_wrong_password)
        BackupErrorReason.CORRUPTED_FILE -> stringResource(R.string.backup_error_corrupted_file)
        BackupErrorReason.FILE_TOO_LARGE -> stringResource(R.string.backup_error_file_too_large)
        BackupErrorReason.IO_ERROR -> stringResource(R.string.backup_error_io)
    }
}

@Composable
private fun ExportBackupPasswordDialog(
    onDismiss: () -> Unit,
    onPasswordConfirmed: (String) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorResId by remember { mutableStateOf<Int?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colorScheme.surface,
        unfocusedContainerColor = colorScheme.surface,
        focusedBorderColor = colorScheme.primary,
        unfocusedBorderColor = colorScheme.outline,
        focusedTextColor = colorScheme.onSurface,
        unfocusedTextColor = colorScheme.onSurface,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainer,
        titleContentColor = colorScheme.onSurface,
        textContentColor = colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.export_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.export_dialog_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorResId = null
                    },
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = colorScheme.primary)
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(
                                    if (showPassword) R.string.credentials_hide_password_cd else R.string.credentials_show_password_cd
                                ),
                                tint = colorScheme.secondary,
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_password_input"),
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorResId = null
                    },
                    label = { Text(stringResource(R.string.backup_password_confirm_label)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = colorScheme.primary)
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_password_confirm_input"),
                )

                errorResId?.let { err ->
                    Text(
                        text = stringResource(err),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when {
                        password.length < BackupManager.MIN_PASSWORD_LENGTH -> {
                            errorResId = R.string.backup_error_password_short
                        }

                        password != confirmPassword -> {
                            errorResId = R.string.backup_error_password_mismatch
                        }

                        else -> onPasswordConfirmed(password)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MediumPurpleButton,
                    contentColor = colorScheme.onBackground,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("export_dialog_confirm_button"),
            ) {
                Text(stringResource(R.string.export_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.delete_confirm_negative))
            }
        },
    )
}

@Composable
private fun ImportBackupDialog(
    isProcessing: Boolean,
    errorFeedback: SettingsFeedback.BackupFailure?,
    onDismiss: () -> Unit,
    onConfirmImport: (password: String, mode: RestoreMode) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var selectedMode by remember { mutableStateOf(RestoreMode.MERGE) }
    var localErrorResId by remember { mutableStateOf<Int?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colorScheme.surface,
        unfocusedContainerColor = colorScheme.surface,
        focusedBorderColor = colorScheme.primary,
        unfocusedBorderColor = colorScheme.outline,
        focusedTextColor = colorScheme.onSurface,
        unfocusedTextColor = colorScheme.onSurface,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainer,
        titleContentColor = colorScheme.onSurface,
        textContentColor = colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.import_dialog_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.import_dialog_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        localErrorResId = null
                    },
                    enabled = !isProcessing,
                    label = { Text(stringResource(R.string.backup_password_label)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = colorScheme.primary)
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = stringResource(
                                    if (showPassword) R.string.credentials_hide_password_cd else R.string.credentials_show_password_cd
                                ),
                                tint = colorScheme.secondary,
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_password_input"),
                )

                Text(
                    text = stringResource(R.string.import_mode_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.onSurface,
                )

                RestoreModeOptionCard(
                    title = stringResource(R.string.import_mode_merge_title),
                    description = stringResource(R.string.import_mode_merge_desc),
                    selected = selectedMode == RestoreMode.MERGE,
                    isDestructive = false,
                    enabled = !isProcessing,
                    testTag = "import_mode_merge",
                    onClick = { selectedMode = RestoreMode.MERGE },
                )

                RestoreModeOptionCard(
                    title = stringResource(R.string.import_mode_replace_title),
                    description = stringResource(R.string.import_mode_replace_desc),
                    selected = selectedMode == RestoreMode.REPLACE_ALL,
                    isDestructive = true,
                    enabled = !isProcessing,
                    testTag = "import_mode_replace",
                    onClick = { selectedMode = RestoreMode.REPLACE_ALL },
                )

                val displayError = localErrorResId?.let { stringResource(it) }
                    ?: errorFeedback?.let { backupErrorMessage(it.reason) }
                if (displayError != null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = displayError,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (password.isEmpty()) {
                        localErrorResId = R.string.backup_error_password_required
                    } else {
                        onConfirmImport(password, selectedMode)
                    }
                },
                enabled = !isProcessing,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedMode == RestoreMode.REPLACE_ALL) {
                        colorScheme.error
                    } else {
                        MediumPurpleButton
                    },
                    contentColor = if (selectedMode == RestoreMode.REPLACE_ALL) {
                        colorScheme.onError
                    } else {
                        colorScheme.onBackground
                    },
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("import_dialog_confirm_button"),
            ) {
                if (isProcessing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(stringResource(R.string.import_dialog_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isProcessing,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.delete_confirm_negative))
            }
        },
    )
}

@Composable
private fun RestoreModeOptionCard(
    title: String,
    description: String,
    selected: Boolean,
    isDestructive: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val borderColor = when {
        selected && isDestructive -> colorScheme.error
        selected -> colorScheme.primary
        else -> colorScheme.outline.copy(alpha = 0.55f)
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = if (selected) colorScheme.surfaceContainerHigh else colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                enabled = enabled,
                colors = RadioButtonDefaults.colors(
                    selectedColor = if (isDestructive) colorScheme.error else colorScheme.primary,
                    unselectedColor = colorScheme.onSurfaceVariant,
                ),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isDestructive && selected) colorScheme.error else colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
