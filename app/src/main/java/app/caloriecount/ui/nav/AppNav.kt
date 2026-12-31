package app.caloriecount.ui.nav

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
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
import app.caloriecount.ui.settings.GoalDetailsScreen
import app.caloriecount.ui.settings.GoalDetailsViewModel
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
private const val GOAL_DETAILS = "goal-details"

/** The tab a screen belongs to: a day is opened from Trends, and the goal details from Settings. */
private fun tabOf(route: String?): String? = when (route) {
    DAY -> TRENDS
    GOAL_DETAILS -> SETTINGS
    else -> route
}

fun dayRoute(date: LocalDate) = "day/${date.toEpochDay()}"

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
    var lastTab by rememberSaveable { mutableStateOf<String?>(null) }
    /** The tab just opened from another one, until its screen has gone back to today. */
    var justOpened by rememberSaveable { mutableStateOf<String?>(null) }
    // Also told about the back button. Told again after a rotation, but then the tab is still the same.
    DisposableEffect(nav) {
        val listener = NavController.OnDestinationChangedListener { _, destination, _ ->
            val tab = tabOf(destination.route)
            if (tab != lastTab) {
                lastTab = tab
                justOpened = tab
            }
        }
        nav.addOnDestinationChangedListener(listener)
        onDispose { nav.removeOnDestinationChangedListener(listener) }
    }

    /** Calls [showToday] once each time [tab] is opened from another tab. */
    @Composable
    fun TodayWhenOpened(tab: String, showToday: () -> Unit) {
        LaunchedEffect(justOpened) {
            if (justOpened == tab) {
                showToday()
                justOpened = null
            }
        }
    }

    /**
     * Switches tabs. Each tab keeps its own state (such as the Trends range) while another tab is open, but its dates go
     * back to today. A screen opened from a tab is closed first: saved with the tab, it would come back every time the
     * tab is opened again.
     */
    fun openTab(route: String) {
        while (nav.currentDestination?.route.let { it != tabOf(it) }) nav.popBackStack()
        nav.navigate(route) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }
    fun openSettings() = openTab(SETTINGS)
    // The sky ends at the bottom bar, which can be see-through or have rounded corners.
    var skyBottom by remember { mutableStateOf(Color.Transparent) }
    Scaffold(
        // The theme draws the background behind every screen.
        containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground,
        bottomBar = {
            BottomBar(
                tabs, isSelected = { tabOf(current) == it.route }, onOpen = { openTab(it.route) },
                modifier = if (current == WEIGHT) Modifier.background(skyBottom) else Modifier,
            )
        },
    ) { padding ->
        // Consumed, so a screen with a Scaffold of its own doesn't leave room for the system bars again.
        NavHost(nav, startDestination = TODAY, modifier = Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable(TODAY) {
                val container = (LocalContext.current.applicationContext as CalorieApp).container
                DayDestination(container.today.date(), onFixBackup = ::openSettings) { vm -> TodayWhenOpened(TODAY, vm::showToday) }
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
                TodayWhenOpened(TRENDS, vm::showToday)
                TrendsScreen(vm, onOpenDay = { nav.navigate(dayRoute(it)) })
            }
            composable(WEIGHT) {
                val container = (LocalContext.current.applicationContext as CalorieApp).container
                val vm: WeightViewModel = viewModel(
                    factory = viewModelFactory { initializer { WeightViewModel(container.weights, container.today, container.clock) } },
                )
                TodayWhenOpened(WEIGHT, vm::showToday)
                WeightScreen(vm, onSkyBottom = { skyBottom = it })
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
                                bodyRepo = container.body, today = container.today,
                            )
                        }
                    },
                )
                val updates = container.updates
                val updateState by updates.state.collectAsStateWithLifecycle()
                val appSettings by container.settings.settings.collectAsStateWithLifecycle(AppSettings())
                val scope = rememberCoroutineScope()
                val allowInstalls = rememberAllowInstalls()
                SettingsScreen(vm, container.today.date(), onOpenGoalDetails = { nav.navigate(GOAL_DETAILS) { launchSingleTop = true } }, updateSection = {
                    UpdateSection(
                        updateState, updates.installedVersion, appSettings.autoUpdateCheck,
                        onAutoCheckChange = { on -> scope.launch { container.settings.setAutoUpdateCheck(on) } },
                        onCheckNow = updates::checkNow, onUpdate = updates::update,
                        onCancel = updates::cancel, onAllow = allowInstalls,
                    )
                })
            }
            composable(GOAL_DETAILS) {
                val container = (LocalContext.current.applicationContext as CalorieApp).container
                val vm: GoalDetailsViewModel = viewModel(
                    factory = viewModelFactory {
                        initializer { GoalDetailsViewModel(container.settings, container.weights, container.goals, container.today) }
                    },
                )
                GoalDetailsScreen(vm, onBack = { if (nav.currentDestination?.route == GOAL_DETAILS) nav.popBackStack() })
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
private fun DayDestination(
    date: LocalDate,
    onFixBackup: () -> Unit,
    onBack: (() -> Unit)? = null,
    /** Given the day's view model, for effects that need it. */
    onViewModel: @Composable (DayViewModel) -> Unit = {},
) {
    val container = (LocalContext.current.applicationContext as CalorieApp).container
    val vm: DayViewModel = viewModel(
        key = "day-$date",
        factory = viewModelFactory {
            initializer {
                DayViewModel(
                    container.days, container.folders, container.order, container.today, date, container.openFolders,
                    container.tags.observeAll(), hasApiKey = { !container.apiKeys.get().isNullOrBlank() },
                    handedness = container.handedness, tagGroups = container.tags.observeGroups(),
                )
            }
        },
    )
    onViewModel(vm)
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
