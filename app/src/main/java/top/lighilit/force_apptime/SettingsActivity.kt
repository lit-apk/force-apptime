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
            text = getString(R.string.settings_title)
            textSize = 20f
            setPadding(0, 0, 0, dp(8))
        })

        addToggle(
            root,
            title = getString(R.string.settings_status_notification_title),
            description = getString(R.string.settings_status_notification_desc),
            checked = AppSettings.statusNotificationEnabled(this)
        ) { enabled ->
            AppSettings.setStatusNotificationEnabled(this, enabled)
            TimeLimitEnforcer.showStatusNotification(this)
        }

        addToggle(
            root,
            title = getString(R.string.settings_extend_hint_title),
            description = getString(R.string.settings_extend_hint_desc, getString(R.string.app_name)),
            checked = AppSettings.extendHintEnabled(this)
        ) { enabled ->
            AppSettings.setExtendHintEnabled(this, enabled)
        }

        addToggle(
            root,
            title = getString(R.string.settings_restart_title),
            description = getString(R.string.settings_restart_desc, getString(R.string.app_name)),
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
