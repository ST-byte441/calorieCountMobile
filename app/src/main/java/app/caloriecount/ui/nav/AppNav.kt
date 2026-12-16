package app.caloriecount.ui.nav

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.LifecycleEventObserver
import app.caloriecount.CalorieApp
import app.caloriecount.R
import app.caloriecount.ui.addfood.AddFoodSheet
import app.caloriecount.ui.addfood.AddFoodViewModel
import app.caloriecount.ui.day.DayScreen
import app.caloriecount.ui.day.DayViewModel
import app.caloriecount.ui.day.ReestimateSheet
import app.caloriecount.ui.day.ReestimateViewModel
import app.caloriecount.ui.trends.TrendsScreen
import app.caloriecount.ui.trends.TrendsViewModel
import app.caloriecount.ui.weight.WeightScreen
import app.caloriecount.ui.weight.WeightViewModel
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caloriecount.settings.AppSettings
import app.caloriecount.ui.day.BackupFailureBanner
import app.caloriecount.ui.settings.SettingsScreen
import app.caloriecount.ui.settings.SettingsViewModel
import app.caloriecount.ui.settings.shouldShowBackupBanner
import app.caloriecount.ui.update.UpdateBanner
import app.caloriecount.ui.update.UpdateSection
import app.caloriecount.ui.update.shouldShowUpdateBanner
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val TODAY = "today"
private const val TRENDS = "trends"
private const val WEIGHT = "weight"
private const val SETTINGS = "settings"
private const val DAY = "day/{epochDay}"

fun dayRoute(date: LocalDate) = "day/${date.toEpochDay()}"

private data class Tab(val route: String, val label: String, @param:DrawableRes val icon: Int)

private val tabs = listOf(
    Tab(TODAY, "Today", R.drawable.ic_nav_today),
    Tab(TRENDS, "Trends", R.drawable.ic_nav_trends),
    Tab(WEIGHT, "Weight", R.drawable.ic_nav_weight),
    Tab(SETTINGS, "Settings", R.drawable.ic_nav_settings),
)

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    /**
     * Switches tabs. Each tab keeps its own state (such as the Trends range) while another tab is open, but a day opened
     * from Trends is closed first: saved with the tab, it would come back every time the tab is opened again.
     */
    fun openTab(route: String) {
        while (nav.currentDestination?.route == DAY) nav.popBackStack()
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    fun openSettings() = openTab(SETTINGS)
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        // A day opened from Trends still belongs to the Trends tab.
                        selected = current == tab.route || (current == DAY && tab.route == TRENDS),
                        onClick = { openTab(tab.route) },
                        // The visible label already names the tab for screen readers.
                        icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = TODAY, modifier = Modifier.padding(padding)) {
            composable(TODAY) {
                val container = (LocalContext.current.applicationContext as CalorieApp).container
                DayDestination(container.today.date(), onFixBackup = ::openSettings)
            }
            composable(DAY, arguments = listOf(navArgument("epochDay") { type = NavType.LongType })) { entry ->
                DayDestination(
                    LocalDate.ofEpochDay(entry.arguments!!.getLong("epochDay")), onFixBackup = ::openSettings,
                    onBack = { if (nav.currentDestination?.route == DAY) nav.popBackStack() },
                )
            }
            composable(TRENDS) {
                val container = (LocalContext.current.applicationContext as CalorieApp).container
                val vm: TrendsViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { TrendsViewModel(container.days, container.weights, container.settings, container.today) }
                    },
                )
                TrendsScreen(vm, onOpenDay = { nav.navigate(dayRoute(it)) })
            }
            composable(WEIGHT) {
                val container = (LocalContext.current.applicationContext as CalorieApp).container
                val vm: WeightViewModel = viewModel(
                    factory = viewModelFactory { initializer { WeightViewModel(container.weights, container.today, container.clock) } },
                )
                WeightScreen(vm)
            }
            composable(SETTINGS) {
                val container = (LocalContext.current.applicationContext as CalorieApp).container
                val vm: SettingsViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer {
                            SettingsViewModel(
                                container.goals, container.settings, container.apiKeys, container.backups, container.tags,
                                syncBackups = { enabled, hasFolder -> container.scheduler.sync(enabled, hasFolder) },
                                runBackupNow = { container.scheduler.runNow() },
                            )
                        }
                    },
                )
                val updates = container.updates
                val updateState by updates.state.collectAsStateWithLifecycle()
                val appSettings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
                val scope = rememberCoroutineScope()
                val allowInstalls = rememberAllowInstalls()
                SettingsScreen(vm, container.today.date(), updateSection = {
                    UpdateSection(
                        updateState, updates.installedVersion, appSettings.autoUpdateCheck,
                        onAutoCheckChange = { on -> scope.launch { container.settings.setAutoUpdateCheck(on) } },
                        onCheckNow = updates::checkNow, onUpdate = updates::update,
                        onCancel = updates::cancel, onAllow = allowInstalls,
                    )
                })
            }
        }
    }
}

/** Opens the Android page where the user allows this app to install its updates. */
@Composable
private fun rememberAllowInstalls(): () -> Unit {
    val context = LocalContext.current
    return remember(context) {
        {
            try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null)),
                )
            } catch (_: ActivityNotFoundException) {
                // Some devices have no such page. The banner stays, with its Cancel button.
            }
        }
    }
}

@Composable
private fun DayDestination(date: LocalDate, onFixBackup: () -> Unit, onBack: (() -> Unit)? = null) {
    val container = (LocalContext.current.applicationContext as CalorieApp).container
    val vm: DayViewModel = viewModel(
        key = "day-$date",
        factory = viewModelFactory {
            initializer {
                DayViewModel(
                    container.days, container.folders, container.order, container.today, date, container.openFolders,
                    container.tags.observeAll(), hasApiKey = { !container.apiKeys.get().isNullOrBlank() },
                    handedness = container.handedness,
                )
            }
        },
    )
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.onResume() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val loadedSettings by container.settings.settings.collectAsStateWithLifecycle(null)
    val appSettings = loadedSettings ?: AppSettings()
    val scope = rememberCoroutineScope()
    val updates = container.updates
    val updateState by updates.state.collectAsStateWithLifecycle()
    val allowInstalls = rememberAllowInstalls()
    DayScreen(vm, backupBanner = {
        if (shouldShowBackupBanner(appSettings)) {
            BackupFailureBanner(onFix = onFixBackup, onDismiss = { scope.launch { container.settings.dismissBackupBanner() } })
        }
        // Wait for the settings, or a dismissed banner would flash every time this screen opens.
        if (loadedSettings != null && shouldShowUpdateBanner(updateState, appSettings.dismissedUpdateVersion)) {
            UpdateBanner(
                updateState, onUpdate = updates::update, onLater = updates::dismiss,
                onCancel = updates::cancel, onAllow = allowInstalls,
            )
        }
    }, onBack = onBack, addFoodSheet = { d, folderId, onDismiss, onAdded ->
        val addVm: AddFoodViewModel = viewModel(
            key = "add-$d-$folderId",
            factory = viewModelFactory {
                initializer { AddFoodViewModel(d, container.days, container.suggestions, container.estimator, container.tags, folderId) }
            },
        )
        AddFoodSheet(addVm, onDismiss, onAdded)
    }, reestimateSheet = { folderId, onDismiss, onSaved ->
        // One model per folder, reset by the sheet each time it closes.
        val reVm: ReestimateViewModel = viewModel(
            key = "reestimate-$folderId",
            factory = viewModelFactory {
                initializer { ReestimateViewModel(folderId, container.days, container.tags, container.estimator) }
            },
        )
        ReestimateSheet(reVm, onDismiss, onSaved)
    })
}
