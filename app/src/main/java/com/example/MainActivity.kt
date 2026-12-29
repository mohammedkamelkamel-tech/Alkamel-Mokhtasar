package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.lock.AppLockViewModel
import com.example.ui.lock.LockScreen
import com.example.ui.navigation.AlKamelNavHost
import com.example.ui.theme.AlKamelTheme

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )

        val appContainer = (application as AlKamelApp).container

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AlKamelTheme {
                    val appLockViewModel: AppLockViewModel = viewModel(
                        factory = AppLockViewModel.Factory(
                            appLockRepository = appContainer.appLockRepository,
                        ),
                    )
                    val lockState by appLockViewModel.uiState.collectAsStateWithLifecycle()

                    when {
                        !lockState.isInitialized -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background)
                            )
                        }

                        lockState.isAppLocked -> {
                            LockScreen(
                                viewModel = appLockViewModel,
                                isCredentialsGate = false,
                            )
                        }

                        else -> {
                            AlKamelNavHost(
                                appContainer = appContainer,
                                appLockViewModel = appLockViewModel,
                            )
                        }
                    }
                }
            }
        }
    }
}
