package com.example.ui.lock

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.security.BiometricAuthHelper
import com.example.security.BiometricAuthHelper.findFragmentActivity
import com.example.security.RecoveryMethod
import com.example.ui.theme.MediumPurpleButton

@Composable
fun LockScreen(
    viewModel: AppLockViewModel,
    isCredentialsGate: Boolean = false,
    onUnlocked: () -> Unit = {},
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme

    var passwordInput by remember { mutableStateOf("") }
    var isPasswordVisible by remember { mutableStateOf(false) }
    var showRecoveryDialog by remember { mutableStateOf(false) }

    val canUseBiometric = remember(context, uiState.config.biometricEnabled) {
        uiState.config.biometricEnabled && BiometricAuthHelper.isBiometricAvailable(context)
    }

    val promptTitle = stringResource(R.string.biometric_prompt_title)
    val promptSubtitle = stringResource(R.string.biometric_prompt_subtitle)
    val promptNegative = stringResource(R.string.biometric_prompt_negative)

    val triggerBiometric: () -> Unit = {
        val fragmentActivity = context.findFragmentActivity()
        if (fragmentActivity != null && canUseBiometric) {
            BiometricAuthHelper.showBiometricPrompt(
                activity = fragmentActivity,
                title = promptTitle,
                subtitle = promptSubtitle,
                negativeButtonText = promptNegative,
                onSuccess = {
                    viewModel.onBiometricSuccess(
                        unlockAppSession = !isCredentialsGate,
                        onSuccess = onUnlocked,
                    )
                },
            )
        }
    }

    // Automatically launch BiometricPrompt once if enabled and supported
    LaunchedEffect(canUseBiometric, isCredentialsGate) {
        if (canUseBiometric) {
            triggerBiometric()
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
                            colorScheme.primary.copy(alpha = 0.28f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.50f, size.height * 0.16f),
                        radius = size.minDimension * 0.78f,
                    ),
                    radius = size.minDimension * 0.78f,
                    center = Offset(size.width * 0.50f, size.height * 0.16f),
                )
            },
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .testTag("app_lock_screen"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = colorScheme.surfaceContainer,
                    border = BorderStroke(1.5.dp, colorScheme.primary.copy(alpha = 0.6f)),
                    tonalElevation = 6.dp,
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_alkamel_icon),
                        contentDescription = stringResource(R.string.brand_icon_cd),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(84.dp)
                            .clip(RoundedCornerShape(24.dp)),
                    )
                }

                Text(
                    text = stringResource(R.string.lock_screen_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = stringResource(
                        if (isCredentialsGate) {
                            R.string.lock_credentials_subtitle
                        } else {
                            R.string.lock_screen_subtitle
                        }
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(4.dp))

                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = colorScheme.surfaceContainer.copy(alpha = 0.92f),
                    ),
                    border = BorderStroke(1.dp, colorScheme.outline.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = {
                                passwordInput = it
                                viewModel.clearError()
                            },
                            enabled = !uiState.isVerifying && uiState.cooldownSecondsRemaining == 0,
                            label = { Text(stringResource(R.string.lock_password_label)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = colorScheme.primary,
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { isPasswordVisible = !isPasswordVisible },
                                    modifier = Modifier.testTag("lock_password_visibility_toggle"),
                                ) {
                                    Icon(
                                        imageVector = if (isPasswordVisible) {
                                            Icons.Filled.VisibilityOff
                                        } else {
                                            Icons.Filled.Visibility
                                        },
                                        contentDescription = stringResource(
                                            if (isPasswordVisible) {
                                                R.string.credentials_hide_password_cd
                                            } else {
                                                R.string.credentials_show_password_cd
                                            }
                                        ),
                                        tint = colorScheme.secondary,
                                    )
                                }
                            },
                            visualTransformation = if (isPasswordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    viewModel.unlockWithPassword(
                                        password = passwordInput,
                                        unlockAppSession = !isCredentialsGate,
                                        onSuccess = {
                                            passwordInput = ""
                                            onUnlocked()
                                        },
                                    )
                                }
                            ),
                            singleLine = true,
                            isError = uiState.error != null,
                            shape = MaterialTheme.shapes.medium,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = colorScheme.surface,
                                unfocusedContainerColor = colorScheme.surface,
                                focusedBorderColor = colorScheme.primary,
                                unfocusedBorderColor = colorScheme.outline,
                                errorBorderColor = colorScheme.error,
                                focusedTextColor = colorScheme.onSurface,
                                unfocusedTextColor = colorScheme.onSurface,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("lock_password_input"),
                        )

                        AnimatedVisibility(visible = uiState.error != null || uiState.cooldownSecondsRemaining > 0) {
                            val errorText = when {
                                uiState.cooldownSecondsRemaining > 0 ->
                                    stringResource(R.string.lock_error_cooldown, uiState.cooldownSecondsRemaining)

                                uiState.error == LockError.EMPTY ->
                                    stringResource(R.string.lock_error_empty)

                                uiState.error == LockError.WRONG_PASSWORD ->
                                    stringResource(R.string.lock_error_wrong)

                                else -> ""
                            }
                            if (errorText.isNotEmpty()) {
                                Surface(
                                    shape = MaterialTheme.shapes.small,
                                    color = colorScheme.errorContainer,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("lock_error_banner"),
                                ) {
                                    Text(
                                        text = errorText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                viewModel.unlockWithPassword(
                                    password = passwordInput,
                                    unlockAppSession = !isCredentialsGate,
                                    onSuccess = {
                                        passwordInput = ""
                                        onUnlocked()
                                    },
                                )
                            },
                            enabled = !uiState.isVerifying && uiState.cooldownSecondsRemaining == 0,
                            shape = MaterialTheme.shapes.medium,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MediumPurpleButton,
                                contentColor = colorScheme.onBackground,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("lock_unlock_button"),
                        ) {
                            if (uiState.isVerifying) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = colorScheme.onBackground,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.LockOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.lock_unlock_button),
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                        }

                        if (canUseBiometric) {
                            OutlinedButton(
                                onClick = triggerBiometric,
                                enabled = !uiState.isVerifying,
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(1.dp, colorScheme.secondary.copy(alpha = 0.7f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 50.dp)
                                    .testTag("lock_biometric_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Fingerprint,
                                    contentDescription = null,
                                    tint = colorScheme.secondary,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.lock_biometric_button),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colorScheme.secondary,
                                )
                            }
                        }
                    }
                }

                if (uiState.config.recoveryMethod != RecoveryMethod.NONE) {
                    TextButton(
                        onClick = { showRecoveryDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("lock_forgot_password_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.lock_forgot_password),
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.primary,
                        )
                    }
                }

                if (onCancel != null) {
                    TextButton(
                        onClick = onCancel,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("lock_cancel_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.lock_cancel_button),
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    if (showRecoveryDialog) {
        OfflineRecoveryDialog(
            config = uiState.config,
            onVerifySecret = viewModel::verifyRecoverySecret,
            onResetPassword = { secret, newPassword ->
                viewModel.resetPasswordViaRecovery(
                    recoverySecret = secret,
                    newPassword = newPassword,
                    unlockAppSession = !isCredentialsGate,
                )
            },
            onDismiss = { showRecoveryDialog = false },
            onRecoveryComplete = {
                showRecoveryDialog = false
                passwordInput = ""
                onUnlocked()
            },
        )
    }
}
