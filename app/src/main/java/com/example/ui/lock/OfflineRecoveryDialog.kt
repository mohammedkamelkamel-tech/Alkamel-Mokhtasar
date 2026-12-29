package com.example.ui.lock

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.security.AppLockConfig
import com.example.security.DataStoreAppLockRepository
import com.example.security.RecoveryMethod
import com.example.ui.theme.MediumPurpleButton
import kotlinx.coroutines.launch

@Composable
fun OfflineRecoveryDialog(
    config: AppLockConfig,
    onVerifySecret: suspend (String) -> Boolean,
    onResetPassword: suspend (recoverySecret: String, newPassword: String) -> Boolean,
    onDismiss: () -> Unit,
    onRecoveryComplete: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var isVerified by remember { mutableStateOf(false) }
    var recoveryInput by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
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
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!isVerified) {
                    if (config.recoveryMethod == RecoveryMethod.SECURITY_QUESTION) {
                        Text(
                            text = stringResource(R.string.recovery_question_prompt_label),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = colorScheme.primaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = config.securityQuestion,
                                style = MaterialTheme.typography.titleMedium,
                                color = colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                        OutlinedTextField(
                            value = recoveryInput,
                            onValueChange = {
                                recoveryInput = it
                                errorResId = null
                            },
                            enabled = !isWorking,
                            label = { Text(stringResource(R.string.recovery_answer_label)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.medium,
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("recovery_secret_input"),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.recovery_code_prompt_label),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            OutlinedTextField(
                                value = recoveryInput,
                                onValueChange = {
                                    recoveryInput = it
                                    errorResId = null
                                },
                                enabled = !isWorking,
                                placeholder = {
                                    Text(stringResource(R.string.recovery_code_input_placeholder))
                                },
                                singleLine = true,
                                shape = MaterialTheme.shapes.medium,
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("recovery_secret_input"),
                            )
                        }
                    }
                } else {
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
                        modifier = Modifier.fillMaxWidth(),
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
                        if (recoveryInput.isBlank()) {
                            errorResId = if (config.recoveryMethod == RecoveryMethod.SECURITY_QUESTION) {
                                R.string.recovery_error_invalid_answer
                            } else {
                                R.string.recovery_error_invalid_code
                            }
                            return@Button
                        }
                        scope.launch {
                            isWorking = true
                            val ok = onVerifySecret(recoveryInput)
                            isWorking = false
                            if (ok) {
                                errorResId = null
                                isVerified = true
                            } else {
                                errorResId = if (config.recoveryMethod == RecoveryMethod.SECURITY_QUESTION) {
                                    R.string.recovery_error_invalid_answer
                                } else {
                                    R.string.recovery_error_invalid_code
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
                                    val ok = onResetPassword(recoveryInput, newPassword)
                                    isWorking = false
                                    if (ok) {
                                        onRecoveryComplete()
                                    } else {
                                        errorResId = R.string.lock_error_wrong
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
