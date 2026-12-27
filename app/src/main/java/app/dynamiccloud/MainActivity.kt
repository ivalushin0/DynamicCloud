package app.dynamiccloud

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.dynamiccloud.ui.settings.*
import app.dynamiccloud.ui.theme.DynamicCloudTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DynamicCloudTheme {
                val nav = rememberNavController()
                val back: () -> Unit = { nav.popBackStack() }
                NavHost(
                    navController = nav,
                    startDestination = "home",
                    enterTransition = { slideInHorizontally(tween(240)) { it / 6 } + fadeIn(tween(220)) },
                    exitTransition = { slideOutHorizontally(tween(240)) { -it / 10 } + fadeOut(tween(180)) },
                    popEnterTransition = { slideInHorizontally(tween(240)) { -it / 10 } + fadeIn(tween(220)) },
                    popExitTransition = { slideOutHorizontally(tween(240)) { it / 6 } + fadeOut(tween(180)) },
                ) {
                    composable("home") { HomeScreen { nav.navigate(it) } }
                    composable("appearance") { AppearanceScreen(back) }
                    composable("notifications") { NotificationsScreen(back) }
                    composable("music") { MusicScreen(back) }
                    composable("live") { LiveScreen(back) }
                    composable("ongoing") { OngoingScreen(back) }
                    composable("events") { EventsScreen(back) }
                    composable("gestures") { GesturesScreen(back) }
                    composable("cards") { CardsScreen(back) }
                    composable("diagnostics") { DiagnosticsScreen(back) }
                }
            }
        }
    }
}
