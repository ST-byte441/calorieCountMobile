package app.caloriecount.ui.nav

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import app.caloriecount.ui.addfood.AddFoodSheet
import app.caloriecount.ui.addfood.AddFoodViewModel
import app.caloriecount.ui.day.DayScreen
import app.caloriecount.ui.day.DayViewModel
import app.caloriecount.ui.trends.TrendsScreen
import app.caloriecount.ui.trends.TrendsViewModel
import app.caloriecount.ui.weight.WeightScreen
import app.caloriecount.ui.weight.WeightViewModel
import java.time.LocalDate

private const val TODAY = "today"
private const val TRENDS = "trends"
private const val WEIGHT = "weight"
private const val SETTINGS = "settings"
private const val DAY = "day/{epochDay}"

fun dayRoute(date: LocalDate) = "day/${date.toEpochDay()}"

private data class Tab(val route: String, val label: String)

private val tabs = listOf(Tab(TODAY, "Today"), Tab(TRENDS, "Trends"), Tab(WEIGHT, "Weight"), Tab(SETTINGS, "Settings"))

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route
    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    NavigationBarItem(
                        selected = current == tab.route,
                        onClick = {
                            nav.navigate(tab.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {},
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = TODAY, modifier = Modifier.padding(padding)) {
            composable(TODAY) {
                val container = (LocalContext.current.applicationContext as CalorieApp).container
                DayDestination(container.today.date())
            }
            composable(DAY, arguments = listOf(navArgument("epochDay") { type = NavType.LongType })) { entry ->
                DayDestination(LocalDate.ofEpochDay(entry.arguments!!.getLong("epochDay")))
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
                    factory = viewModelFactory { initializer { WeightViewModel(container.weights) } },
                )
                WeightScreen(vm, container.today.date())
            }
            composable(SETTINGS) { Text("Settings") }
        }
    }
}

@Composable
private fun DayDestination(date: LocalDate) {
    val container = (LocalContext.current.applicationContext as CalorieApp).container
    val vm: DayViewModel = viewModel(
        key = "day-$date",
        factory = viewModelFactory { initializer { DayViewModel(container.days, container.today, date) } },
    )
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, vm) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) vm.onResume() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    DayScreen(vm, addFoodSheet = { d, onDismiss, onAdded ->
        val addVm: AddFoodViewModel = viewModel(
            key = "add-$d",
            factory = viewModelFactory {
                initializer { AddFoodViewModel(d, container.days, container.suggestions, container.estimator) }
            },
        )
        AddFoodSheet(addVm, onDismiss, onAdded)
    })
}
