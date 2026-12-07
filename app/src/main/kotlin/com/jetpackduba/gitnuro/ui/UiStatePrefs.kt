package com.jetpackduba.gitnuro.ui

import java.util.prefs.Preferences

/**
 * Small persistent store for UI state that should survive restarts (e.g. which panels are collapsed).
 */
object UiStatePrefs {
    private val node: Preferences = Preferences.userRoot().node("gitnuro/ui_state")

    fun getBoolean(key: String, default: Boolean): Boolean = runCatching { node.getBoolean(key, default) }
        .getOrDefault(default)

    private fun getString(key: String): String = runCatching { node.get(key, "") }.getOrDefault("")

    private fun setString(key: String, value: String) {
        runCatching {
            node.put(key, value)
            node.flush()
        }
    }

    /** Branch folders (e.g. "feature") that the user has collapsed in the side panel. */
    val collapsedBranchFolders = androidx.compose.runtime.mutableStateListOf<String>().apply {
        addAll(getString("collapsed_branch_folders").split("\n").filter { it.isNotEmpty() })
    }

    fun toggleBranchFolder(folder: String) {
        if (!collapsedBranchFolders.remove(folder)) collapsedBranchFolders.add(folder)
        setString("collapsed_branch_folders", collapsedBranchFolders.joinToString("\n"))
    }

    fun setBoolean(key: String, value: Boolean) {
        runCatching {
            node.putBoolean(key, value)
            node.flush()
        }
    }
}
