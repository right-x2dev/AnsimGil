package com.idmlab.ansimgil.app

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.idmlab.ansimgil.R
import com.idmlab.ansimgil.data.AppSettings
import com.idmlab.ansimgil.feature.benefits.BenefitsScreen
import com.idmlab.ansimgil.feature.benefits.ParkingScreen
import com.idmlab.ansimgil.feature.benefits.PledgesScreen
import com.idmlab.ansimgil.feature.benefits.StoreScreen
import com.idmlab.ansimgil.feature.benefits.SubscriptionScreen
import com.idmlab.ansimgil.feature.family.FamilyScreen
import com.idmlab.ansimgil.feature.history.HistoryScreen
import com.idmlab.ansimgil.feature.home.HomeScreen
import com.idmlab.ansimgil.feature.home.MoreScreen
import com.idmlab.ansimgil.feature.navigation.ArrivalScreen
import com.idmlab.ansimgil.feature.navigation.DriveScreen
import com.idmlab.ansimgil.feature.onboarding.OnboardingScreen
import com.idmlab.ansimgil.feature.planning.CompareScreen
import com.idmlab.ansimgil.feature.planning.DepartureScreen
import com.idmlab.ansimgil.feature.planning.DestinationScreen
import com.idmlab.ansimgil.feature.settings.SettingsScreen
import com.idmlab.ansimgil.feature.voice.VoiceScreen
import com.idmlab.ansimgil.feature.zones.ZoneEditScreen
import com.idmlab.ansimgil.feature.zones.ZoneListScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val HISTORY = "history"
    const val FAMILY = "family"
    const val MORE = "more"
    const val DESTINATION = "destination"
    const val ZONES = "zones"
    const val ZONE_EDIT = "zone_edit?zoneId={zoneId}"
    const val COMPARE = "compare"
    const val DRIVE = "drive"
    const val ARRIVAL = "arrival"
    const val VOICE = "voice"
    const val SETTINGS = "settings"
    const val DEPARTURE = "departure"
    const val PLEDGES = "pledges"
    const val SUBSCRIPTION = "subscription"
    const val BENEFITS = "benefits"
    const val PARKING = "parking"
    const val STORE = "store"

    fun zoneEdit(zoneId: String?): String = if (zoneId == null) "zone_edit" else "zone_edit?zoneId=$zoneId"
}

private data class Tab(val route: String, val label: String, @DrawableRes val icon: Int)

private val tabs = listOf(
    Tab(Routes.HOME, "홈", R.drawable.ic_tab_home),
    Tab(Routes.HISTORY, "내 기록", R.drawable.ic_tab_history),
    Tab(Routes.FAMILY, "가족 공유", R.drawable.ic_tab_family),
    Tab(Routes.MORE, "더보기", R.drawable.ic_tab_more),
)

/** 화면에서 앱 컨테이너를 꺼낸다. */
@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as AnsimGilApp).container

@Composable
fun AnsimGilRoot(container: AppContainer) {
    val settingsFlow = remember(container) { container.settingsRepository.settings }
    val settings: AppSettings? by settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    val loaded = settings ?: run {
        Box(Modifier.fillMaxSize())
        return
    }
    val start = remember { if (loaded.startMode == null) Routes.ONBOARDING else Routes.HOME }
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showTabs = tabs.any { it.route == currentRoute }

    Scaffold(
        bottomBar = {
            if (showTabs) {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = currentRoute == tab.route,
                            onClick = { nav.navigateTab(tab.route) },
                            icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                            label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                        )
                    }
                }
            }
        },
    ) { inner ->
        NavHost(
            navController = nav,
            startDestination = start,
            modifier = Modifier.padding(inner),
        ) {
            composable(Routes.ONBOARDING) {
                OnboardingScreen(onStarted = {
                    nav.navigate(Routes.HOME) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
                })
            }
            composable(Routes.HOME) {
                HomeScreen(
                    onWhereTo = { nav.navigate(Routes.DESTINATION) },
                    onCompare = { nav.navigate(Routes.COMPARE) },
                    onZones = { nav.navigate(Routes.ZONES) },
                    onResumeDrive = { nav.navigate(Routes.DRIVE) },
                    onDeparture = { nav.navigate(Routes.DEPARTURE) },
                )
            }
            composable(Routes.HISTORY) { HistoryScreen() }
            composable(Routes.FAMILY) { FamilyScreen() }
            composable(Routes.MORE) {
                MoreScreen(onOpen = { route -> nav.navigate(route) })
            }
            composable(Routes.DESTINATION) {
                DestinationScreen(
                    onBack = { nav.popBackStack() },
                    onCompare = { nav.navigate(Routes.COMPARE) },
                )
            }
            composable(Routes.ZONES) {
                ZoneListScreen(
                    onBack = { nav.popBackStack() },
                    onAdd = { nav.navigate(Routes.zoneEdit(null)) },
                    onEdit = { id -> nav.navigate(Routes.zoneEdit(id)) },
                )
            }
            composable(
                Routes.ZONE_EDIT,
                arguments = listOf(navArgument("zoneId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }),
            ) { entry ->
                ZoneEditScreen(
                    zoneId = entry.arguments?.getString("zoneId"),
                    onDone = { nav.popBackStack() },
                )
            }
            composable(Routes.COMPARE) {
                CompareScreen(
                    onBack = { nav.popBackStack() },
                    onDrive = { nav.navigate(Routes.DRIVE) },
                    onAddZone = { nav.navigate(Routes.zoneEdit(null)) },
                    onDeparture = { nav.navigate(Routes.DEPARTURE) },
                    onChangeDestination = {
                        nav.navigate(Routes.DESTINATION) { popUpTo(Routes.HOME) }
                    },
                )
            }
            composable(Routes.DRIVE) {
                DriveScreen(
                    onArrived = {
                        nav.navigate(Routes.ARRIVAL) { popUpTo(Routes.DRIVE) { inclusive = true } }
                    },
                    onExit = { nav.goHome() },
                )
            }
            composable(Routes.ARRIVAL) {
                ArrivalScreen(
                    onHistory = {
                        nav.goHome()
                        nav.navigateTab(Routes.HISTORY)
                    },
                    onHome = { nav.goHome() },
                )
            }
            composable(Routes.VOICE) { VoiceScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.DEPARTURE) {
                DepartureScreen(
                    onBack = { nav.popBackStack() },
                    onCompare = {
                        if (!nav.popBackStack(Routes.COMPARE, inclusive = false)) nav.navigate(Routes.COMPARE)
                    },
                )
            }
            composable(Routes.PLEDGES) { PledgesScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.SUBSCRIPTION) { SubscriptionScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.BENEFITS) { BenefitsScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.PARKING) { ParkingScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.STORE) { StoreScreen(onBack = { nav.popBackStack() }) }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { nav.popBackStack() },
                    onDeletedAll = {
                        nav.navigate(Routes.ONBOARDING) { popUpTo(0) { inclusive = true } }
                    },
                )
            }
        }
    }
}

private fun NavHostController.navigateTab(route: String) {
    navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun NavHostController.goHome() {
    navigate(Routes.HOME) {
        popUpTo(Routes.HOME) { inclusive = true }
        launchSingleTop = true
    }
}
