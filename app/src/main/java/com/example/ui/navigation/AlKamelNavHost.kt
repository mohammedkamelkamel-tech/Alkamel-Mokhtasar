package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.di.AppContainer
import com.example.ui.addedit.AddEditSiteScreen
import com.example.ui.addedit.AddEditSiteViewModel
import com.example.ui.home.HomeScreen
import com.example.ui.home.HomeViewModel
import com.example.ui.lock.AppLockViewModel
import com.example.ui.settings.SettingsScreen
import com.example.ui.settings.SettingsViewModel

object AlKamelRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val ADD_EDIT_ARG_SITE_ID = "siteId"
    const val ADD_EDIT_PATTERN = "add_edit?$ADD_EDIT_ARG_SITE_ID={$ADD_EDIT_ARG_SITE_ID}"

    fun addSiteRoute(): String = "add_edit?$ADD_EDIT_ARG_SITE_ID=-1"
    fun editSiteRoute(siteId: Long): String = "add_edit?$ADD_EDIT_ARG_SITE_ID=$siteId"
}

@Composable
fun AlKamelNavHost(
    appContainer: AppContainer,
    appLockViewModel: AppLockViewModel,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = AlKamelRoutes.HOME,
        modifier = modifier,
    ) {
        composable(route = AlKamelRoutes.HOME) {
            val homeViewModel: HomeViewModel = viewModel(
                factory = HomeViewModel.Factory(
                    siteRepository = appContainer.siteRepository,
                    settingsRepository = appContainer.settingsRepository,
                ),
            )
            HomeScreen(
                viewModel = homeViewModel,
                appLockViewModel = appLockViewModel,
                onAddSiteClick = {
                    navController.navigate(AlKamelRoutes.addSiteRoute())
                },
                onEditSiteClick = { siteId ->
                    navController.navigate(AlKamelRoutes.editSiteRoute(siteId))
                },
                onSettingsClick = {
                    navController.navigate(AlKamelRoutes.SETTINGS)
                },
            )
        }

        composable(
            route = AlKamelRoutes.ADD_EDIT_PATTERN,
            arguments = listOf(
                navArgument(AlKamelRoutes.ADD_EDIT_ARG_SITE_ID) {
                    type = NavType.LongType
                    defaultValue = -1L
                },
            ),
        ) { backStackEntry ->
            val rawSiteId = backStackEntry.arguments?.getLong(AlKamelRoutes.ADD_EDIT_ARG_SITE_ID) ?: -1L
            val editingSiteId = rawSiteId.takeIf { it > 0L }

            val addEditViewModel: AddEditSiteViewModel = viewModel(
                key = "add_edit_$rawSiteId",
                factory = AddEditSiteViewModel.Factory(
                    siteRepository = appContainer.siteRepository,
                    editingSiteId = editingSiteId,
                ),
            )
            AddEditSiteScreen(
                viewModel = addEditViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
            )
        }

        composable(route = AlKamelRoutes.SETTINGS) {
            val settingsViewModel: SettingsViewModel = viewModel(
                factory = SettingsViewModel.Factory(
                    settingsRepository = appContainer.settingsRepository,
                    siteRepository = appContainer.siteRepository,
                    backupManager = appContainer.backupManager,
                    appLockRepository = appContainer.appLockRepository,
                ),
            )
            SettingsScreen(
                viewModel = settingsViewModel,
                onNavigateBack = {
                    navController.popBackStack()
                },
                onLockAppNow = {
                    appLockViewModel.lockAppNow()
                },
            )
        }
    }
}
