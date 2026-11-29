package top.lighilit.force_apptime

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock

class UsageMonitorService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val checkRunnable = object : Runnable {
        override fun run() {
            TimeLimitEnforcer.checkAndEnforce(this@UsageMonitorService)
            handler.postDelayed(this, CHECK_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        TimeLimitEnforcer.ensureChannels(this)
        val notification = Notification.Builder(this, TimeLimitEnforcer.CHANNEL_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Force AppTime")
            .setContentText("Monitoring usage limits")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        handler.removeCallbacks(checkRunnable)
        checkRunnable.run()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(checkRunnable)
        super.onDestroy()
    }

    /**
     * The user swiped the app away from Recents. START_STICKY already asks the system
     * for a restart, but OEM task removers (MIUI/HyperOS in particular) suppress it, so
     * also schedule alarms - they survive process death and are still delivered because
     * a task removal does not put the app into the force-stopped state.
     */
    override fun onTaskRemoved(rootIntent: Intent) {
        if (restartOnTaskRemoved) {
            scheduleRestart(QUICK_RESTART_DELAY_MS, RESTART_REQUEST_CODE_QUICK)
            scheduleRestart(SLOW_RESTART_DELAY_MS, RESTART_REQUEST_CODE_SLOW)
        }
        super.onTaskRemoved(rootIntent)
    }

    private fun scheduleRestart(delayMs: Long, requestCode: Int) {
        val am = getSystemService(AlarmManager::class.java) ?: return
        val intent = Intent(this, RestartReceiver::class.java)
        val pi = PendingIntent.getBroadcast(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT
        )
        am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + delayMs, pi)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHECK_INTERVAL_SECONDS = 5

        /**
         * Whether the service ensures it keeps working after the app is removed from
         * Recents (restart alarms scheduled in onTaskRemoved; also honored by
         * RestartReceiver for stale alarms). Defaults to true; reserved to become a
         * settings option.
         */
        var restartOnTaskRemoved = true

        private const val CHECK_INTERVAL_MS = CHECK_INTERVAL_SECONDS * 1000L
        private const val NOTIFICATION_ID = 10
        private const val QUICK_RESTART_DELAY_MS = 2_000L
        private const val SLOW_RESTART_DELAY_MS = 30_000L
        private const val RESTART_REQUEST_CODE_QUICK = 100
        private const val RESTART_REQUEST_CODE_SLOW = 101

        fun start(context: Context) {
            context.startForegroundService(Intent(context, UsageMonitorService::class.java))
        }

        fun startIfReady(context: Context): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager ?: return false
            if (!dpm.isAdminActive(ComponentName(context, DeviceAdminReceiver::class.java))) return false
            if (!UsageTracker.isUsageAccessGranted(context)) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return false
            return try {
                start(context)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, UsageMonitorService::class.java))
        }
    }
}
