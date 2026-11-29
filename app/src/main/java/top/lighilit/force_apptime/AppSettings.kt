package top.lighilit.force_apptime

import android.content.Context

/**
 * User-facing settings, persisted in the shared "force_apptime" preferences file.
 *
 * All defaults preserve the previous behavior: the status ticker and the block-page
 * extend hint are off, and restart-after-task-removal is on.
 */
object AppSettings {
    private const val PREFS_NAME = "force_apptime"
    private const val KEY_STATUS_NOTIFICATION = "status_notification_enabled"
    private const val KEY_EXTEND_HINT = "extend_hint_enabled"
    private const val KEY_RESTART_ON_TASK_REMOVED = "restart_on_task_removed"

    /** Periodic status notification with current usage and the last check time. */
    fun statusNotificationEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_STATUS_NOTIFICATION, false)

    fun setStatusNotificationEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_STATUS_NOTIFICATION, enabled).apply()
    }

    /** "Extend today's limit" hint and "Open Force AppTime" button on the block page. */
    fun extendHintEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_EXTEND_HINT, false)

    fun setExtendHintEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_EXTEND_HINT, enabled).apply()
    }

    /**
     * Restart the monitor after Force AppTime is removed from Recents (restart
     * alarms in onTaskRemoved, honored by RestartReceiver). When off, MIUI
     * Autostart is not required either.
     */
    fun restartOnTaskRemoved(context: Context): Boolean =
        prefs(context).getBoolean(KEY_RESTART_ON_TASK_REMOVED, true)

    fun setRestartOnTaskRemoved(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_RESTART_ON_TASK_REMOVED, enabled).apply()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
