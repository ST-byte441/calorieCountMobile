package app.caloriecount

import android.content.ActivityNotFoundException
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.caloriecount.ui.nav.AppNav
import app.caloriecount.ui.theme.AppTheme
import app.caloriecount.ui.theme.CalorieTheme
import app.caloriecount.ui.theme.theme
import app.caloriecount.update.UpdateState
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {
    private val updates get() = (application as CalorieApp).container.updates

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val choices = (application as CalorieApp).container.theme
        // A few milliseconds at most, and it keeps the app from flashing another theme first.
        val saved = runBlocking { choices.filterNotNull().first() }
        setContent {
            val choice by choices.collectAsStateWithLifecycle()
            val theme = (choice ?: saved).theme(phoneIsDark = isSystemInDarkTheme())
            DisposableEffect(theme) {
                applyToWindow(theme)
                onDispose {}
            }
            CalorieTheme(theme) { AppNav() }
        }
        lifecycleScope.launch {
            // Android blocks starting its install prompt from the background, so wait until the app is in front.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                updates.state.filterIsInstance<UpdateState.ConfirmInstall>().collect {
                    try {
                        startActivity(it.intent)
                        updates.onConfirmationShown()
                    } catch (_: ActivityNotFoundException) {
                        updates.cancel()
                    }
                }
            }
        }
    }

    /** The status and navigation bar icons, and the color shown behind the app while it draws. */
    private fun applyToWindow(theme: AppTheme) {
        val bars = if (theme.isDark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        window.setBackgroundDrawable(theme.style.background.base.toArgb().toDrawable())
    }

    override fun onStart() {
        super.onStart()
        updates.onAppOpened()
    }

    override fun onResume() {
        super.onResume()
        updates.onResumed()
    }
}
