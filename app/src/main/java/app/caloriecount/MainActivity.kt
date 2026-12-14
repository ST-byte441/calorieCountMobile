package app.caloriecount

import android.content.ActivityNotFoundException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.caloriecount.ui.nav.AppNav
import app.caloriecount.update.UpdateState
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val updates get() = (application as CalorieApp).container.updates

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme { AppNav() }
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

    override fun onStart() {
        super.onStart()
        updates.onAppOpened()
    }

    override fun onResume() {
        super.onResume()
        updates.onResumed()
    }
}
