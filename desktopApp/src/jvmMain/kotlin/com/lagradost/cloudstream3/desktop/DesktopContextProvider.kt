package com.lagradost.cloudstream3.desktop

import android.content.Context

/** Provide a desktop `Context` that is a `FragmentActivity` (and thus `AppCompatActivity`)
 * so plugins that cast Context → Activity / AppCompatActivity / FragmentActivity succeed. */
object DesktopContextProvider {
    private class DesktopAppActivity : androidx.fragment.app.FragmentActivity()

    val context: Context = DesktopAppActivity()
}
