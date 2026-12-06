package com.lagradost.cloudstream3.desktop.ui

/**
 * Lets a screen (e.g. Player) intercept the red traffic-light close.
 * Return true if the close was handled (do not quit the app).
 */
object WindowCloseHandler {
    @Volatile
    var interceptor: (() -> Boolean)? = null

    fun tryIntercept(): Boolean = interceptor?.invoke() == true
}
