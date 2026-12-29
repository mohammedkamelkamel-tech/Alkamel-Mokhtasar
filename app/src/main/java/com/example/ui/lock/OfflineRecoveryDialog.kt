package com.example.ui.lock

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.security.RecoveryConfig
import com.example.security.RecoveryTokenError
import com.example.security.TokenVerificationResult
import com.example.ui.theme.MediumPurpleButton
import com.example.ui.theme.VaultEmerald
import com.example.util.SiteActions
import kotlinx.coroutines.launch

@Composable
fun OfflineRecoveryDialog(
    deviceId: String,
    onVerifyToken: suspend (String) -> TokenVerificationResult,
    onResetPassword: suspend (token: String, newPassword: String) -> TokenVerificationResult,
    onDismiss: () -> Unit,
    onRecoveryComplete: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isVerified by remember { mutableStateOf(false) }
    var tokenInput by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var deviceIdCopied by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var errorResId by remember { mutableStateOf<Int?>(null) }

    val deviceIdLabel = stringResource(R.string.recovery_device_id_label)
    val whatsAppMessage = stringResource(R.string.recovery_whatsapp_message_template, deviceId)
    val chooserTitle = stringResource(R.string.recovery_whatsapp_chooser_title)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colorScheme.surface,
        unfocusedContainerColor = colorScheme.surface,
        focusedBorderColor = colorScheme.primary,
        unfocusedBorderColor = colorScheme.outline,
        focusedTextColor = colorScheme.onSurface,
        unfocusedTextColor = colorScheme.onSurface,
    )

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        containerColor = colorScheme.surfaceContainer,
        titleContentColor = colorScheme.onSurface,
        textContentColor = colorScheme.onSurfaceVariant,
        icon = {
            Icon(
                imageVector = Icons.Filled.LockReset,
                contentDescription = null,
                tint = colorScheme.secondary,
                modifier = Modifier.size(28.dp),
            )
        },
        title = {
            Text(
                text = stringResource(
                    if (isVerified) R.string.recovery_reset_title else R.string.recovery_dialog_title
                ),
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
                if (!isVerified) {
                    // 1. Stable Device ID Display Card + Copy Button
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = colorScheme.primaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = deviceIdLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = colorScheme.onPrimaryContainer,
                                textAlign = TextAlign.Center,
                            )

                            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = colorScheme.surface,
                                    border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = deviceId.ifEmpty { "…" },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colorScheme.secondary,
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(vertical = 8.dp)
                                                .testTag("recovery_device_id_text"),
                                        )
                                        IconButton(
                                            onClick = {
                                                if (deviceId.isNotEmpty() && SiteActions.copyToClipboard(
                                                        context = context,
                                                        label = deviceIdLabel,
                                                        value = deviceId,
                                                        isSensitive = false,
                                                    )
                                                ) {
                                                    deviceIdCopied = true
                                                    errorResId = null
                                                }
                                            },
                                            modifier = Modifier.testTag("recovery_copy_device_id_button"),
                                        ) {
                                            Icon(
                                                imageVector = if (deviceIdCopied) {
                                                    Icons.Filled.Check
                                                } else {
                                                    Icons.Filled.ContentCopy
                                                },
                                                contentDescription = stringResource(R.string.recovery_device_id_copy_cd),
                                                tint = if (deviceIdCopied) VaultEmerald else colorScheme.secondary,
                                            )
                                        }
                                    }
                                }
                            }

                            if (deviceIdCopied) {
                                Text(
                                    text = stringResource(R.string.recovery_device_id_copied),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VaultEmerald,
                                )
                            }

                            // 2. Send via WhatsApp to App Owner
                            OutlinedButton(
                                onClick = {
                                    if (deviceId.isNotEmpty()) {
                                        val launched = SiteActions.openWhatsAppRecoveryRequest(
                                            context = context,
                                            ownerPhone = RecoveryConfig.OWNER_WHATSAPP_NUMBER,
                                            message = whatsAppMessage,
                                            chooserTitle = chooserTitle,
                                        )
                                        if (!launched) {
                                            errorResId = R.string.recovery_whatsapp_open_error
                                        }
                                    }
                                },
                                enabled = deviceId.isNotEmpty() && !isWorking,
                                border = BorderStroke(1.dp, VaultEmerald.copy(alpha = 0.85f)),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = VaultEmerald.copy(alpha = 0.14f),
                                    contentColor = VaultEmerald,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("recovery_whatsapp_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.recovery_whatsapp_button),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }
                    }

                    // 3. One-Time Recovery Token Input
                    Text(
                        text = stringResource(R.string.recovery_token_section_label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colorScheme.onSurface,
                    )

                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        OutlinedTextField(
                            value = tokenInput,
                            onValueChange = {
                                tokenInput = it
                                errorResId = null
                            },
                            enabled = !isWorking,
                            placeholder = {
                                Text(stringResource(R.string.recovery_token_input_placeholder))
                            },
                            minLines = 2,
                            maxLines = 4,
                            shape = MaterialTheme.shapes.medium,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recovery_token_input"),
                        )
                    }
                } else {
                    // Step 2: Set new password immediately while keeping all Room data intact
                    Text(
                        text = stringResource(R.string.recovery_reset_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                    )

                    OutlinedTextField(
                        value = newPassword,
                        onValueChange = {
                            newPassword = it
                            errorResId = null
                        },
                        enabled = !isWorking,
                        label = { Text(stringResource(R.string.setup_lock_new_password)) },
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
                            .testTag("recovery_new_password_input"),
                    )

                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                            errorResId = null
                        },
                        enabled = !isWorking,
                        label = { Text(stringResource(R.string.setup_lock_confirm_password)) },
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
                            .testTag("recovery_confirm_password_input"),
                    )
                }

                errorResId?.let { resId ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recovery_error_banner"),
                    ) {
                        Text(
                            text = stringResource(resId),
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
                    if (!isVerified) {
                        if (tokenInput.isBlank()) {
                            errorResId = R.string.recovery_error_empty_token
                            return@Button
                        }
                        scope.launch {
                            isWorking = true
                            val result = onVerifyToken(tokenInput)
                            isWorking = false
                            when (result) {
                                is TokenVerificationResult.Valid -> {
                                    errorResId = null
                                    isVerified = true
                                }

                                is TokenVerificationResult.Invalid -> {
                                    errorResId = result.error.toErrorStringRes()
                                }
                            }
                        }
                    } else {
                        when {
                            newPassword.length < DataStoreAppLockRepository.MIN_PASSWORD_LENGTH -> {
                                errorResId = R.string.lock_error_pin_short
                            }

                            newPassword != confirmPassword -> {
                                errorResId = R.string.lock_error_pin_mismatch
                            }

                            else -> {
                                scope.launch {
                                    isWorking = true
                                    val result = onResetPassword(tokenInput, newPassword)
                                    isWorking = false
                                    when (result) {
                                        is TokenVerificationResult.Valid -> onRecoveryComplete()
                                        is TokenVerificationResult.Invalid -> {
                                            errorResId = result.error.toErrorStringRes()
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                enabled = !isWorking,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MediumPurpleButton,
                    contentColor = colorScheme.onBackground,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("recovery_verify_button"),
            ) {
                if (isWorking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = stringResource(
                        if (isVerified) R.string.recovery_reset_confirm else R.string.recovery_verify_button
                    )
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isWorking,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.lock_cancel_button))
            }
        },
    )
}

private fun RecoveryTokenError.toErrorStringRes(): Int = when (this) {
    RecoveryTokenError.NOT_CONFIGURED -> R.string.recovery_error_not_configured
    RecoveryTokenError.MALFORMED_TOKEN -> R.string.recovery_error_malformed
    RecoveryTokenError.INVALID_SIGNATURE -> R.string.recovery_error_invalid_signature
    RecoveryTokenError.ALREADY_USED -> R.string.recovery_error_already_used
    RecoveryTokenError.EXPIRED -> R.string.recovery_error_expired
}
