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

        fun ensureChannels(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                nm.createNotificationChannel(NotificationChannel(CHANNEL_STATUS, context.getString(R.string.channel_status), NotificationManager.IMPORTANCE_LOW))
                nm.createNotificationChannel(NotificationChannel(CHANNEL_EXCEEDED, context.getString(R.string.channel_exceeded), NotificationManager.IMPORTANCE_HIGH))
                nm.createNotificationChannel(NotificationChannel(CHANNEL_MONITOR, context.getString(R.string.channel_monitor), NotificationManager.IMPORTANCE_LOW))
            }
        }

        fun showStatusNotification(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (!AppSettings.statusNotificationEnabled(context)) {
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
                context.getString(
                    R.string.notif_status_exceeded,
                    usages.filter { it.isExceeded }.joinToString(", ") { it.appName }
                )
            } else {
                usages.joinToString(", ") {
                    context.getString(
                        R.string.notif_status_usage,
                        it.appName,
                        TimeUtil.formatSeconds(it.totalUsageSec),
                        TimeUtil.formatSeconds(it.limitSec)
                    )
                }
            }
            val checkedAt = DateFormat.getTimeFormat(context).format(Date())
            val intent = Intent(context, AdminActivity::class.java)
            val pi = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notification = Notification.Builder(context, CHANNEL_STATUS)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(context.getString(R.string.notif_status_checked, text, checkedAt))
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
                .setContentTitle(context.getString(R.string.notif_exceeded_title))
                .setContentText(context.getString(R.string.notif_exceeded_text, appNames))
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
