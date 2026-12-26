package com.minhtu.mysisterapp.ui.navigation

import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import com.minhtu.mysisterapp.R
import com.minhtu.mysisterapp.ui.MainActivity

/**
 * Centralized navigation helper enforcing consistent UX transitions:
 * - Opening a different feature layer from Home: vertical slide up from bottom.
 * - Navigating between screens within the same feature layer: horizontal slide (right <-> left).
 * - Closing a feature layer with the X button: drops straight down to the Home layer below.
 */
object AppNavigator {

    const val EXTRA_HORIZONTAL_NAV = "extra_horizontal_nav"

    /**
     * Opens a new feature layer from Home with a vertical slide-up transition.
     */
    fun openLayer(activity: Activity, intent: Intent) {
        intent.putExtra(EXTRA_HORIZONTAL_NAV, false)
        activity.startActivity(intent)
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(R.anim.slide_in_bottom, R.anim.hold_subtle)
    }

    /**
     * Pushes a sibling/child screen within the same feature layer with a horizontal slide.
     */
    fun pushScreen(activity: Activity, intent: Intent) {
        intent.putExtra(EXTRA_HORIZONTAL_NAV, true)
        activity.startActivity(intent)
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left)
    }

    /**
     * Finishes the current screen with the matching back transition:
     * - Horizontal slide right if pushed within the same layer.
     * - Vertical slide down if returning to the Home layer.
     */
    fun finishBack(activity: Activity) {
        val isHorizontal = activity.intent?.getBooleanExtra(EXTRA_HORIZONTAL_NAV, false) == true
        activity.finish()
        if (isHorizontal) {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
        } else {
            @Suppress("DEPRECATION")
            activity.overridePendingTransition(R.anim.hold_subtle, R.anim.slide_out_bottom)
        }
    }

    /**
     * Closes the entire current feature layer (via the X button) and drops straight down
     * to the Home layer underneath with a vertical slide-down animation.
     */
    fun closeLayerToHome(activity: Activity) {
        val homeIntent = Intent(activity, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        activity.startActivity(homeIntent)
        activity.finish()
        @Suppress("DEPRECATION")
        activity.overridePendingTransition(R.anim.hold_subtle, R.anim.slide_out_bottom)
    }

    /**
     * Wires the system Back button / gesture to match the screen's navigation transition.
     */
    fun registerBackHandler(activity: ComponentActivity, onBeforeFinish: (() -> Unit)? = null) {
        activity.onBackPressedDispatcher.addCallback(
            activity,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    onBeforeFinish?.invoke()
                    finishBack(activity)
                }
            }
        )
    }
}
