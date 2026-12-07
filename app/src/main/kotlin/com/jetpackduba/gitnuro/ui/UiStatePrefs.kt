package com.jetpackduba.gitnuro.ui

import java.util.prefs.Preferences

/**
 * Small persistent store for UI state that should survive restarts (e.g. which panels are collapsed).
 */
object UiStatePrefs {
    private val node: Preferences = Preferences.userRoot().node("gitnuro/ui_state")

    fun getBoolean(key: String, default: Boolean): Boolean = runCatching { node.getBoolean(key, default) }
        .getOrDefault(default)

    fun setBoolean(key: String, value: Boolean) {
        runCatching {
            node.putBoolean(key, value)
            node.flush()
        }
    }
}
