package com.tx3mini.mitvlauncher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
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
    private val loaderPool = Executors.newFixedThreadPool(3)

    private val iconBitmapCache = LruCache<String, Bitmap>(140)
    private val bannerBitmapCache = LruCache<String, Bitmap>(80)
    private val noBannerPackages = HashSet<String>()

    private val studioPalettes = arrayOf(
        intArrayOf(0xFF2B1D28.toInt(), 0xFF161C2A.toInt()), // Crimson Obsidian
        intArrayOf(0xFF1B2A38.toInt(), 0xFF141C2B.toInt()), // Ocean Slate
        intArrayOf(0xFF1E2B27.toInt(), 0xFF141D26.toInt()), // Emerald Night
        intArrayOf(0xFF2B241B.toInt(), 0xFF171D2B.toInt()), // Mi Warm Amber
        intArrayOf(0xFF231F36.toInt(), 0xFF141B29.toInt()), // Royal Indigo
        intArrayOf(0xFF28202F.toInt(), 0xFF151C2A.toInt())  // Plum Graphite
    )

    fun loadInstalledAppsAsync(
        onLoaded: (List<AppItem>) -> Unit,
        onPrewarmComplete: (() -> Unit)? = null
    ) {
        loaderPool.execute {
            val apps = queryAllLaunchableApps()
            mainHandler.post { onLoaded(apps) }

            // Pre-decode & pre-round all icons + banners into RAM so scrolling is 0.02ms sync!
            var newlyDecoded = false
            for (app in apps) {
                if (ensureVisualsCachedSync(app)) {
                    newlyDecoded = true
                }
            }
            if (newlyDecoded && onPrewarmComplete != null) {
                mainHandler.post { onPrewarmComplete() }
            }
        }
    }

    fun queryAllLaunchableApps(): List<AppItem> {
        val myPkg = context.packageName
        val map = LinkedHashMap<String, AppItem>()

        // 1. Android TV Leanback apps (preferred for 16:9 TV banners)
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

        // 2. Standard Android apps (essential on TX3 Mini for sideloaded APKs)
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

    fun getCachedIconBitmap(packageName: String): Bitmap? = iconBitmapCache.get(packageName)

    fun getCachedBannerBitmap(packageName: String): Bitmap? = bannerBitmapCache.get(packageName)

    fun hasKnownNoBanner(packageName: String): Boolean = synchronized(noBannerPackages) {
        noBannerPackages.contains(packageName)
    }

    fun getStudioColors(packageName: String): IntArray {
        val idx = abs(packageName.hashCode()) % studioPalettes.size
        return studioPalettes[idx]
    }

    fun loadVisualsAsync(
        app: AppItem,
        onResult: (packageName: String, banner: Bitmap?, icon: Bitmap?) -> Unit
    ) {
        val cachedBanner = bannerBitmapCache.get(app.packageName)
        val cachedIcon = iconBitmapCache.get(app.packageName)
        val knownNoBanner = hasKnownNoBanner(app.packageName)

        if ((cachedBanner != null || knownNoBanner) && cachedIcon != null) {
            onResult(app.packageName, cachedBanner, cachedIcon)
            return
        }

        loaderPool.execute {
            ensureVisualsCachedSync(app)
            val banner = bannerBitmapCache.get(app.packageName)
            val icon = iconBitmapCache.get(app.packageName)
            mainHandler.post {
                onResult(app.packageName, banner, icon)
            }
        }
    }

    private fun ensureVisualsCachedSync(app: AppItem): Boolean {
        var changed = false
        val pkg = app.packageName

        if (bannerBitmapCache.get(pkg) == null && !hasKnownNoBanner(pkg)) {
            val bannerDrawable = tryLoadBanner(app)
            if (bannerDrawable != null) {
                val bmp = renderRoundedBannerBitmap(bannerDrawable)
                bannerBitmapCache.put(pkg, bmp)
                changed = true
            } else {
                synchronized(noBannerPackages) {
                    noBannerPackages.add(pkg)
                }
            }
        }

        if (iconBitmapCache.get(pkg) == null) {
            val iconDrawable = tryLoadIcon(app)
            if (iconDrawable != null) {
                val bmp = renderIconBitmap(iconDrawable)
                iconBitmapCache.put(pkg, bmp)
                changed = true
            }
        }

        return changed
    }

    private fun renderRoundedBannerBitmap(drawable: Drawable): Bitmap {
        val outW = 320
        val outH = 180
        val raw = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val rawCanvas = Canvas(raw)
        drawable.setBounds(0, 0, outW, outH)
        drawable.draw(rawCanvas)

        val rounded = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(rounded)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(raw, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        val radius = 22f
        canvas.drawRoundRect(RectF(0f, 0f, outW.toFloat(), outH.toFloat()), radius, radius, paint)
        raw.recycle()
        return rounded
    }

    private fun renderIconBitmap(drawable: Drawable): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, size, size)
        drawable.draw(canvas)
        return bmp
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

    fun clearMemoryCaches() {
        iconBitmapCache.evictAll()
        bannerBitmapCache.evictAll()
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
