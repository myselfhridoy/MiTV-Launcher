package com.tx3mini.mitvlauncher.data

import android.content.Context
import com.tx3mini.mitvlauncher.model.AppItem

class PrefsManager(context: Context) {

    private val prefs = context.getSharedPreferences("mitv_patchwall_prefs", Context.MODE_PRIVATE)

    fun getFavoritePackages(): List<String> {
        val raw = prefs.getString(KEY_FAVORITES, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("|").filter { it.isNotBlank() }.distinct()
    }

    fun saveFavoritePackages(packages: List<String>) {
        prefs.edit()
            .putString(KEY_FAVORITES, packages.distinct().joinToString("|"))
            .apply()
    }

    fun isFavorite(packageName: String): Boolean {
        return getFavoritePackages().contains(packageName)
    }

    fun toggleFavorite(packageName: String): Boolean {
        val current = getFavoritePackages().toMutableList()
        val added = if (current.contains(packageName)) {
            current.remove(packageName)
            false
        } else {
            current.add(packageName)
            true
        }
        saveFavoritePackages(current)
        return added
    }

    fun moveFavoriteToFront(packageName: String) {
        val current = getFavoritePackages().toMutableList()
        if (current.remove(packageName)) {
            current.add(0, packageName)
            saveFavoritePackages(current)
        }
    }

    fun recordLaunchedPackage(packageName: String) {
        val recent = getRecentPackages().toMutableList()
        recent.remove(packageName)
        recent.add(0, packageName)
        val trimmed = recent.take(10)
        prefs.edit()
            .putString(KEY_RECENT_LIST, trimmed.joinToString("|"))
            .putString(KEY_LAST_LAUNCHED, packageName)
            .apply()
    }

    fun getRecentPackages(): List<String> {
        val raw = prefs.getString(KEY_RECENT_LIST, "") ?: ""
        if (raw.isBlank()) return emptyList()
        return raw.split("|").filter { it.isNotBlank() }.distinct()
    }

    fun temporarilyAllowHomePkg(packageName: String) {
        val until = System.currentTimeMillis() + 20_000L
        prefs.edit()
            .putString(KEY_TEMP_ALLOW_PKG, packageName)
            .putLong(KEY_TEMP_ALLOW_UNTIL, until)
            .apply()
    }

    fun clearTemporaryHomeAllow() {
        prefs.edit()
            .remove(KEY_TEMP_ALLOW_PKG)
            .remove(KEY_TEMP_ALLOW_UNTIL)
            .apply()
    }

    fun isTemporarilyAllowedHomePkg(packageName: String): Boolean {
        val allowedPkg = prefs.getString(KEY_TEMP_ALLOW_PKG, null) ?: return false
        val until = prefs.getLong(KEY_TEMP_ALLOW_UNTIL, 0L)
        return allowedPkg == packageName && System.currentTimeMillis() < until
    }

    fun isAutoStartOnBoot(): Boolean {
        return prefs.getBoolean(KEY_AUTO_BOOT, true)
    }

    fun setAutoStartOnBoot(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_BOOT, enabled).apply()
    }

    fun ensureDefaultFavoritesIfFirstRun(allApps: List<AppItem>) {
        if (prefs.getBoolean(KEY_INITIALIZED, false) || allApps.isEmpty()) return

        val priorityKeywords = listOf(
            "youtube", "smarttube", "toffee", "bioscope", "ayna",
            "netflix", "disney", "vending", "prime", "kodi",
            "vlc", "mxtech", "chrome", "file"
        )

        val picked = mutableListOf<String>()
        for (keyword in priorityKeywords) {
            val match = allApps.firstOrNull { app ->
                !picked.contains(app.packageName) &&
                    (app.packageName.lowercase().contains(keyword) ||
                        app.label.lowercase().contains(keyword))
            }
            if (match != null) {
                picked.add(match.packageName)
                if (picked.size >= 7) break
            }
        }

        if (picked.size < 6) {
            for (app in allApps) {
                if (!picked.contains(app.packageName)) {
                    picked.add(app.packageName)
                    if (picked.size >= 6) break
                }
            }
        }

        saveFavoritePackages(picked)
        prefs.edit().putBoolean(KEY_INITIALIZED, true).apply()
    }

    companion object {
        private const val KEY_FAVORITES = "favorite_packages_ordered"
        private const val KEY_RECENT_LIST = "recent_packages_ordered"
        private const val KEY_LAST_LAUNCHED = "last_launched_pkg"
        private const val KEY_INITIALIZED = "defaults_initialized"
        private const val KEY_AUTO_BOOT = "auto_start_on_boot"
        private const val KEY_TEMP_ALLOW_PKG = "temp_allow_home_pkg"
        private const val KEY_TEMP_ALLOW_UNTIL = "temp_allow_home_until"
    }
}
