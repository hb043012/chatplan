package com.chatplan

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.chatplan.core.Notifier
import com.chatplan.core.Pipeline
import com.chatplan.core.Prefs
import com.chatplan.core.dataStore
import com.chatplan.ui.CalendarScreen
import com.chatplan.ui.ChatPlanTheme
import com.chatplan.ui.DetailScreen
import com.chatplan.ui.EditScreen
import com.chatplan.ui.HomeScreen
import com.chatplan.ui.InboxScreen
import com.chatplan.ui.OnboardingScreen
import com.chatplan.ui.Routes
import com.chatplan.ui.SettingsScreen
import com.chatplan.ui.SourcesScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    // 알림에서 들어온 요청(감지함 열기, 후보 수정). 처리하면 null로 비운다.
    private val launchRequest = mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT)) // 다크 전용이라 시스템 바 아이콘은 항상 흰색
        if (savedInstanceState == null) launchRequest.value = intent
        lifecycleScope.launch(Dispatchers.IO) { Pipeline.startup(applicationContext) }
        setContent {
            ChatPlanTheme { ChatPlanNav(launchRequest.value) { launchRequest.value = null } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        launchRequest.value = intent
    }
}

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    TabItem(Routes.HOME, "홈", Icons.Default.Home),
    TabItem(Routes.CALENDAR, "캘린더", Icons.Default.DateRange),
    TabItem(Routes.INBOX, "감지함", Icons.Default.Email),
    TabItem(Routes.SETTINGS, "설정", Icons.Default.Settings),
)

@Composable
private fun ChatPlanNav(request: Intent?, onHandled: () -> Unit) {
    val ctx = LocalContext.current
    var start by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { start = if (ctx.dataStore.data.first()[Prefs.ONBOARDED] == true) Routes.HOME else Routes.ONBOARDING }
    val startRoute = start ?: return // 설정을 읽는 잠깐 동안은 빈 화면

    val nav = rememberNavController()
    val route = nav.currentBackStackEntryAsState().value?.destination?.route

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (TABS.any { it.route == route }) NavigationBar {
                TABS.forEach { tab ->
                    NavigationBarItem(
                        selected = route == tab.route,
                        onClick = { nav.navigateTab(tab.route) },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primary,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        NavHost(nav, startDestination = startRoute, modifier = Modifier.padding(pad).consumeWindowInsets(pad)) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen {
                    nav.navigate(Routes.HOME) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            composable(Routes.HOME) { HomeScreen(nav) }
            composable(Routes.CALENDAR) { CalendarScreen(nav) }
            composable(Routes.INBOX) { InboxScreen(nav) }
            composable(Routes.SETTINGS) { SettingsScreen(nav) }
            composable(Routes.SOURCES) { SourcesScreen(nav) }
            composable(Routes.DETAIL, arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                DetailScreen(nav, it.arguments?.getLong("id") ?: 0L)
            }
            composable(
                Routes.EDIT,
                arguments = listOf(
                    navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("cand") { type = NavType.LongType; defaultValue = 0L },
                    navArgument("date") { type = NavType.StringType; defaultValue = "" },
                ),
            ) { EditScreen(nav) }
        }
    }

    LaunchedEffect(request) {
        val r = request ?: return@LaunchedEffect
        val candidateId = r.getLongExtra(Notifier.EXTRA_EDIT_CANDIDATE, 0L)
        when {
            candidateId != 0L -> nav.navigate(Routes.edit(cand = candidateId))
            // 탭과 같은 방식으로 열어야 홈 탭을 눌렀을 때 감지함이 되살아나지 않는다
            r.getStringExtra(Notifier.EXTRA_OPEN) == "inbox" -> nav.navigateTab(Routes.INBOX)
        }
        onHandled()
    }
}

/** 하단 탭 이동: 탭마다 화면 상태를 저장·복원한다 */
private fun NavController.navigateTab(route: String) = navigate(route) {
    popUpTo(Routes.HOME) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
