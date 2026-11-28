package top.lighilit.force_apptime

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import java.util.Date

class TimeLimitEnforcer {

    companion object {
        const val CHANNEL_STATUS = "status"
        const val CHANNEL_EXCEEDED = "exceeded"
        const val CHANNEL_MONITOR = "monitor"
        private const val NOTIFICATION_STATUS = 1
        private const val NOTIFICATION_EXCEEDED = 2

        /**
         * Whether the periodic status notification (per-app usage/limit ticker) is shown.
         * Defaults to false; reserved to become a settings option.
         */
        var statusNotificationEnabled = false

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL_STATUS, "Status", NotificationManager.IMPORTANCE_LOW))
                nm.createNotificationChannel(NotificationChannel(CHANNEL_EXCEEDED, "Time Exceeded", NotificationManager.IMPORTANCE_HIGH))
                nm.createNotificationChannel(NotificationChannel(CHANNEL_MONITOR, "Monitoring", NotificationManager.IMPORTANCE_LOW))
            }
        }

        fun showStatusNotification(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!statusNotificationEnabled) {
                nm.cancel(NOTIFICATION_STATUS)
                return
            }
            val usages = UsageTracker.getAppUsages(context)
            if (usages.isEmpty()) {
                nm.cancel(NOTIFICATION_STATUS)
                return
            }
            val anyExceeded = usages.any { it.isExceeded }
            val text = if (anyExceeded) {
                "Time limit reached for: " + usages.filter { it.isExceeded }.joinToString(", ") { it.appName }
            } else {
                usages.joinToString(", ") { "${it.appName}: ${TimeUtil.formatSeconds(it.totalUsageSec)} / ${TimeUtil.formatSeconds(it.limitSec)}" }
            }
            val checkedAt = DateFormat.getTimeFormat(context).format(Date())
            val intent = Intent(context, AdminActivity::class.java)
            val pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = Notification.Builder(context, CHANNEL_STATUS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Force AppTime")
                .setContentText("$text • checked $checkedAt")
                .setContentIntent(pi)
                .setOngoing(anyExceeded)
                .build()
            nm.notify(NOTIFICATION_STATUS, notification)
        }

        fun showExceededNotification(context: Context, appNames: String) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val intent = Intent(context, AdminActivity::class.java)
            val pi = PendingIntent.getActivity(context, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = Notification.Builder(context, CHANNEL_EXCEEDED)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle("Time Exceeded")
                .setContentText("Daily limit reached for $appNames")
                .setContentIntent(pi)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .build()
            nm.notify(NOTIFICATION_EXCEEDED, notification)
        }

        private var alertedExceededPkgs = emptySet<String>()

        fun checkAndEnforce(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val exceeded = UsageTracker.getAppUsages(context).filter { it.isExceeded }
            if (exceeded.isEmpty()) {
                nm.cancel(NOTIFICATION_EXCEEDED)
                alertedExceededPkgs = emptySet()
            } else {
                val names = exceeded.joinToString(", ") { it.appName }
                val foreground = UsageTracker.currentForegroundPackage(context)
                if (foreground != null && exceeded.any { it.packageName == foreground }) {
                    BlockActivity.launch(context, names)
                }
                val pkgs = exceeded.map { it.packageName }.toSet()
                if (pkgs != alertedExceededPkgs) {
                    alertedExceededPkgs = pkgs
                    showExceededNotification(context, names)
                }
            }
            showStatusNotification(context)
        }
    }
}
