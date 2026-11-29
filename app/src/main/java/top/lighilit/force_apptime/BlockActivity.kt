package top.lighilit.force_apptime

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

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
class BlockActivity : ComponentActivity() {

    companion object {
        private const val EXTRA_APP_NAMES = "app_names"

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
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                // Stay on the block page; Home/Recents remain the only way out.
            }
        })
        val names = intent.getStringExtra(EXTRA_APP_NAMES) ?: getString(R.string.block_default_app)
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

    private fun buildUi(names: String): View {
        val extendHintEnabled = AppSettings.extendHintEnabled(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(0xFF, 0x12, 0x12, 0x12))
            setPadding(dp(32), dp(64), dp(32), dp(64))
        }
        val title = TextView(this).apply {
            text = "⏳ " + getString(R.string.block_title)
            textSize = 32f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        val message = TextView(this).apply {
            text = getString(R.string.block_message, names) +
                if (extendHintEnabled) '\n' + getString(R.string.block_extend_hint, getString(R.string.app_name)) else ""
            textSize = 16f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, 0)
        }
        root.addView(title)
        root.addView(message)
        if (extendHintEnabled) {
            root.addView(Button(this).apply {
                text = getString(R.string.block_open_app, getString(R.string.app_name))
                setOnClickListener {
                    startActivity(Intent(this@BlockActivity, AdminActivity::class.java))
                }
            })
        }
        return root
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
