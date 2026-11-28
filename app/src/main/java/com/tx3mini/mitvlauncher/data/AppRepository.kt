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
    private val loaderPool = Executors.newFixedThreadPool(2)

    private val iconBitmapCache = LruCache<String, Bitmap>(160)
    private val bannerBitmapCache = LruCache<String, Bitmap>(80)
    private val noBannerPackages = HashSet<String>()

    private val bannerPalettes = arrayOf(
        intArrayOf(0xFF28354A.toInt(), 0xFF192231.toInt()),
        intArrayOf(0xFF3A2029.toInt(), 0xFF1E1722.toInt()),
        intArrayOf(0xFF1A3A3A.toInt(), 0xFF142229.toInt()),
        intArrayOf(0xFF2B2742.toInt(), 0xFF18192B.toInt()),
        intArrayOf(0xFF382B1E.toInt(), 0xFF1E1B18.toInt()),
        intArrayOf(0xFF1E3246.toInt(), 0xFF141E2B.toInt())
    )

    private val posterPalettes = arrayOf(
        intArrayOf(0xFF1E3A5F.toInt(), 0xFF0F172A.toInt()),
        intArrayOf(0xFF4C1D24.toInt(), 0xFF181118.toInt()),
        intArrayOf(0xFF143D36.toInt(), 0xFF0D1B1E.toInt()),
        intArrayOf(0xFF3B234A.toInt(), 0xFF151221.toInt()),
        intArrayOf(0xFF4A2C18.toInt(), 0xFF1A1412.toInt()),
        intArrayOf(0xFF233246.toInt(), 0xFF101622.toInt()),
        intArrayOf(0xFF3F1E36.toInt(), 0xFF16111C.toInt())
    )

    fun loadInstalledAppsAsync(
        onLoaded: (List<AppItem>) -> Unit,
        onPrewarmComplete: (() -> Unit)? = null
    ) {
        loaderPool.execute {
            try {
                val apps = queryAllLaunchableApps()
                mainHandler.post { onLoaded(apps) }

                // Pre-warm first 50 apps (covers 100% of TV boxes while staying gentle on phones with 200+ apps!)
                var newlyDecoded = false
                for (app in apps.take(50)) {
                    if (ensureVisualsCachedSync(app)) {
                        newlyDecoded = true
                    }
                }
                if (newlyDecoded && onPrewarmComplete != null) {
                    mainHandler.post { onPrewarmComplete() }
                }
            } catch (_: Throwable) {
            }
        }
    }

    fun queryAllLaunchableApps(): List<AppItem> {
        val myPkg = context.packageName
        val map = LinkedHashMap<String, AppItem>()

        val leanbackIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        }
        val leanbackList: List<ResolveInfo> = try {
            pm.queryIntentActivities(leanbackIntent, 0)
        } catch (_: Throwable) {
            emptyList()
        }

        for (ri in leanbackList) {
            val ai = ri.activityInfo ?: continue
            val pkg = ai.packageName ?: continue
            if (pkg == myPkg) continue
            val label = try {
                ri.loadLabel(pm)?.toString()?.trim()
            } catch (_: Throwable) {
                null
            }.takeUnless { it.isNullOrEmpty() } ?: pkg
            map[pkg] = AppItem(
                packageName = pkg,
                activityName = ai.name,
                label = label,
                isLeanback = true
            )
        }

        val standardIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val standardList: List<ResolveInfo> = try {
            pm.queryIntentActivities(standardIntent, 0)
        } catch (_: Throwable) {
            emptyList()
        }

        for (ri in standardList) {
            val ai = ri.activityInfo ?: continue
            val pkg = ai.packageName ?: continue
            if (pkg == myPkg || map.containsKey(pkg)) continue
            val label = try {
                ri.loadLabel(pm)?.toString()?.trim()
            } catch (_: Throwable) {
                null
            }.takeUnless { it.isNullOrEmpty() } ?: pkg
            map[pkg] = AppItem(
                packageName = pkg,
                activityName = ai.name,
                label = label,
                isLeanback = false
            )
        }

        return map.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    fun isMediaOrTvApp(app: AppItem): Boolean {
        val text = "${app.packageName} ${app.label}".lowercase()
        val excludedTools = arrayOf(
            "vpn", "studio", "cloner", "apk", "split", "auth",
            "cleaner", "security", "settings", "keyboard", "calculator"
        )
        if (excludedTools.any { text.contains(it) }) return false
        if (app.isLeanback) return true
        val mediaWords = arrayOf(
            "tv", "tube", "video", "movie", "film", "cinema", "netflix",
            "toffee", "bioscope", "chorki", "hoichoi", "ayna", "bongo",
            "tsports", "rabbithole", "jagobd", "prime", "disney",
            "kodi", "vlc", "player", "mxtech", "iptv", "stream", "music",
            "spotify", "youtube", "cast", "plex", "jellyfin", "live"
        )
        return mediaWords.any { text.contains(it) }
    }

    fun getCachedIconBitmap(packageName: String): Bitmap? = iconBitmapCache.get(packageName)

    fun getCachedBannerBitmap(packageName: String): Bitmap? = bannerBitmapCache.get(packageName)

    fun hasKnownNoBanner(packageName: String): Boolean = synchronized(noBannerPackages) {
        noBannerPackages.contains(packageName)
    }

    fun getStudioColors(packageName: String): IntArray {
        val lower = packageName.lowercase()
        return when {
            lower.contains("youtube") || lower.contains("vending") || lower.contains("chrome") ->
                intArrayOf(0xFFF8FAFC.toInt(), 0xFFE2E8F0.toInt())
            lower.contains("netflix") ->
                intArrayOf(0xFF2B1115.toInt(), 0xFF140B0E.toInt())
            lower.contains("toffee") ->
                intArrayOf(0xFF591646.toInt(), 0xFF2B0B24.toInt())
            lower.contains("bioscope") ->
                intArrayOf(0xFF10374A.toInt(), 0xFF091D29.toInt())
            lower.contains("ayna") ->
                intArrayOf(0xFF0E4235.toInt(), 0xFF08241D.toInt())
            lower.contains("prime") || lower.contains("amazon") ->
                intArrayOf(0xFF0E79B2.toInt(), 0xFF0A4D78.toInt())
            lower.contains("disney") ->
                intArrayOf(0xFF112454.toInt(), 0xFF0A1433.toInt())
            else -> bannerPalettes[abs(packageName.hashCode()) % bannerPalettes.size]
        }
    }

    fun isLightStudioCard(packageName: String): Boolean {
        val lower = packageName.lowercase()
        return lower.contains("youtube") || lower.contains("vending") || lower.contains("chrome")
    }

    fun getPosterColors(packageName: String): IntArray {
        val idx = abs(packageName.hashCode() * 31) % posterPalettes.size
        return posterPalettes[idx]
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
            try {
                ensureVisualsCachedSync(app)
                val banner = bannerBitmapCache.get(app.packageName)
                val icon = iconBitmapCache.get(app.packageName)
                mainHandler.post {
                    onResult(app.packageName, banner, icon)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun ensureVisualsCachedSync(app: AppItem): Boolean {
        var changed = false
        val pkg = app.packageName

        try {
            if (bannerBitmapCache.get(pkg) == null && !hasKnownNoBanner(pkg)) {
                val bannerDrawable = tryLoadBanner(app)
                val bmp = if (bannerDrawable != null) renderRoundedBannerBitmap(bannerDrawable) else null
                if (bmp != null) {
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
                val bmp = if (iconDrawable != null) renderIconBitmap(iconDrawable) else null
                if (bmp != null) {
                    iconBitmapCache.put(pkg, bmp)
                    changed = true
                }
            }
        } catch (_: Throwable) {
        }

        return changed
    }

    private fun renderRoundedBannerBitmap(drawable: Drawable): Bitmap? {
        return try {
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
            val radius = 16f
            canvas.drawRoundRect(RectF(0f, 0f, outW.toFloat(), outH.toFloat()), radius, radius, paint)
            raw.recycle()
            rounded
        } catch (_: Throwable) {
            null
        }
    }

    private fun renderIconBitmap(drawable: Drawable): Bitmap? {
        return try {
            val size = 96
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bmp
        } catch (_: Throwable) {
            null
        }
    }

    private fun tryLoadBanner(app: AppItem): Drawable? {
        return try {
            val comp = ComponentName(app.packageName, app.activityName)
            val actBanner = pm.getActivityInfo(comp, 0).loadBanner(pm)
            actBanner ?: pm.getApplicationInfo(app.packageName, 0).loadBanner(pm)
        } catch (_: Throwable) {
            try {
                pm.getApplicationBanner(app.packageName)
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun tryLoadIcon(app: AppItem): Drawable? {
        return try {
            val comp = ComponentName(app.packageName, app.activityName)
            pm.getActivityIcon(comp)
        } catch (_: Throwable) {
            try {
                pm.getApplicationIcon(app.packageName)
            } catch (_: Throwable) {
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
            prefs.temporarilyAllowHomePkg(app.packageName)
            prefs.recordLaunchedPackage(app.packageName)

            val intent = pm.getLeanbackLaunchIntentForPackage(app.packageName)
                ?: pm.getLaunchIntentForPackage(app.packageName)
                ?: Intent(Intent.ACTION_MAIN).apply {
                    component = ComponentName(app.packageName, app.activityName)
                }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Throwable) {
            Toast.makeText(context, "Cannot open ${app.label}", Toast.LENGTH_SHORT).show()
        }
    }
}
