package app.frostlauncher.profiling

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.frostlauncher.FrostApplication
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Opens the recent-apps switcher, as pressing Home twice does, with some of the TV's apps listed
 * as if they had been opened. Only in the build that generates the Baseline Profile: injected key
 * events skip the Home button service, and the generator never opens other apps.
 */
class RecentAppsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as FrostApplication).container
        MainScope().launch {
            container.appsRepository.getAppsStream().first()
                .filter { it.packageName != context.packageName }
                .take(APP_COUNT)
                .forEach { container.recentApps.onOpened(it.packageName) }
            container.openRecentApps()
        }
    }

    private companion object {
        const val APP_COUNT = 8
    }
}
