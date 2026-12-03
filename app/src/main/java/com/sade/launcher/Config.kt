package com.sade.launcher

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.text.Collator
import java.util.Locale

val TR = Locale.forLanguageTag("tr-TR")

data class Config(
    val background: String = "#000000",
    val foreground: String = "#FFFFFF",
    val font: String = "sans",
    val weight: String = "normal",
    val size: Int = 20,
    val spacing: Int = 14,
    val alignment: String = "center",
    val showClock: Boolean = true,
    val showDate: Boolean = true,
    val clockSize: Int = 48,
    val clock24: Boolean = true,
    val showStatus: Boolean = true,
    val showIcons: Boolean = false,
    val favorites: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
    val aliases: Map<String, String> = emptyMap(),
    val swipeLeft: String = "drawer",
    val swipeRight: String = "settings",
    val showGestureHints: Boolean = false,
    val roundWidgets: Boolean = true,
    val clockAlignment: String = "center"
) {
    fun label(id: String, original: String) = aliases[id]?.takeIf { it.isNotBlank() } ?: original
    fun toggleFavorite(id: String) = copy(favorites = if (id in favorites) favorites - id else favorites + id)
    fun move(id: String, delta: Int): Config {
        val from = favorites.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in favorites.indices) return this
        val next = favorites.toMutableList()
        next.add(to, next.removeAt(from))
        return copy(favorites = next)
    }
    fun toggleHidden(id: String) = if (id in hidden) copy(hidden = hidden - id)
        else copy(hidden = hidden + id, favorites = favorites - id)
}

fun matches(label: String, query: String): Boolean {
    val q = query.trim()
    return label.lowercase(TR).contains(q.lowercase(TR)) ||
        label.lowercase(Locale.ROOT).contains(q.lowercase(Locale.ROOT))
}

fun groupOf(label: String): String = label.trim().firstOrNull()?.uppercase(TR) ?: "#"
fun alphabetComparator(): Comparator<String> = Comparator { a, b -> Collator.getInstance(TR).compare(a, b) }

class ConfigStore(private val p: SharedPreferences) {
    val hasFavorites get() = p.contains("favorites")
    private fun array(key: String): List<String> = runCatching {
        val a = JSONArray(p.getString(key, "[]"))
        List(a.length()) { a.getString(it) }.distinct()
    }.getOrDefault(emptyList())
    fun read(): Config {
        val aliases = runCatching {
            val obj = JSONObject(p.getString("aliases", "{}"))
            obj.keys().asSequence().associateWith { obj.getString(it) }
        }.getOrDefault(emptyMap())
        return Config(
            background = p.getString("background", "#000000") ?: "#000000",
            foreground = p.getString("foreground", "#FFFFFF") ?: "#FFFFFF",
            font = p.getString("font", "sans") ?: "sans",
            weight = p.getString("weight", "normal") ?: "normal",
            size = p.getInt("size", 20).coerceIn(12, 34),
            spacing = p.getInt("spacing", 14).coerceIn(2, 36),
            alignment = p.getString("alignment", "center") ?: "center",
            showClock = p.getBoolean("clock", true),
            showDate = p.getBoolean("date", true),
            clockSize = p.getInt("clockSize", 48).coerceIn(24, 76),
            clock24 = p.getBoolean("clock24", true),
            showStatus = p.getBoolean("status", true),
            showIcons = p.getBoolean("icons", false),
            favorites = array("favorites"),
            hidden = array("hidden").toSet(),
            aliases = aliases,
            swipeLeft = p.getString("swipeLeft", "drawer") ?: "drawer",
            swipeRight = p.getString("swipeRight", "settings") ?: "settings",
            showGestureHints = p.getBoolean("gestureHints", false),
            roundWidgets = p.getBoolean("roundWidgets", true),
            clockAlignment = p.getString("clockAlignment", "center") ?: "center"
        )
    }
    fun write(c: Config) {
        p.edit().putString("background", c.background).putString("foreground", c.foreground)
            .putString("font", c.font).putString("weight", c.weight).putInt("size", c.size)
            .putInt("spacing", c.spacing).putString("alignment", c.alignment)
            .putBoolean("clock", c.showClock).putBoolean("date", c.showDate)
            .putInt("clockSize", c.clockSize).putBoolean("clock24", c.clock24)
            .putBoolean("status", c.showStatus).putBoolean("icons", c.showIcons)
            .putString("favorites", JSONArray(c.favorites).toString())
            .putString("hidden", JSONArray(c.hidden.toList()).toString())
            .putString("aliases", JSONObject(c.aliases).toString())
            .putString("swipeLeft", c.swipeLeft).putString("swipeRight", c.swipeRight)
            .putBoolean("gestureHints", c.showGestureHints).putBoolean("roundWidgets", c.roundWidgets)
            .putString("clockAlignment", c.clockAlignment).apply()
    }
}
