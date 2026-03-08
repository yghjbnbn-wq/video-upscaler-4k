package com.upscaler.video4k.ui.navigation

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.upscaler.video4k.ui.screens.HomeScreen
import com.upscaler.video4k.ui.screens.ProcessingScreen
import com.upscaler.video4k.ui.screens.ResultScreen
import com.upscaler.video4k.viewmodel.UpscalerViewModel

/**
 * Main navigation host for the app.
 * Routes: Home -> Processing -> Result
 *
 * Uses a shared ViewModel across all screens to maintain state.
 */
@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val viewModel: UpscalerViewModel = hiltViewModel()

    NavHost(
        navController = navController,
        startDestination = Screen.Home.route
    ) {
        composable(Screen.Home.route) {
            HomeScreen(
                viewModel = viewModel,
                onStartProcessing = {
                    navController.navigate(Screen.Processing.route) {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(Screen.Processing.route) {
            ProcessingScreen(
                viewModel = viewModel,
                onComplete = {
                    navController.navigate(Screen.Result.route) {
                        popUpTo(Screen.Processing.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onCancelled = {
                    navController.popBackStack(Screen.Home.route, inclusive = false)
                }
            )
        }

        composable(Screen.Result.route) {
            ResultScreen(
                viewModel = viewModel,
                onNewVideo = {
                    navController.navigate(Screen.Home.route) {
                        popUpTo(0) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }
    }
}

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object Processing : Screen("processing")
    data object Result : Screen("result")
}
