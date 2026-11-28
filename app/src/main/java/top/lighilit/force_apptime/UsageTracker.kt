package top.lighilit.force_apptime

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings
import java.util.Calendar

class UsageTracker {

    data class AppUsage(
        val packageName: String,
        val appName: String,
        val totalUsageSec: Int,
        val limitSec: Int
    ) {
        val remainingSec: Int get() = limitSec - totalUsageSec
        val isExceeded: Boolean get() = remainingSec <= 0
        val progress: Float get() = if (limitSec > 0) (totalUsageSec.toFloat() / limitSec).coerceAtMost(1f) else 0f
    }

    companion object {
        private const val PREFS_NAME = "force_apptime"
        private const val PREF_KEY_LIMIT_SEC_PREFIX = "limit_sec_"
        private const val PREF_KEY_LIMIT_LEGACY_MS_PREFIX = "limit_"
        private const val PREF_KEY_APPS = "tracked_apps"
        private const val DEFAULT_LIMIT_SEC = 30 * 60

        fun getTrackedApps(context: Context): List<String> {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val stored = prefs.getString(PREF_KEY_APPS, "") ?: ""
            return stored.split(",").filter { it.isNotBlank() }
        }

        fun setTrackedApps(context: Context, apps: List<String>) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREF_KEY_APPS, apps.joinToString(","))
                .apply()
        }

        fun getLimitSec(context: Context, packageName: String): Int {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val secKey = "$PREF_KEY_LIMIT_SEC_PREFIX$packageName"
            if (prefs.contains(secKey)) return prefs.getLong(secKey, DEFAULT_LIMIT_SEC.toLong()).toInt()
            val legacyMs = prefs.getLong("$PREF_KEY_LIMIT_LEGACY_MS_PREFIX$packageName", -1L)
            if (legacyMs > 0) {
                val migratedSec = (legacyMs / 1000).toInt()
                prefs.edit().putLong(secKey, migratedSec.toLong()).apply()
                return migratedSec
            }
            return DEFAULT_LIMIT_SEC
        }

        fun setLimitSec(context: Context, packageName: String, limitSec: Int) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong("$PREF_KEY_LIMIT_SEC_PREFIX$packageName", limitSec.toLong())
                .remove("$PREF_KEY_LIMIT_LEGACY_MS_PREFIX$packageName")
                .apply()
            TimeLimitEnforcer.showStatusNotification(context)
        }

        fun isUsageAccessGranted(context: Context): Boolean {
            val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }

        fun getUsageIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

        fun getAppUsages(context: Context): List<AppUsage> {
            val tracked = getTrackedApps(context)
            if (tracked.isEmpty()) return emptyList()

            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()
            val pm = context.packageManager

            val dayStart = startOfDay()
            val now = System.currentTimeMillis()

            val statsMs = HashMap<String, Long>()
            for (stat in usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, dayStart, now)) {
                statsMs.merge(stat.packageName, stat.totalTimeInForeground, Long::plus)
            }
            val eventsMs = eventsSnapshot(usm, dayStart, now).usageMs

            return tracked.map { pkg ->
                val totalUsageSec = (maxOf(statsMs[pkg] ?: 0L, eventsMs[pkg] ?: 0L) / 1000).toInt()
                val limitSec = getLimitSec(context, pkg)
                val appName = try {
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (_: Exception) {
                    pkg
                }
                AppUsage(pkg, appName, totalUsageSec, limitSec)
            }
        }

        fun currentForegroundPackage(context: Context): String? {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return null
            return eventsSnapshot(usm, startOfDay(), System.currentTimeMillis()).currentForeground
        }

        fun todayUsageSec(context: Context, packageName: String): Int {
            val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return 0
            val dayStart = startOfDay()
            val now = System.currentTimeMillis()
            val statsSec = (usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, dayStart, now)
                .filter { it.packageName == packageName }
                .sumOf { it.totalTimeInForeground } / 1000).toInt()
            val eventsSec = ((eventsSnapshot(usm, dayStart, now).usageMs[packageName] ?: 0L) / 1000).toInt()
            return maxOf(statsSec, eventsSec)
        }

        private fun startOfDay(): Long = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        private class EventsSnapshot(val usageMs: Map<String, Long>, val currentForeground: String?)

        private fun eventsSnapshot(usm: UsageStatsManager, begin: Long, end: Long): EventsSnapshot {
            val usage = HashMap<String, Long>()
            val openSince = HashMap<String, Long>()
            var foreground: String? = null
            val events = usm.queryEvents(begin, end)
            val event = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                val pkg = event.packageName ?: continue
                when (event.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        val start = openSince.remove(pkg)
                        if (start != null && event.timeStamp > start) {
                            usage.merge(pkg, event.timeStamp - start, Long::plus)
                        }
                        openSince[pkg] = event.timeStamp
                        foreground = pkg
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                        val start = openSince.remove(pkg)
                        if (start != null && event.timeStamp > start) {
                            usage.merge(pkg, event.timeStamp - start, Long::plus)
                        }
                        if (foreground == pkg) foreground = null
                    }
                }
            }
            if (openSince.isNotEmpty()) {
                val now = System.currentTimeMillis()
                for ((pkg, start) in openSince) {
                    if (now > start) usage.merge(pkg, now - start, Long::plus)
                }
            }
            return EventsSnapshot(usage, foreground)
        }

        fun getInstalledApps(context: Context): List<Pair<String, String>> {
            val pm = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            return pm.queryIntentActivities(intent, 0)
                .map { info -> info.activityInfo.packageName to info.activityInfo.loadLabel(pm).toString() }
                .distinctBy { it.first }
                .sortedBy { it.second.lowercase() }
        }
    }
}
