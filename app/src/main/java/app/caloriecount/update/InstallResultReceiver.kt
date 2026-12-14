package app.caloriecount.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.caloriecount.CalorieApp

/** Receives install results from Android. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        (context.applicationContext as CalorieApp).container.apkInstaller.onResult(intent)
    }
}
