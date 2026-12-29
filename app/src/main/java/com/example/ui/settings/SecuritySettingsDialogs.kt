package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.DataStoreAppLockRepository
import com.example.security.LockScope
import com.example.security.RecoveryMethod
import com.example.ui.theme.MediumPurpleButton
import com.example.ui.theme.VaultEmerald
import com.example.util.SiteActions

@Composable
fun SetupAppLockDialog(
    generatedRecoveryCode: String,
    biometricAvailable: Boolean,
    onDismiss: () -> Unit,
    onConfirmWithQuestion: (
        password: String,
        scope: LockScope,
        biometricEnabled: Boolean,
        question: String,
        answer: String,
    ) -> Unit,
    onConfirmWithCode: (
        password: String,
        scope: LockScope,
        biometricEnabled: Boolean,
        recoveryCode: String,
    ) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var selectedScope by remember { mutableStateOf(LockScope.ON_APP_LAUNCH) }
    var selectedRecovery by remember { mutableStateOf(RecoveryMethod.SECURITY_QUESTION) }
    var securityQuestion by remember { mutableStateOf("") }
    var securityAnswer by remember { mutableStateOf("") }
    var codeSavedChecked by remember { mutableStateOf(false) }
    var codeCopied by remember { mutableStateOf(false) }
    var errorResId by remember { mutableStateOf<Int?>(null) }

    val presetQuestions = listOf(
        stringResource(R.string.preset_q1),
        stringResource(R.string.preset_q2),
        stringResource(R.string.preset_q3),
    )

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colorScheme.surface,
        unfocusedContainerColor = colorScheme.surface,
        focusedBorderColor = colorScheme.primary,
        unfocusedBorderColor = colorScheme.outline,
        focusedTextColor = colorScheme.onSurface,
        unfocusedTextColor = colorScheme.onSurface,
    )

    val codeClipLabel = stringResource(R.string.recovery_method_code)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainer,
        titleContentColor = colorScheme.onSurface,
        textContentColor = colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.setup_lock_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.setup_lock_step1_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorResId = null
                    },
                    label = { Text(stringResource(R.string.setup_lock_new_password)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = colorScheme.primary)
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
                        .testTag("setup_lock_password_input"),
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorResId = null
                    },
                    label = { Text(stringResource(R.string.setup_lock_confirm_password)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = colorScheme.primary)
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("setup_lock_confirm_input"),
                )

                // Lock Scope Selector
                Text(
                    text = stringResource(R.string.settings_lock_mode_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LockChoiceChip(
                        label = stringResource(R.string.settings_lock_mode_app_launch),
                        selected = selectedScope == LockScope.ON_APP_LAUNCH,
                        onClick = { selectedScope = LockScope.ON_APP_LAUNCH },
                        modifier = Modifier.weight(1f),
                    )
                    LockChoiceChip(
                        label = stringResource(R.string.settings_lock_mode_credentials_only),
                        selected = selectedScope == LockScope.CREDENTIALS_ONLY,
                        onClick = { selectedScope = LockScope.CREDENTIALS_ONLY },
                        modifier = Modifier.weight(1f),
                    )
                }

                // Offline Recovery Method Section
                Text(
                    text = stringResource(R.string.setup_lock_recovery_header),
                    style = MaterialTheme.typography.labelLarge,
                    color = colorScheme.primary,
                )
                Text(
                    text = stringResource(R.string.setup_lock_recovery_desc),
                    style = MaterialTheme.typography.bodyMedium,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LockChoiceChip(
                        label = stringResource(R.string.recovery_method_question),
                        selected = selectedRecovery == RecoveryMethod.SECURITY_QUESTION,
                        onClick = {
                            selectedRecovery = RecoveryMethod.SECURITY_QUESTION
                            errorResId = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recovery_choice_question"),
                    )
                    LockChoiceChip(
                        label = stringResource(R.string.recovery_method_code),
                        selected = selectedRecovery == RecoveryMethod.RECOVERY_CODE,
                        onClick = {
                            selectedRecovery = RecoveryMethod.RECOVERY_CODE
                            errorResId = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("recovery_choice_code"),
                    )
                }

                if (selectedRecovery == RecoveryMethod.SECURITY_QUESTION) {
                    LazyRow(
                        contentPadding = PaddingValues(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(presetQuestions) { preset ->
                            FilterChip(
                                selected = securityQuestion == preset,
                                onClick = {
                                    securityQuestion = preset
                                    errorResId = null
                                },
                                label = { Text(preset, style = MaterialTheme.typography.labelMedium) },
                                shape = CircleShape,
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MediumPurpleButton,
                                    selectedLabelColor = colorScheme.onBackground,
                                    containerColor = colorScheme.surface,
                                    labelColor = colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = securityQuestion,
                        onValueChange = {
                            securityQuestion = it
                            errorResId = null
                        },
                        label = { Text(stringResource(R.string.recovery_question_label)) },
                        placeholder = { Text(stringResource(R.string.recovery_question_placeholder)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_security_question_input"),
                    )

                    OutlinedTextField(
                        value = securityAnswer,
                        onValueChange = {
                            securityAnswer = it
                            errorResId = null
                        },
                        label = { Text(stringResource(R.string.recovery_answer_label)) },
                        placeholder = { Text(stringResource(R.string.recovery_answer_placeholder)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_security_answer_input"),
                    )
                } else {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = colorScheme.primaryContainer.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = stringResource(R.string.recovery_code_banner_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = stringResource(R.string.recovery_code_banner_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = colorScheme.surface,
                                    border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.6f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = generatedRecoveryCode,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colorScheme.secondary,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp, horizontal = 8.dp)
                                            .testTag("generated_recovery_code_text"),
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    if (SiteActions.copyToClipboard(
                                            context = context,
                                            label = codeClipLabel,
                                            value = generatedRecoveryCode,
                                            isSensitive = true,
                                        )
                                    ) {
                                        codeCopied = true
                                    }
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (codeCopied) VaultEmerald else colorScheme.secondary,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("copy_recovery_code_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    tint = if (codeCopied) VaultEmerald else colorScheme.secondary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(
                                        if (codeCopied) R.string.recovery_code_copied else R.string.recovery_code_copy_button
                                    ),
                                    color = if (codeCopied) VaultEmerald else colorScheme.secondary,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable {
                                codeSavedChecked = !codeSavedChecked
                                errorResId = null
                            }
                            .padding(vertical = 4.dp)
                            .testTag("recovery_code_ack_checkbox"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = codeSavedChecked,
                            onCheckedChange = {
                                codeSavedChecked = it
                                errorResId = null
                            },
                            colors = CheckboxDefaults.colors(checkedColor = MediumPurpleButton),
                        )
                        Text(
                            text = stringResource(R.string.recovery_code_saved_checkbox),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurface,
                        )
                    }
                }

                errorResId?.let { err ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(err),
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
                    when {
                        password.length < DataStoreAppLockRepository.MIN_PASSWORD_LENGTH -> {
                            errorResId = R.string.lock_error_pin_short
                        }

                        password != confirmPassword -> {
                            errorResId = R.string.lock_error_pin_mismatch
                        }

                        selectedRecovery == RecoveryMethod.SECURITY_QUESTION &&
                            (securityQuestion.isBlank() || securityAnswer.isBlank()) -> {
                            errorResId = R.string.lock_error_question_required
                        }

                        selectedRecovery == RecoveryMethod.RECOVERY_CODE && !codeSavedChecked -> {
                            errorResId = R.string.lock_error_code_ack_required
                        }

                        selectedRecovery == RecoveryMethod.SECURITY_QUESTION -> {
                            onConfirmWithQuestion(
                                password,
                                selectedScope,
                                biometricAvailable,
                                securityQuestion.trim(),
                                securityAnswer,
                            )
                        }

                        else -> {
                            onConfirmWithCode(
                                password,
                                selectedScope,
                                biometricAvailable,
                                generatedRecoveryCode,
                            )
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MediumPurpleButton,
                    contentColor = colorScheme.onBackground,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("setup_lock_confirm_button"),
            ) {
                Text(stringResource(R.string.setup_lock_confirm_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.lock_cancel_button))
            }
        },
    )
}

@Composable
fun ChangeLockPasswordDialog(
    onDismiss: () -> Unit,
    onChangePassword: (currentPassword: String, newPassword: String, onResult: (Boolean) -> Unit) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    var currentPassword by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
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
                text = stringResource(R.string.change_password_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = {
                        currentPassword = it
                        errorResId = null
                    },
                    label = { Text(stringResource(R.string.setup_lock_current_password)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = colorScheme.primary)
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
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        errorResId = null
                    },
                    label = { Text(stringResource(R.string.setup_lock_new_password)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = colorScheme.primary)
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = {
                        confirmPassword = it
                        errorResId = null
                    },
                    label = { Text(stringResource(R.string.setup_lock_confirm_password)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Key, contentDescription = null, tint = colorScheme.primary)
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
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
                        currentPassword.isEmpty() -> errorResId = R.string.lock_error_empty
                        newPassword.length < DataStoreAppLockRepository.MIN_PASSWORD_LENGTH ->
                            errorResId = R.string.lock_error_pin_short

                        newPassword != confirmPassword -> errorResId = R.string.lock_error_pin_mismatch
                        else -> onChangePassword(currentPassword, newPassword) { ok ->
                            if (ok) {
                                onDismiss()
                            } else {
                                errorResId = R.string.lock_error_wrong
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MediumPurpleButton,
                    contentColor = colorScheme.onBackground,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.change_password_confirm_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.lock_cancel_button))
            }
        },
    )
}

@Composable
fun DisableAppLockDialog(
    onDismiss: () -> Unit,
    onConfirmDisable: (currentPassword: String, onResult: (Boolean) -> Unit) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    var currentPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var errorResId by remember { mutableStateOf<Int?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainer,
        titleContentColor = colorScheme.onSurface,
        textContentColor = colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.disable_lock_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.disable_lock_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = currentPassword,
                    onValueChange = {
                        currentPassword = it
                        errorResId = null
                    },
                    label = { Text(stringResource(R.string.setup_lock_current_password)) },
                    leadingIcon = {
                        Icon(Icons.Filled.Lock, contentDescription = null, tint = colorScheme.error)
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
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colorScheme.surface,
                        unfocusedContainerColor = colorScheme.surface,
                        focusedBorderColor = colorScheme.error,
                        unfocusedBorderColor = colorScheme.outline,
                        focusedTextColor = colorScheme.onSurface,
                        unfocusedTextColor = colorScheme.onSurface,
                    ),
                    modifier = Modifier.fillMaxWidth(),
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
                    if (currentPassword.isEmpty()) {
                        errorResId = R.string.lock_error_empty
                    } else {
                        onConfirmDisable(currentPassword) { ok ->
                            if (ok) {
                                onDismiss()
                            } else {
                                errorResId = R.string.lock_error_wrong
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.error,
                    contentColor = colorScheme.onError,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.disable_lock_confirm_button))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.lock_cancel_button))
            }
        },
    )
}

@Composable
private fun LockChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (selected) MediumPurpleButton else colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (selected) colorScheme.primary else colorScheme.outline.copy(alpha = 0.6f),
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colorScheme.onBackground else colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
        )
    }
}
