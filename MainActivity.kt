// MainActivity.kt
package com.yourcompany.myapplication

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.google.accompanist.systemuicontroller.rememberSystemUiController
import com.yourcompany.myapplication.ui.screen.PredictorScreen
import com.yourcompany.myapplication.ui.screen.RuleManagerScreen
import com.yourcompany.myapplication.ui.screen.TrainingScreen
import com.yourcompany.myapplication.ui.screen.TeamManagementScreen
import com.yourcompany.myapplication.ui.screen.HistoryScreen
import com.yourcompany.myapplication.ui.screen.SettingsScreen
import com.yourcompany.myapplication.ui.theme.FootballPredictorTheme
import com.yourcompany.myapplication.ui.viewmodel.MainViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
@OptIn(ExperimentalAnimationApi::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate()

        // 让内容延伸到状态栏和导航栏
        WindowCompat.setDecorFitsSystemWindows(window, false)

        setContent {
            FootballPredictorTheme {
                // 控制状态栏颜色
                val systemUiController = rememberSystemUiController()
                val useDarkIcons = !isSystemInDarkTheme()

                DisposableEffect(systemUiController, useDarkIcons) {
                    systemUiController.setSystemBarsColor(
                        color = Color.Transparent,
                        darkIcons = useDarkIcons
                    )
                    onDispose {}
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    FootballPredictorApp()
                }
            }
        }
    }
}

@Composable
fun FootballPredictorApp() {
    val navController = rememberNavController()
    val mainViewModel: MainViewModel = hiltViewModel()
    val uiState by mainViewModel.uiState.collectAsStateWithLifecycle()

    // 监听网络状态
    LaunchedEffect(Unit) {
        mainViewModel.checkNetworkStatus()
    }

    NavHost(
        navController = navController,
        startDestination = "predictor"
    ) {
        // 主预测界面
        composable("predictor") {
            PredictorScreen(
                onNavigateToTraining = { navController.navigate("training") },
                onNavigateToRules = { navController.navigate("rules") },
                onNavigateToTeams = { navController.navigate("teams") },
                onNavigateToHistory = { navController.navigate("history") },
                onNavigateToSettings = { navController.navigate("settings") }
            )
        }

        // 模型训练界面
        composable("training") {
            TrainingScreen(
                onBack = { navController.popBackStack() }
            )
        }

        // 规则管理界面
        composable("rules") {
            RuleManagerScreen(
                onBack = { navController.popBackStack() }
            )
        }

        // 球队管理界面
        composable("teams") {
            TeamManagementScreen(
                onBack = { navController.popBackStack() }
            )
        }

        // 历史记录界面
        composable("history") {
            HistoryScreen(
                onBack = { navController.popBackStack() }
            )
        }

        // 设置界面
        composable("settings") {
            SettingsScreen(
                onBack = { navController.popBackStack() }
            )
        }
    }
}