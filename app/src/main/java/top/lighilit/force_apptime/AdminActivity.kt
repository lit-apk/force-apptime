package top.lighilit.force_apptime

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class AdminActivity : Activity() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var searchInput: EditText
    private lateinit var listContainer: LinearLayout
    private var allApps: List<Pair<String, String>> = emptyList()
    private var appsLoaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
        refreshAppList()
        UsageMonitorService.startIfReady(this)
        // getInstalledApps is time-consumed
        Thread {
            val apps = UsageTracker.getInstalledApps(this)
            mainHandler.post {
                allApps = apps
                appsLoaded = true
                refreshAppList()
            }
        }.start()
    }

    override fun onResume() {
        super.onResume()
        UsageMonitorService.startIfReady(this)
        refreshAppList()
    }

    private fun buildUi(): View {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        scroll.applySystemBarPadding()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        val header = TextView(this).apply {
            text = "Force AppTime - Manage Usage Limits"
            textSize = 20f
            setPadding(0, 0, 0, dp(8))
        }
        searchInput = EditText(this).apply {
            hint = "Search apps"
            setSingleLine(true)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    refreshAppList()
                }
            })
        }
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(header)
        root.addView(searchInput, LinearLayout.LayoutParams(-1, -2))
        root.addView(listContainer, LinearLayout.LayoutParams(-1, -2))
        scroll.addView(root, LinearLayout.LayoutParams(-1, -2))
        return scroll
    }

    private fun refreshAppList() {
        listContainer.removeAllViews()
        if (!appsLoaded) {
            listContainer.addView(TextView(this).apply {
                text = "Loading apps..."
                setPadding(0, dp(12), 0, 0)
            })
            return
        }
        val query = searchInput.text.toString().trim().lowercase()
        val tracked = UsageTracker.getTrackedApps(this).toSet()
        val apps = allApps.filter { (pkg, name) ->
            query.isEmpty() || name.lowercase().contains(query) || pkg.lowercase().contains(query)
        }
        if (apps.isEmpty()) {
            listContainer.addView(TextView(this).apply {
                text = "No apps match \"$query\""
                setPadding(0, dp(12), 0, 0)
            })
            return
        }
        for ((pkg, appName) in apps) {
            listContainer.addView(buildRow(pkg, appName, pkg in tracked))
        }
    }

    private fun buildRow(pkg: String, appName: String, tracked: Boolean): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(4), 0, dp(4))
            setOnClickListener { showUsage(pkg, appName, tracked) }
        }
        row.addView(TextView(this).apply {
            text = if (tracked) "✓ $appName" else "  $appName"
            textSize = 15f
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (tracked) {
            row.addView(TextView(this).apply {
                text = TimeUtil.formatSeconds(UsageTracker.getLimitSec(this@AdminActivity, pkg))
                textSize = 13f
                setPadding(dp(4), 0, dp(4), 0)
            })
            row.addView(Button(this).apply {
                text = "Adjust"
                setOnClickListener { showAdjustDialog(pkg, appName) }
            })
            row.addView(Button(this).apply {
                text = "DEL"
                setOnClickListener {
                    val remaining = UsageTracker.getTrackedApps(this@AdminActivity) - pkg
                    UsageTracker.setTrackedApps(this@AdminActivity, remaining)
                    Toast.makeText(this@AdminActivity, "Removed limit for $appName", Toast.LENGTH_SHORT).show()
                    refreshAppList()
                }
            })
        } else {
            row.addView(Button(this).apply {
                text = "Add"
                setOnClickListener {
                    val updated = UsageTracker.getTrackedApps(this@AdminActivity) + pkg
                    UsageTracker.setTrackedApps(this@AdminActivity, updated)
                    refreshAppList()
                }
            })
        }
        return row
    }

    private fun showUsage(pkg: String, appName: String, tracked: Boolean) {
        Thread {
            val usageSec = UsageTracker.todayUsageSec(this, pkg)
            mainHandler.post {
                if (isFinishing) return@post
                val message = buildString {
                    append("Today's usage: ${TimeUtil.formatSeconds(usageSec)}")
                    if (tracked) {
                        val limitSec = UsageTracker.getLimitSec(this@AdminActivity, pkg)
                        append("\nLimit: ${TimeUtil.formatSeconds(limitSec)}")
                        append(
                            if (usageSec >= limitSec) "\nAlready exceeded today"
                            else "\nRemaining: ${TimeUtil.formatSeconds(limitSec - usageSec)}"
                        )
                    }
                }
                AlertDialog.Builder(this)
                    .setTitle(appName)
                    .setMessage(message)
                    .setPositiveButton("OK", null)
                    .show()
            }
        }.start()
    }

    private fun showAdjustDialog(pkg: String, appName: String) {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), 0)
        }
        val input = EditText(this).apply {
            hint = "e.g. 1h 30m 45s (bare number = minutes, min ${TimeUtil.formatSeconds(UsageMonitorService.CHECK_INTERVAL_SECONDS)})"
            setText(TimeUtil.formatSeconds(UsageTracker.getLimitSec(this@AdminActivity, pkg)))
            setSingleLine(true)
        }
        content.addView(input, LinearLayout.LayoutParams(-1, -2))
        val presets = listOf("15m", "30m", "45m", "1h", "2h", "3h", "4h", "8h")
        var presetRow: LinearLayout? = null
        for ((index, preset) in presets.withIndex()) {
            if (index % 4 == 0) {
                presetRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                content.addView(presetRow)
            }
            presetRow?.addView(Button(this).apply {
                text = preset
                setOnClickListener { input.setText(preset) }
            }, LinearLayout.LayoutParams(0, -2, 1f))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Daily limit for $appName")
            .setView(content)
            .setPositiveButton("Set", null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
            val parsed = TimeUtil.parseDurationSeconds(input.text.toString())
            when {
                parsed == null ->
                    input.error = "Invalid, try e.g. 1h 30m 45s"
                parsed < UsageMonitorService.CHECK_INTERVAL_SECONDS ->
                    input.error = "Too short: minimum ${TimeUtil.formatSeconds(UsageMonitorService.CHECK_INTERVAL_SECONDS)} (enforcement runs every ${TimeUtil.formatSeconds(UsageMonitorService.CHECK_INTERVAL_SECONDS)})"
                else -> {
                    UsageTracker.setLimitSec(this@AdminActivity, pkg, parsed)
                    UsageMonitorService.startIfReady(this@AdminActivity)
                    Toast.makeText(this@AdminActivity, "Limit set to ${TimeUtil.formatSeconds(parsed)}", Toast.LENGTH_SHORT).show()
                    refreshAppList()
                    dialog.dismiss()
                }
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
