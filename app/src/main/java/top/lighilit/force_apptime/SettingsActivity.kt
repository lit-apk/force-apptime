package top.lighilit.force_apptime

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/**
 * Settings page collecting the behavior options that were previously
 * compile-time flags ([AppSettings]): status ticker notification, block-page
 * extend hint, and restart-after-task-removal.
 */
class SettingsActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildUi())
    }

    private fun buildUi(): View {
        val scroll = ScrollView(this).apply { isFillViewport = true }
        scroll.applySystemBarPadding()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }
        root.addView(TextView(this).apply {
            text = "Settings"
            textSize = 20f
            setPadding(0, 0, 0, dp(8))
        })

        addToggle(
            root,
            title = "Status notification",
            description = "Show a quiet ongoing notification with current usage and the last check time.",
            checked = AppSettings.statusNotificationEnabled(this)
        ) { enabled ->
            AppSettings.setStatusNotificationEnabled(this, enabled)
            TimeLimitEnforcer.showStatusNotification(this)
        }

        addToggle(
            root,
            title = "Extended hint on block page",
            description = "On the time-exceeded page, explain how to extend today's limit and offer an \"Open Force AppTime\" button.",
            checked = AppSettings.extendHintEnabled(this)
        ) { enabled ->
            AppSettings.setExtendHintEnabled(this, enabled)
        }

        addToggle(
            root,
            title = "Restart after task removal",
            description = "Restart the monitor after Force AppTime is removed from Recents. " +
                "Needs Xiaomi Autostart; turning this off drops that requirement.",
            checked = AppSettings.restartOnTaskRemoved(this)
        ) { enabled ->
            AppSettings.setRestartOnTaskRemoved(this, enabled)
        }

        scroll.addView(root, LinearLayout.LayoutParams(-1, -2))
        return scroll
    }

    private fun addToggle(
        root: LinearLayout,
        title: String,
        description: String,
        checked: Boolean,
        onChange: (Boolean) -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(this).apply {
            text = title
            textSize = 16f
        }, LinearLayout.LayoutParams(0, -2, 1f))
        val toggle = Switch(this).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, value -> onChange(value) }
        }
        header.addView(toggle)
        row.addView(header)
        row.addView(TextView(this).apply {
            text = description
            textSize = 13f
            alpha = 0.7f
            setPadding(0, dp(2), 0, 0)
        })
        row.setOnClickListener { toggle.toggle() }
        root.addView(row)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
