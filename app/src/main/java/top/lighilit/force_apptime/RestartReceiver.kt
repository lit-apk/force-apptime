package top.lighilit.force_apptime

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Fired by the alarm scheduled in [UsageMonitorService.onTaskRemoved]; restarts the
 * monitor after the user (or an OEM task remover) killed the app by swiping it
 * from Recents.
 */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!AppSettings.restartOnTaskRemoved(context)) return
        UsageMonitorService.startIfReady(context)
    }
}
