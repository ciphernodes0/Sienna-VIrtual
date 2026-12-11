package com.sienna.virtual.ui.main

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.sienna.virtual.R
import com.sienna.virtual.ui.main.MainViewModel.Tab
import com.sienna.virtual.ui.theme.Theme.SiennaVirtual

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SiennaVirtual {
                MainScreen(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun MainScreen(viewModel: MainViewModel) {
    val navController = rememberNavController()
    var selectedTab by remember { mutableStateOf(viewModel.selectedTab) }

    val tabs = listOf(
        Tab.Home,
        Tab.Clones,
        Tab.Settings
    )

    NavHost(navController, startDestination = Tab.Home.route) {
        composable(Tab.Home.route) {
            HomeScreen(onTabClick = { tab ->
                selectedTab = tab
                navController.navigate(tab.route) { popUpTo(Tab.Home.route) { inclusive = true } }
            })
        }
        composable(Tab.Clones.route) {
            ClonesScreen(onTabClick = { tab ->
                selectedTab = tab
                navController.navigate(tab.route) { popUpTo(Tab.Clones.route) { inclusive = true } }
            })
        }
        composable(Tab.Settings.route) {
            SettingsScreen(onTabClick = { tab ->
                selectedTab = tab
                navController.navigate(tab.route) { popUpTo(Tab.Settings.route) { inclusive = true } }
            })
        }
    }

    // Bottom Navigation Bar
    NavigationBar {
        tabs.forEach { tab ->
            NavigationBarItem(
                icon = { tab.icon() },
                label = { androidx.compose.material3.Text(tab.label) },
                selected = selectedTab == tab,
                onClick = {
                    selectedTab = tab
                    navController.navigate(tab.route) {
                        popUpTo(Tab.Home.route) { inclusive = true }
                        launchSingleTop = true
                        restoreState = true
                    }
                }
            )
        }
    }
}