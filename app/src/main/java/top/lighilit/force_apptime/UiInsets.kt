package top.lighilit.force_apptime

import android.view.View
import android.view.WindowInsets

/**
 * Applies system-bar and display-cutout insets as padding, so content does not
 * overlap the status/navigation bars. Edge-to-edge is enforced for apps targeting
 * SDK 35+ on Android 15+, where this padding is required; on older versions the
 * decor already fits the windows and the reported insets are zero.
 */
fun View.applySystemBarPadding() {
    setOnApplyWindowInsetsListener { view, insets ->
        val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
        insets
    }
}
