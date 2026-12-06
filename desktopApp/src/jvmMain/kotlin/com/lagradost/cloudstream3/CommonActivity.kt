package com.lagradost.cloudstream3

import android.app.Activity
import android.content.Context
import android.util.DisplayMetrics
import android.widget.Toast
import com.lagradost.cloudstream3.desktop.DesktopContextProvider
import java.lang.ref.WeakReference

/**
 * Desktop stub of the Android app's CommonActivity.
 * Plugins call this for activity access / toasts; we wire it to DesktopContextProvider.
 */
object CommonActivity {
    private var _activity: WeakReference<Activity>? =
        WeakReference(DesktopContextProvider.context as Activity)

    var activity: Activity?
        get() = _activity?.get() ?: (DesktopContextProvider.context as? Activity).also {
            if (it != null) _activity = WeakReference(it)
        }
        private set(value) {
            _activity = WeakReference(value)
        }

    fun setActivityInstance(newActivity: Activity?) {
        activity = newActivity
    }

    val displayMetrics: DisplayMetrics = DisplayMetrics().apply {
        widthPixels = 1920
        heightPixels = 1080
        density = 1f
        densityDpi = 160
        scaledDensity = 1f
    }

    val screenWidth: Int get() = displayMetrics.widthPixels
    val screenHeight: Int get() = displayMetrics.heightPixels

    fun showToast(message: String?, duration: Int? = null) {
        if (message.isNullOrBlank()) return
        println("[Enzone toast] $message")
        Toast.makeText(DesktopContextProvider.context, message, duration ?: Toast.LENGTH_SHORT).show()
    }

    fun showToast(message: Int, duration: Int? = null) {
        showToast(message.toString(), duration)
    }

    fun showToast(act: Activity?, message: String?, duration: Int? = null) {
        showToast(message, duration)
    }

    fun showToast(act: Activity?, message: Int, duration: Int? = null) {
        showToast(message, duration)
    }

    fun Context?.getActivity(): Activity? = this as? Activity ?: activity
}
