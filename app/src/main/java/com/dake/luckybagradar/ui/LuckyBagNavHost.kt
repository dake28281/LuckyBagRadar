package com.dake.luckybagradar.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.dake.luckybagradar.LuckyBagApp
import com.dake.luckybagradar.ui.detail.DetailScreen
import com.dake.luckybagradar.ui.home.HomeScreen
import com.dake.luckybagradar.ui.login.LoginScreen

private object Routes {
    const val HOME = "home"
    const val ROOM = "room/{roomId}"
    const val LOGIN = "login"

    fun room(roomId: String): String = "room/$roomId"
}

@Composable
fun LuckyBagNavHost() {
    val navController = rememberNavController()
    val context = LocalContext.current
    val app = context.applicationContext as LuckyBagApp
    val openLogin: () -> Unit = { navController.navigate(Routes.LOGIN) }

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 5 } },
        exitTransition = { fadeOut(tween(180)) },
        popEnterTransition = { fadeIn(tween(180)) },
        popExitTransition = { fadeOut(tween(200)) + slideOutHorizontally(tween(240)) { it / 5 } },
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                onRoomClick = { roomId -> navController.navigate(Routes.room(roomId)) },
                onLoginClick = openLogin,
            )
        }
        composable(
            route = Routes.ROOM,
            arguments = listOf(navArgument("roomId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.getString("roomId").orEmpty()
            DetailScreen(
                roomId = roomId,
                onBack = { navController.popBackStack() },
                onOpenLogin = openLogin,
            )
        }
        composable(Routes.LOGIN) {
            LoginScreen(
                onBack = { navController.popBackStack() },
                onSessionChanged = { app.container.onSessionChanged() },
            )
        }
    }
}
