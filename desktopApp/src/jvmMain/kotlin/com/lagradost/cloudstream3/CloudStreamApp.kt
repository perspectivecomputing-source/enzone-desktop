package com.lagradost.cloudstream3

import android.content.Context
import com.lagradost.cloudstream3.desktop.DesktopContextProvider
import java.lang.ref.WeakReference

/** Minimal stub of CloudStreamApp used by some plugins. Provides access to a global context
 * and helpers for storing simple keys in SharedPreferences. This is intentionally minimal
 * and may be expanded if plugins require more functionality. */
class CloudStreamApp {
    companion object {
        private var _context: WeakReference<Context>? = null
        var context: Context?
            get() = _context?.get() ?: DesktopContextProvider.context
            private set(value) {
                _context = if (value == null) null else WeakReference(value)
            }

        /** Provide activity retrieval similar to Android implementation */
        tailrec fun Context?.getActivity(): android.app.Activity? {
            val ctx = this ?: return null
            return when (ctx) {
                is android.app.Activity -> ctx
                is android.content.ContextWrapper -> ctx.baseContext.getActivity()
                else -> null
            }
        }

        // Simple key/value helpers using SharedPreferences
        fun <T> setKey(folder: String, path: String, value: T) {
            val ctx = context ?: return
            val prefs = ctx.getSharedPreferences(folder, Context.MODE_PRIVATE)
            val editor = prefs.edit()
            editor.putString(path, value.toString())
            editor.apply()
        }

        fun <T> setKey(path: String, value: T) {
            val ctx = context ?: return
            val prefs = ctx.getSharedPreferences("default", Context.MODE_PRIVATE)
            val editor = prefs.edit()
            editor.putString(path, value.toString())
            editor.apply()
        }

        fun removeKey(folder: String, path: String) {
            val ctx = context ?: return
            val prefs = ctx.getSharedPreferences(folder, Context.MODE_PRIVATE)
            prefs.edit().remove(path).apply()
        }

        fun <T> getKey(path: String, defVal: T?): T? {
            val ctx = context ?: return defVal
            val prefs = ctx.getSharedPreferences("default", Context.MODE_PRIVATE)
            val value = prefs.getString(path, null) ?: return defVal
            @Suppress("UNCHECKED_CAST")
            return value as? T ?: defVal
        }
    }
}
