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

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.applySystemBarPadding()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20), dp(16), dp(12), dp(8))
        }
        val title = TextView(this).apply {
            text = getString(R.string.app_name)
            textSize = 28f
        }
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(ImageButton(this).apply {
            setImageResource(R.drawable.ic_settings)
            background = null
            contentDescription = getString(R.string.main_settings_desc)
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
            text = getString(R.string.main_set_up)
            setOnClickListener { doNextSetupStep() }
        }
        setupButtonDefaultBackground = setupButton.background
        val adminBtn = Button(this).apply {
            text = getString(R.string.main_manage_limits)
            setOnClickListener { startActivity(Intent(this@MainActivity, AdminActivity::class.java)) }
        }
        content.addView(statusText)
        content.addView(setupButton)
        content.addView(adminBtn)
        root.addView(header)
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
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
            Toast.makeText(this, getString(R.string.main_could_not_start, error.message), Toast.LENGTH_LONG).show()
        }
    }

    private fun updateStatus() {
        val appName = getString(R.string.app_name)
        val missing = mutableListOf<String>()
        if (!isAdminActive()) missing += getString(R.string.main_missing_admin)
        if (!UsageTracker.isUsageAccessGranted(this)) missing += getString(R.string.main_missing_usage_access, appName)
        if (!canPostNotifications()) missing += getString(R.string.main_missing_notifications)
        if (!BackgroundAccess.isUnrestricted(this)) missing += getString(R.string.main_missing_battery, appName)
        if (!BackgroundAccess.isBgActivityStartAllowed(this)) missing += getString(R.string.main_missing_bg_window)
        if (AppSettings.restartOnTaskRemoved(this) && !BackgroundAccess.isAutostartAllowed(this)) missing += getString(R.string.main_missing_autostart, appName)
        if (!Settings.canDrawOverlays(this)) missing += getString(R.string.main_missing_overlay, appName)
        statusText.text = if (missing.isEmpty()) {
            getString(R.string.main_status_all_set)
        } else {
            getString(R.string.main_status_still_needed, missing.joinToString("\n") { "• $it" })
        }
        if (missing.isEmpty()) {
            setupButton.text = getString(R.string.main_recheck)
            setupButton.background = null
            setupButton.textSize = 12f
            setupButton.alpha = 0.6f
        } else {
            setupButton.text = getString(R.string.main_continue_setup)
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
                Toast.makeText(this, getString(R.string.main_monitoring_active), Toast.LENGTH_SHORT).show()
                updateStatus()
            }
        }
    }

    private fun showUsageAccessHint() {
        AlertDialog.Builder(this)
            .setTitle(R.string.usage_access_title)
            .setMessage(getString(R.string.usage_access_message, getString(R.string.app_name)))
            .setPositiveButton(R.string.action_open_settings) { _, _ ->
                startActivity(UsageTracker.getUsageIntent())
            }
            .setNegativeButton(R.string.action_not_now, null)
            .show()
    }

    private fun showBatteryHint() {
        AlertDialog.Builder(this)
            .setTitle(R.string.battery_title)
            .setMessage(
                getString(
                    if (BackgroundAccess.isXiaomi()) R.string.battery_message_xiaomi
                    else R.string.battery_message,
                    getString(R.string.app_name)
                )
            )
            .setPositiveButton(R.string.action_open_settings) { _, _ ->
                BackgroundAccess.request(this)
            }
            .setNegativeButton(R.string.action_not_now, null)
            .show()
    }

    private fun showBgWindowHint() {
        AlertDialog.Builder(this)
            .setTitle(R.string.bg_window_title)
            .setMessage(getString(R.string.bg_window_message, getString(R.string.app_name)))
            .setPositiveButton(R.string.action_open_settings) { _, _ ->
                BackgroundAccess.markBgWindowAcknowledged(this)
                BackgroundAccess.openAppSettings(this)
            }
            .setNegativeButton(R.string.action_not_now, null)
            .show()
    }

    private fun showAutostartHint() {
        AlertDialog.Builder(this)
            .setTitle(R.string.autostart_title)
            .setMessage(getString(R.string.autostart_message, getString(R.string.app_name)))
            .setPositiveButton(R.string.action_open_settings) { _, _ ->
                BackgroundAccess.markAutostartAcknowledged(this)
                BackgroundAccess.openAppSettings(this)
            }
            .setNegativeButton(R.string.action_not_now, null)
            .show()
    }

    private fun showOverlayHint() {
        AlertDialog.Builder(this)
            .setTitle(R.string.overlay_title)
            .setMessage(
                getString(R.string.overlay_message, getString(R.string.app_name)) +
                    if (BackgroundAccess.isXiaomi()) "\n\n" + getString(R.string.overlay_message_xiaomi_suffix) else ""
            )
            .setPositiveButton(R.string.action_open_settings) { _, _ ->
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                    data = Uri.parse("package:$packageName")
                })
            }
            .setNegativeButton(R.string.action_not_now, null)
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
