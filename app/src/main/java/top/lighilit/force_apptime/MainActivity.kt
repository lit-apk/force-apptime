package top.lighilit.force_apptime

import android.Manifest
import android.app.AlertDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : android.app.Activity() {

    private lateinit var dpm: DevicePolicyManager
    private lateinit var adminComponent: ComponentName
    private lateinit var statusText: TextView
    private lateinit var setupButton: Button
    private var setupButtonDefaultBackground: Drawable? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        adminComponent = ComponentName(this, DeviceAdminReceiver::class.java)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
        }
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(12), dp(8))
        }
        val title = TextView(this).apply {
            text = "Force AppTime"
            textSize = 28f
        }
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_settings)
            background = null
            contentDescription = "Settings"
            imageTintList = primaryTextTint()
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(8), dp(24), dp(32))
        }
        statusText = TextView(this).apply {
            textSize = 16f
            setPadding(0, 0, 0, dp(16))
            gravity = Gravity.CENTER
        }
        setupButton = Button(this).apply {
            text = "Set Up"
            setOnClickListener { doNextSetupStep() }
        }
        setupButtonDefaultBackground = setupButton.background
        val adminBtn = Button(this).apply {
            text = "Manage Limits"
            setOnClickListener { startActivity(Intent(this@MainActivity, AdminActivity::class.java)) }
        }
        content.addView(statusText)
        content.addView(setupButton)
        content.addView(adminBtn)
        column.addView(header)
        column.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        scroll.addView(column, LinearLayout.LayoutParams(-1, -1))
        setContentView(scroll)
        TimeLimitEnforcer.ensureChannels(this)
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
        maybeStartMonitoring()
    }

    private fun isAdminActive(): Boolean = dpm.isAdminActive(adminComponent)

    private fun canPostNotifications(): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    private fun monitoringReady(): Boolean =
        isAdminActive() && UsageTracker.isUsageAccessGranted(this) && canPostNotifications()

    private fun maybeStartMonitoring() {
        if (!monitoringReady()) return
        try {
            UsageMonitorService.start(this)
        } catch (error: Exception) {
            Toast.makeText(this, "Could not start monitoring: ${error.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun updateStatus() {
        val missing = mutableListOf<String>()
        if (!isAdminActive()) missing += "device admin"
        if (!UsageTracker.isUsageAccessGranted(this)) missing += "usage access for Force AppTime"
        if (!canPostNotifications()) missing += "notifications"
        if (!BackgroundAccess.isUnrestricted(this)) missing += "battery: no restrictions for Force AppTime"
        if (!BackgroundAccess.isBgActivityStartAllowed(this)) missing += "Xiaomi: open new windows while running in the background"
        if (AppSettings.restartOnTaskRemoved(this) && !BackgroundAccess.isAutostartAllowed(this)) missing += "Xiaomi: Autostart for Force AppTime"
        if (!Settings.canDrawOverlays(this)) missing += "display over other apps for Force AppTime"
        statusText.text = if (missing.isEmpty()) {
            "All set! Monitoring is active."
        } else {
            "Still needed:\n" + missing.joinToString("\n") { "• $it" }
        }
        if (missing.isEmpty()) {
            setupButton.text = "Re-check"
            setupButton.background = null
            setupButton.textSize = 12f
            setupButton.alpha = 0.6f
        } else {
            setupButton.text = "Continue Setup"
            setupButton.background = setupButtonDefaultBackground
            setupButton.textSize = 14f
            setupButton.alpha = 1f
        }
    }

    private fun doNextSetupStep() {
        when {
            !isAdminActive() -> startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
            })
            !UsageTracker.isUsageAccessGranted(this) -> showUsageAccessHint()
            !canPostNotifications() -> requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_POST_NOTIFICATIONS)
            !BackgroundAccess.isUnrestricted(this) -> showBatteryHint()
            !BackgroundAccess.isBgActivityStartAllowed(this) -> showBgWindowHint()
            AppSettings.restartOnTaskRemoved(this) && !BackgroundAccess.isAutostartAllowed(this) -> showAutostartHint()
            !Settings.canDrawOverlays(this) -> showOverlayHint()
            else -> {
                maybeStartMonitoring()
                Toast.makeText(this, "Monitoring active", Toast.LENGTH_SHORT).show()
                updateStatus()
            }
        }
    }

    private fun showUsageAccessHint() {
        AlertDialog.Builder(this)
            .setTitle("Grant Usage Access")
            .setMessage(
                "The next page (\"Usage access\") only lists apps that requested it - ignore the others.\n\n" +
                    "Find \"Force AppTime\" in the list, tap it, then turn ON \"Permit usage access\".\n\n" +
                    "Only Force AppTime needs this toggle. The apps you want to limit need nothing - " +
                    "this lets Force AppTime read their daily usage time."
            )
            .setPositiveButton("Open Settings") { _, _ ->
                startActivity(UsageTracker.getUsageIntent())
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun showBatteryHint() {
        AlertDialog.Builder(this)
            .setTitle("Remove Battery Restrictions")
            .setMessage(
                "The monitor must keep running in the background to enforce limits - with battery " +
                    "restrictions Android may kill it and limits stop working.\n\n" +
                    (
                        if (BackgroundAccess.isXiaomi()) {
                            "On Xiaomi/Redmi/POCO the next page is \"Battery saver\" - choose \"No restrictions\".\n" +
                                "Also lock Force AppTime in Recents (long-press its card -> Lock) so clearing " +
                                "Recents does not kill the monitor.\n\n"
                        } else {
                            "On the next page, allow Force AppTime to ignore battery optimizations.\n\n"
                        }
                        ) +
                    "Only Force AppTime needs this; other apps are unaffected."
            )
            .setPositiveButton("Open Settings") { _, _ ->
                BackgroundAccess.request(this)
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun showBgWindowHint() {
        AlertDialog.Builder(this)
            .setTitle("Allow Opening New Windows in Background")
            .setMessage(
                "On Xiaomi/Redmi/POCO (MIUI/HyperOS) a separate per-app switch controls whether " +
                    "apps may open windows while running in the background - independent of the " +
                    "overlay permission. Without it the blocking page cannot appear over a limited app.\n\n" +
                    "Next page: open \"Force AppTime\" -> Permissions / Other permissions -> enable " +
                    "\"Open new windows while running in the background\".\n\n" +
                    "Also enable \"Allow display over other apps\" there - both are required on MIUI/HyperOS."
            )
            .setPositiveButton("Open Settings") { _, _ ->
                BackgroundAccess.markBgWindowAcknowledged(this)
                BackgroundAccess.openAppSettings(this)
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun showAutostartHint() {
        AlertDialog.Builder(this)
            .setTitle("Enable Autostart")
            .setMessage(
                "When task-removal restart is on, the monitor restarts itself after the app is " +
                    "removed from Recents. On Xiaomi/Redmi/POCO that only works if MIUI/HyperOS " +
                    "allows the app to autostart.\n\n" +
                    "Next page: open \"Force AppTime\" -> enable \"Autostart\"."
            )
            .setPositiveButton("Open Settings") { _, _ ->
                BackgroundAccess.markAutostartAcknowledged(this)
                BackgroundAccess.openAppSettings(this)
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun showOverlayHint() {
        AlertDialog.Builder(this)
            .setTitle("Allow Display Over Other Apps")
            .setMessage(
                "On the next page, find \"Force AppTime\" and turn ON \"Allow display over other apps\".\n\n" +
                    "This lets Force AppTime show a blocking page on top of a limited app when its daily time runs out, " +
                    "so it cannot be kept using." +
                    (
                        if (BackgroundAccess.isXiaomi()) {
                            "\n\nWhile there, also enable \"Open new windows while running in the background\" " +
                                "under Other permissions - both are required on MIUI/HyperOS."
                        } else {
                            ""
                        }
                        )
            )
            .setPositiveButton("Open Settings") { _, _ ->
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = Uri.parse("package:$packageName")
                })
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_POST_NOTIFICATIONS) {
            updateStatus()
            maybeStartMonitoring()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun primaryTextTint(): ColorStateList {
        val typed = TypedValue()
        theme.resolveAttribute(android.R.attr.textColorPrimary, typed, true)
        return if (typed.resourceId != 0) getColorStateList(typed.resourceId)
        else ColorStateList.valueOf(typed.data)
    }

    companion object {
        private const val REQUEST_POST_NOTIFICATIONS = 2001
    }
}
