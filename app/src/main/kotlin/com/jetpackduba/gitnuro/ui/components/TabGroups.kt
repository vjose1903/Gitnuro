package com.jetpackduba.gitnuro.ui.components

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.graphics.Color
import java.util.UUID
import java.util.prefs.Preferences

/** Colors offered for tab groups (same palette Chrome uses for its tab groups). */
val TAB_GROUP_COLORS: List<Pair<String, Long>> = listOf(
    "Grey" to 0xFF9AA0A6,
    "Blue" to 0xFF8AB4F8,
    "Red" to 0xFFF28B82,
    "Yellow" to 0xFFFDD663,
    "Green" to 0xFF81C995,
    "Pink" to 0xFFFF8BCB,
    "Purple" to 0xFFC58AF9,
    "Cyan" to 0xFF78D9EC,
    "Orange" to 0xFFFCAD70,
)

data class TabGroup(
    val id: String,
    val name: String,
    val color: Long,
    val collapsed: Boolean,
    /** Repositories (by path) that belong to the group. Using paths lets the groups survive app restarts. */
    val paths: List<String>,
) {
    val composeColor: Color get() = Color(color)
}

/** Persistent store of the repository tab groups. */
object TabGroupsStore {
    private val node: Preferences = Preferences.userRoot().node("gitnuro/tab_groups")
    private const val FIELD_SEP = "\u0001"
    private const val PATH_SEP = "\u0002"

    val groups = mutableStateListOf<TabGroup>().apply { addAll(load()) }

    fun groupOf(path: String?): TabGroup? = path?.let { p -> groups.firstOrNull { p in it.paths } }

    fun createGroup(path: String): TabGroup {
        removePath(path)
        val color = TAB_GROUP_COLORS[groups.size % TAB_GROUP_COLORS.size].second
        val group = TabGroup(UUID.randomUUID().toString(), "", color, false, listOf(path))
        groups.add(group)
        save()
        return group
    }

    fun addToGroup(path: String, groupId: String) {
        removePath(path)
        update(groupId) { it.copy(paths = it.paths + path) }
    }

    fun removePath(path: String) {
        val iterator = groups.listIterator()
        while (iterator.hasNext()) {
            val group = iterator.next()
            if (path in group.paths) {
                val remaining = group.paths - path
                if (remaining.isEmpty()) iterator.remove() else iterator.set(group.copy(paths = remaining))
            }
        }
        save()
    }

    fun ungroup(groupId: String) {
        groups.removeAll { it.id == groupId }
        save()
    }

    fun rename(groupId: String, name: String) = update(groupId) { it.copy(name = name.trim()) }

    fun setColor(groupId: String, color: Long) = update(groupId) { it.copy(color = color) }

    fun toggleCollapsed(groupId: String) = update(groupId) { it.copy(collapsed = !it.collapsed) }

    fun expand(groupId: String) = update(groupId) { if (it.collapsed) it.copy(collapsed = false) else it }

    private fun update(groupId: String, transform: (TabGroup) -> TabGroup) {
        val index = groups.indexOfFirst { it.id == groupId }
        if (index < 0) return
        groups[index] = transform(groups[index])
        save()
    }

    private fun clean(text: String) = text.replace(FIELD_SEP, " ").replace(PATH_SEP, " ")

    private fun save() {
        runCatching {
            node.keys().forEach { node.remove(it) }
            groups.forEachIndexed { index, group ->
                val value = listOf(
                    group.id,
                    clean(group.name),
                    group.color.toString(),
                    group.collapsed.toString(),
                    group.paths.joinToString(PATH_SEP) { clean(it) },
                ).joinToString(FIELD_SEP)
                node.put("group_%03d".format(index), value)
            }
            node.flush()
        }
    }

    private fun load(): List<TabGroup> = runCatching {
        node.keys().sorted().mapNotNull { key ->
            val parts = node.get(key, "").split(FIELD_SEP)
            if (parts.size < 5) return@mapNotNull null
            val paths = parts[4].split(PATH_SEP).filter { it.isNotEmpty() }
            if (paths.isEmpty()) return@mapNotNull null
            TabGroup(
                id = parts[0],
                name = parts[1],
                color = parts[2].toLongOrNull() ?: TAB_GROUP_COLORS.first().second,
                collapsed = parts[3].toBoolean(),
                paths = paths,
            )
        }
    }.getOrDefault(emptyList())
}
