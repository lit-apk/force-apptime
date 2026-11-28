package top.lighilit.force_apptime

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Full-screen blocking page shown on top of a limited app whose daily time is up.
 *
 * A real activity (not a SAW overlay view) so that:
 *  - Home/Recents dismiss it immediately (system-managed, no poll latency)
 *  - the Back key is intercepted here instead of acting on the limited app
 *
 * It can be launched from the background because holding SYSTEM_ALERT_WINDOW
 * exempts the app from background-activity-launch restrictions.
 */
class BlockActivity : Activity() {

    companion object {
        private const val EXTRA_APP_NAMES = "app_names"

        /**
         * Whether the block page shows the "extend today's limit" hint and the
         * "Open Force AppTime" button. Defaults to false; reserved to become a settings option.
         */
        var extendHintEnabled = false

        var isShowing = false
            private set

        fun launch(context: Context, appNames: String) {
            if (isShowing) return
            try {
                val intent = Intent(context, BlockActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(EXTRA_APP_NAMES, appNames)
                context.startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val names = intent.getStringExtra(EXTRA_APP_NAMES) ?: "the limited app"
        setContentView(buildUi(names))
    }

    override fun onStart() {
        super.onStart()
        isShowing = true
    }

    override fun onStop() {
        super.onStop()
        isShowing = false
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Stay on the block page; Home/Recents remain the only way out.
    }

    private fun buildUi(names: String): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(0xFF, 0x12, 0x12, 0x12))
            setPadding(dp(32), dp(64), dp(32), dp(64))
        }
        val title = TextView(this).apply {
            text = "⏳ Time Exceeded"
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val message = TextView(this).apply {
            text = "Daily limit reached for $names.\n\nYou cannot keep using this app today." + if (extendHintEnabled) {
                "\nTo extend today's limit, open Force AppTime."
            } else {
                ""
            }
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, 0)
        }
        root.addView(title)
        root.addView(message)
        if (extendHintEnabled) {
            root.addView(Button(this).apply {
                text = "Open Force AppTime"
                setOnClickListener {
                    startActivity(Intent(this@BlockActivity, AdminActivity::class.java))
                }
            })
        }
        return root
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
