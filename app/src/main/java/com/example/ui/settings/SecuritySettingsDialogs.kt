package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import com.example.ui.theme.MediumPurpleButton
import com.example.ui.theme.VaultEmerald
import com.example.util.SiteActions

@Composable
fun SetupAppLockDialog(
    deviceId: String,
    biometricAvailable: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        password: String,
        scope: LockScope,
        biometricEnabled: Boolean,
    ) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current

    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var selectedScope by remember { mutableStateOf(LockScope.ON_APP_LAUNCH) }
    var deviceIdCopied by remember { mutableStateOf(false) }
    var errorResId by remember { mutableStateOf<Int?>(null) }

    val deviceIdLabel = stringResource(R.string.recovery_device_id_label)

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

                // Device ID & WhatsApp Recovery Info Card
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = colorScheme.primaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.setup_lock_device_recovery_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = stringResource(R.string.setup_lock_device_recovery_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                        )
                        if (deviceId.isNotEmpty()) {
                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = colorScheme.surface,
                                    border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = deviceId,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colorScheme.secondary,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(vertical = 8.dp)
                                                .testTag("setup_device_id_text"),
                                        )
                                        IconButton(
                                            onClick = {
                                                if (SiteActions.copyToClipboard(
                                                        context = context,
                                                        label = deviceIdLabel,
                                                        value = deviceId,
                                                        isSensitive = false,
                                                    )
                                                ) {
                                                    deviceIdCopied = true
                                                }
                                            },
                                            modifier = Modifier.testTag("setup_copy_device_id_button"),
                                        ) {
                                            Icon(
                                                imageVector = if (deviceIdCopied) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                                contentDescription = stringResource(R.string.recovery_device_id_copy_cd),
                                                tint = if (deviceIdCopied) VaultEmerald else colorScheme.secondary,
                                            )
                                        }
                                    }
                                }
                            }
                        }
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

                        else -> {
                            onConfirm(password, selectedScope, biometricAvailable)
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
