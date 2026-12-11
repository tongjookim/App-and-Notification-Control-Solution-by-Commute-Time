package com.swifthive.focusshift

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.swifthive.focusshift.ui.apps.AppsScreen
import com.swifthive.focusshift.ui.logs.LogsScreen
import com.swifthive.focusshift.ui.schedule.ScheduleScreen
import com.swifthive.focusshift.ui.status.StatusScreen
import com.swifthive.focusshift.ui.theme.FocusShiftTheme
import dagger.hilt.android.AndroidEntryPoint

private enum class Dest(val route: String, val label: String, val icon: ImageVector) {
    STATUS("status", "상태", Icons.Outlined.Tune),
    SCHEDULE("schedule", "일정", Icons.Outlined.Schedule),
    APPS("apps", "대상 앱", Icons.Outlined.Apps),
    LOGS("logs", "기록", Icons.Outlined.History),
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            FocusShiftTheme {
                val nav = rememberNavController()
                val entry by nav.currentBackStackEntryAsState()
                val current = Dest.entries.firstOrNull { it.route == entry?.destination?.route } ?: Dest.STATUS
                Scaffold(
                    topBar = { TopAppBar(title = { Text(if (current == Dest.STATUS) "FocusShift" else current.label) }) },
                    bottomBar = {
                        NavigationBar {
                            Dest.entries.forEach { d ->
                                NavigationBarItem(
                                    selected = d == current,
                                    onClick = {
                                        nav.navigate(d.route) {
                                            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = { Icon(d.icon, null) },
                                    label = { Text(d.label) },
                                )
                            }
                        }
                    },
                ) { padding ->
                    NavHost(nav, startDestination = Dest.STATUS.route, modifier = Modifier.padding(padding)) {
                        composable(Dest.STATUS.route) { StatusScreen() }
                        composable(Dest.SCHEDULE.route) { ScheduleScreen() }
                        composable(Dest.APPS.route) { AppsScreen() }
                        composable(Dest.LOGS.route) { LogsScreen() }
                    }
                }
            }
        }
    }
}
