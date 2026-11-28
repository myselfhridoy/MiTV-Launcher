package com.tx3mini.mitvlauncher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.widget.Toast
import com.tx3mini.mitvlauncher.model.AppItem
import java.util.concurrent.Executors
import kotlin.math.abs

class AppRepository(private val context: Context) {

    private val pm: PackageManager = context.packageManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val loaderPool = Executors.newFixedThreadPool(2)

    private val iconCache = LruCache<String, Drawable>(120)
    private val bannerCache = LruCache<String, Drawable>(60)
    private val noBannerPackages = HashSet<String>()

    fun loadInstalledAppsAsync(onLoaded: (List<AppItem>) -> Unit) {
        loaderPool.execute {
            val apps = queryAllLaunchableApps()
            mainHandler.post { onLoaded(apps) }
        }
    }

    fun queryAllLaunchableApps(): List<AppItem> {
        val myPkg = context.packageName
        val map = LinkedHashMap<String, AppItem>()

        // 1. Query Android TV Leanback apps first (preferred for 16:9 TV banners)
        val leanbackIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        val leanbackList: List<ResolveInfo> = try {
            pm.queryIntentActivities(leanbackIntent, 0)
        } catch (_: Exception) {
            emptyList()
        }

        for (ri in leanbackList) {
            val ai = ri.activityInfo ?: continue
            val pkg = ai.packageName ?: continue
            if (pkg == myPkg) continue
            val label = ri.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
            map[pkg] = AppItem(
                packageName = pkg,
                activityName = ai.name,
                label = label,
                isLeanback = true
            )
        }

        // 2. Query standard Android apps (essential on TX3 Mini for sideloaded APKs!)
        val standardIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val standardList: List<ResolveInfo> = try {
            pm.queryIntentActivities(standardIntent, 0)
        } catch (_: Exception) {
            emptyList()
        }

        for (ri in standardList) {
            val ai = ri.activityInfo ?: continue
            val pkg = ai.packageName ?: continue
            if (pkg == myPkg || map.containsKey(pkg)) continue
            val label = ri.loadLabel(pm)?.toString()?.trim().takeUnless { it.isNullOrEmpty() } ?: pkg
            map[pkg] = AppItem(
                packageName = pkg,
                activityName = ai.name,
                label = label,
                isLeanback = false
            )
        }

        return map.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    fun getCachedIcon(packageName: String): Drawable? = iconCache.get(packageName)

    fun getCachedBanner(packageName: String): Drawable? = bannerCache.get(packageName)

    fun hasKnownNoBanner(packageName: String): Boolean = synchronized(noBannerPackages) {
        noBannerPackages.contains(packageName)
    }

    fun loadVisualsAsync(
        app: AppItem,
        onResult: (packageName: String, banner: Drawable?, icon: Drawable?) -> Unit
    ) {
        val cachedBanner = bannerCache.get(app.packageName)
        val cachedIcon = iconCache.get(app.packageName)
        val knownNoBanner = hasKnownNoBanner(app.packageName)

        if ((cachedBanner != null || knownNoBanner) && cachedIcon != null) {
            onResult(app.packageName, cachedBanner, cachedIcon)
            return
        }

        loaderPool.execute {
            var banner: Drawable? = cachedBanner
            if (banner == null && !knownNoBanner) {
                banner = tryLoadBanner(app)
                if (banner != null) {
                    bannerCache.put(app.packageName, banner)
                } else {
                    synchronized(noBannerPackages) {
                        noBannerPackages.add(app.packageName)
                    }
                }
            }

            var icon: Drawable? = cachedIcon
            if (icon == null) {
                icon = tryLoadIcon(app)
                if (icon != null) {
                    iconCache.put(app.packageName, icon)
                }
            }

            mainHandler.post {
                onResult(app.packageName, banner, icon)
            }
        }
    }

    private fun tryLoadBanner(app: AppItem): Drawable? {
        return try {
            val comp = ComponentName(app.packageName, app.activityName)
            val actBanner = pm.getActivityInfo(comp, 0).loadBanner(pm)
            actBanner ?: pm.getApplicationInfo(app.packageName, 0).loadBanner(pm)
        } catch (_: Exception) {
            try {
                pm.getApplicationBanner(app.packageName)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun tryLoadIcon(app: AppItem): Drawable? {
        return try {
            val comp = ComponentName(app.packageName, app.activityName)
            pm.getActivityIcon(comp)
        } catch (_: Exception) {
            try {
                pm.getApplicationIcon(app.packageName)
            } catch (_: Exception) {
                null
            }
        }
    }

    fun createStudioCardBackground(packageName: String, cornerRadiusPx: Float): GradientDrawable {
        val palettes = arrayOf(
            intArrayOf(0xFF2B1D28.toInt(), 0xFF171D2B.toInt()), // Crimson Obsidian
            intArrayOf(0xFF1B2A38.toInt(), 0xFF141C2B.toInt()), // Ocean Slate
            intArrayOf(0xFF1E2B27.toInt(), 0xFF141D26.toInt()), // Emerald Night
            intArrayOf(0xFF2B241B.toInt(), 0xFF171D2B.toInt()), // Mi Warm Amber
            intArrayOf(0xFF231F36.toInt(), 0xFF141B29.toInt()), // Royal Indigo
            intArrayOf(0xFF28202F.toInt(), 0xFF151C2A.toInt())  // Plum Graphite
        )
        val idx = abs(packageName.hashCode()) % palettes.size
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            palettes[idx]
        ).apply {
            cornerRadius = cornerRadiusPx
        }
    }

    fun clearMemoryCaches() {
        iconCache.evictAll()
        bannerCache.evictAll()
        synchronized(noBannerPackages) {
            noBannerPackages.clear()
        }
    }

    fun launchApp(app: AppItem, prefs: PrefsManager) {
        try {
            val intent = pm.getLeanbackLaunchIntentForPackage(app.packageName)
                ?: pm.getLaunchIntentForPackage(app.packageName)
                ?: Intent(Intent.ACTION_MAIN).apply {
                    component = ComponentName(app.packageName, app.activityName)
                }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            prefs.setLastLaunchedPackage(app.packageName)
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Cannot open ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }
}
