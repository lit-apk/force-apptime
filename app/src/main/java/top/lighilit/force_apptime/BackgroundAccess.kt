package top.lighilit.force_apptime

import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings

/**
 * The monitoring service must keep running while the user is in other apps. Battery
 * optimization (and Xiaomi's Battery saver) otherwise suspends/kills it, so limits
 * stop being enforced.
 */
object BackgroundAccess {

    /** True when the system battery optimization no longer restricts this app. */
    fun isUnrestricted(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    /**
     * Asks the system to exempt the app (one confirmation dialog). If the device does not
     * offer that dialog, opens this app's settings page, where Battery saver can be set to
     * "No restrictions" manually.
     */
    @SuppressLint("BatteryLife") // Exemption is the core feature: the monitor must survive in background.
    fun request(context: Context) {
        val exempt = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
        try {
            context.startActivity(exempt)
        } catch (_: ActivityNotFoundException) {
            openAppSettings(context)
        }
    }

    /**
     * Xiaomi/Redmi/POCO: [request] already opens the Battery saver page ("No restrictions"),
     * so a separate app-settings button would duplicate it.
     */
    fun isXiaomi(): Boolean = Build.BRAND.lowercase() in setOf("xiaomi", "redmi", "poco")

    /**
     * MIUI/HyperOS gates background-launched activities behind a per-app switch
     * ("Open new windows while running in the background"), independent of AOSP's
     * SYSTEM_ALERT_WINDOW exemption. Without it the blocking page cannot appear over
     * the limited app.
     *
     * Probed twice - by numeric op name (public API) and by raw op code (hidden
     * checkOpNoThrow(int,int,String), since HyperOS builds may rename the op) -
     * assumed granted on other brands. When neither probe resolves (unverifiable
     * ROM), a manual acknowledgement recorded by [markBgWindowAcknowledged] is
     * trusted instead.
     */
    fun isBgActivityStartAllowed(context: Context): Boolean {
        if (!isXiaomi()) return true
        return isMiuiOpAllowed(context, MIUI_OP_NAME_BACKGROUND_START_ACTIVITY, MIUI_OP_CODE_BACKGROUND_START_ACTIVITY) {
            isBgWindowAcknowledged(context)
        }
    }

    /**
     * MIUI/HyperOS gates the app's ability to be (re)started outside a foreground
     * context behind the per-app "Autostart" switch. Without it, the restart alarms
     * scheduled on task removal cannot relaunch the monitor.
     *
     * Checked through the ROM's own hidden OP_AUTO_START constant - MIUI/HyperOS
     * builds add it to their framework AppOpsManager - since hardcoding an op code
     * misreports on some builds. When the constant or method cannot be resolved
     * (newer MIUI may hide them), a manual acknowledgement recorded by
     * [markAutostartAcknowledged] is trusted instead: a possible false "missing"
     * is benign and self-clearing, a false "granted" is not.
     */
    fun isAutostartAllowed(context: Context): Boolean {
        if (!isXiaomi()) return true
        return try {
            val ops = context.getSystemService(AppOpsManager::class.java)
            val uid = context.applicationInfo.uid
            val pkg = context.packageName
            val opAutoStart = AppOpsManager::class.java.getDeclaredField(OP_AUTO_START_FIELD).getInt(null)
            @Suppress("PrivateApi")
            val method = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            val mode = method.invoke(ops, opAutoStart, uid, pkg) as Int
            mode == AppOpsManager.MODE_ALLOWED
        } catch (_: Exception) {
            isAutostartAcknowledged(context)
        }
    }

    /** Records that the user has (claimed to) visit the toggle page, for unverifiable ROMs. */
    fun markBgWindowAcknowledged(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PREF_KEY_BG_WINDOW_ACK, true)
            .apply()
    }

    /** Records that the user has (claimed to) visit the toggle page, for unverifiable ROMs. */
    fun markAutostartAcknowledged(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PREF_KEY_AUTOSTART_ACK, true)
            .apply()
    }

    private fun isBgWindowAcknowledged(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(PREF_KEY_BG_WINDOW_ACK, false)

    private fun isAutostartAcknowledged(context: Context): Boolean =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(PREF_KEY_AUTOSTART_ACK, false)

    /**
     * Shared probe for MIUI custom AppOps: tries the numeric op name (public API) and
     * the raw op code (hidden checkOpNoThrow(int,int,String), since HyperOS builds may
     * rename the op). MODE_ALLOWED from any probe = granted; no probe resolving =
     * unverifiable, trusting [fallbackAcknowledged]; otherwise denied.
     */
    private fun isMiuiOpAllowed(context: Context, opName: String, opCode: Int, fallbackAcknowledged: () -> Boolean): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        val uid = Process.myUid()
        val pkg = context.packageName
        val results = mutableListOf<Int>()
        try {
            results += ops.unsafeCheckOpNoThrow(opName, uid, pkg)
        } catch (_: Exception) {
        }
        try {
            @Suppress("PrivateApi")
            val method = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            results += method.invoke(ops, opCode, uid, pkg) as Int
        } catch (_: Exception) {
        }
        return when {
            results.any { it == AppOpsManager.MODE_ALLOWED } -> true
            results.isEmpty() -> fallbackAcknowledged()
            else -> false
        }
    }

    private const val PREFS_NAME = "force_apptime"
    private const val PREF_KEY_BG_WINDOW_ACK = "miui_bg_window_acknowledged"
    private const val PREF_KEY_AUTOSTART_ACK = "miui_autostart_acknowledged"
    private const val MIUI_OP_CODE_BACKGROUND_START_ACTIVITY = 10021
    private const val MIUI_OP_NAME_BACKGROUND_START_ACTIVITY = "10021"
    private const val OP_AUTO_START_FIELD = "OP_AUTO_START"

    /** This app's system settings page (Battery saver / autostart live there on MIUI/HyperOS). */
    fun openAppSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        )
    }
}
