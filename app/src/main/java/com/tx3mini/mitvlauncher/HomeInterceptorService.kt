package com.tx3mini.mitvlauncher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.tx3mini.mitvlauncher.data.PrefsManager

/**
 * Permanent Home-Button & Firmware-Lock Override for TX3 Mini (Tanix Alice UX / MboxLauncher).
 * 1. Intercepts physical remote HOME key presses directly in onKeyEvent before stock launcher sees it.
 * 2. Watches TYPE_WINDOW_STATE_CHANGED so if locked firmware still opens stock launcher on boot
 *    or Home press, it immediately redirects to MainActivity with zero animation lag.
 */
class HomeInterceptorService : AccessibilityService() {

    private var cachedHomePackages: Set<String> = emptySet()
    private var lastCacheTimeMs = 0L
    private var lastRedirectTimeMs = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        refreshHomePackages()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_HOME) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                PrefsManager(this).clearTemporaryHomeAllow()
                launchOurHome()
            }
            return true
        }
        return false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName) return

        // Never interfere with Settings, Chooser Dialogs, Installers, Keyboards, or SystemUI
        val lower = pkg.lowercase()
        if (pkg == "android" ||
            lower.contains("settings") ||
            lower.contains("systemui") ||
            lower.contains("installer") ||
            lower.contains("permission") ||
            lower.contains("inputmethod") ||
            lower.contains("keyboard")
        ) {
            return
        }

        val className = event.className?.toString() ?: ""
        if (className.contains("ResolverActivity") || className.contains("ChooserActivity")) {
            return
        }

        val now = SystemClock.uptimeMillis()
        if (now - lastCacheTimeMs > 15_000L || cachedHomePackages.isEmpty()) {
            refreshHomePackages()
        }

        if (cachedHomePackages.contains(pkg)) {
            val prefs = PrefsManager(this)
            if (prefs.isTemporarilyAllowedHomePkg(pkg)) {
                return
            }
            if (now - lastRedirectTimeMs > 280L) {
                lastRedirectTimeMs = now
                launchOurHome()
            }
        }
    }

    override fun onInterrupt() {
        // No-op
    }

    private fun refreshHomePackages() {
        lastCacheTimeMs = SystemClock.uptimeMillis()
        try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
            }
            val list = packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            val set = HashSet<String>()
            for (ri in list) {
                val p = ri.activityInfo?.packageName ?: continue
                if (p != packageName && p != "android") {
                    set.add(p)
                }
            }
            // Known Tanix / Amlogic stock launcher package names as fallback
            set.add("com.droidlogic.mboxlauncher")
            set.add("com.droidlogic.launcher")
            set.add("com.tanix.launcher")
            set.add("com.alice.launcher")
            set.add("com.google.android.leanbacklauncher")
            set.add("com.google.android.tvlauncher")
            cachedHomePackages = set
        } catch (_: Exception) {
        }
    }

    private fun launchOurHome() {
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            }
            startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
