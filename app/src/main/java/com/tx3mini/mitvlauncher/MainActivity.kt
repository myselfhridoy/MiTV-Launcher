package com.tx3mini.mitvlauncher

import android.app.Activity
import android.app.ActivityManager
import android.app.Dialog
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.tx3mini.mitvlauncher.data.AppRepository
import com.tx3mini.mitvlauncher.data.PrefsManager
import com.tx3mini.mitvlauncher.model.AppItem
import com.tx3mini.mitvlauncher.ui.ChannelRowAdapter
import com.tx3mini.mitvlauncher.ui.DrawerGridAdapter
import com.tx3mini.mitvlauncher.ui.RowStripAdapter
import com.tx3mini.mitvlauncher.ui.TvGridRecyclerView
import com.tx3mini.mitvlauncher.util.DefaultLauncherHelper

class MainActivity : Activity() {

    private lateinit var repository: AppRepository
    private lateinit var prefs: PrefsManager
    private lateinit var channelAdapter: ChannelRowAdapter
    private lateinit var drawerAdapter: DrawerGridAdapter

    private lateinit var homeContainer: LinearLayout
    private lateinit var appsDrawerOverlay: LinearLayout
    private lateinit var btnSearch: LinearLayout
    private lateinit var btnSetDefault: TextView
    private lateinit var btnRamBoost: FrameLayout
    private lateinit var btnNetwork: FrameLayout
    private lateinit var ivNetIcon: ImageView
    private lateinit var btnSettings: FrameLayout
    private lateinit var rvChannels: TvGridRecyclerView

    private lateinit var btnCloseDrawer: TextView
    private lateinit var tvDrawerTitle: TextView
    private lateinit var rvAllAppsGrid: TvGridRecyclerView

    private var allApps: List<AppItem> = emptyList()
    private var initialFocusSet = false
    private var receiverRegistered = false

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            repository.clearMemoryCaches()
            refreshApps()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repository = AppRepository(applicationContext)
        prefs = PrefsManager(applicationContext)

        bindViews()
        setupLists()
        registerPackageChanges()
        refreshApps()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        if (this::appsDrawerOverlay.isInitialized && appsDrawerOverlay.visibility == View.VISIBLE) {
            closeAllAppsDrawer()
        }
    }

    override fun onResume() {
        super.onResume()
        DefaultLauncherHelper.ensureFakeHomeDisabled(this)
        prefs.clearTemporaryHomeAllow()
        updateSystemStatus()
        if (allApps.isNotEmpty()) {
            renderAllScreens()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == DefaultLauncherHelper.REQ_ROLE_HOME) {
            updateSystemStatus()
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try {
                unregisterReceiver(packageReceiver)
            } catch (_: Throwable) {
            }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    private fun bindViews() {
        homeContainer = findViewById(R.id.homeContainer)
        appsDrawerOverlay = findViewById(R.id.appsDrawerOverlay)
        btnSearch = findViewById(R.id.btnSearch)
        btnSetDefault = findViewById(R.id.btnSetDefault)
        btnRamBoost = findViewById(R.id.btnRamBoost)
        btnNetwork = findViewById(R.id.btnNetwork)
        ivNetIcon = findViewById(R.id.ivNetIcon)
        btnSettings = findViewById(R.id.btnSettings)
        rvChannels = findViewById(R.id.rvChannels)

        btnCloseDrawer = findViewById(R.id.btnCloseDrawer)
        tvDrawerTitle = findViewById(R.id.tvDrawerTitle)
        rvAllAppsGrid = findViewById(R.id.rvAllAppsGrid)

        btnSearch.setOnClickListener { triggerSearchOrOpenDrawer() }
        btnSetDefault.setOnClickListener { openDefaultLauncherSetup() }

        btnRamBoost.setOnClickListener { performQuickRamBoost() }
        btnRamBoost.setOnLongClickListener {
            openDefaultLauncherSetup()
            true
        }

        btnNetwork.setOnClickListener { openWifiOrNetworkSettings() }
        btnSettings.setOnClickListener { openSystemSettings() }
        btnSettings.setOnLongClickListener {
            openDefaultLauncherSetup()
            true
        }

        btnCloseDrawer.setOnClickListener { closeAllAppsDrawer() }
    }

    private fun computeGridColumns(): Int {
        val dm = resources.displayMetrics
        val widthDp = dm.widthPixels / dm.density
        return when {
            widthDp < 500f -> 3 // Mobile Portrait
            widthDp < 780f -> 4 // Compact Landscape / Tablet
            else -> 5           // 720p / 1080p TV Screen
        }
    }

    private fun setupLists() {
        channelAdapter = ChannelRowAdapter(
            repository = repository,
            onAppClick = { app -> repository.launchApp(app, prefs) },
            onAppOptions = { app -> showAppOptionsDialog(app) },
            onOpenAllAppsDrawer = { openAllAppsDrawer() }
        )

        rvChannels.layoutManager = LinearLayoutManager(this, LinearLayoutManager.VERTICAL, false)
        rvChannels.itemAnimator = null
        rvChannels.setItemViewCacheSize(6)
        rvChannels.adapter = channelAdapter

        drawerAdapter = DrawerGridAdapter(
            repository = repository,
            onAppClick = { app -> repository.launchApp(app, prefs) },
            onAppOptions = { app -> showAppOptionsDialog(app) }
        )

        val cols = computeGridColumns()
        rvAllAppsGrid.layoutManager = GridLayoutManager(this, cols).apply {
            isItemPrefetchEnabled = true
            initialPrefetchItemCount = cols * 2
        }
        rvAllAppsGrid.itemAnimator = null
        rvAllAppsGrid.setItemViewCacheSize(25)
        rvAllAppsGrid.recycledViewPool.setMaxRecycledViews(0, 35)
        rvAllAppsGrid.adapter = drawerAdapter
    }

    private fun refreshApps() {
        repository.loadInstalledAppsAsync(
            onLoaded = { loaded ->
                if (isFinishing || isDestroyed) return@loadInstalledAppsAsync
                allApps = loaded
                prefs.ensureDefaultFavoritesIfFirstRun(loaded)
                renderAllScreens()
                if (!initialFocusSet) {
                    initialFocusSet = true
                    rvChannels.post {
                        if (!isFinishing && !isDestroyed) {
                            focusFirstFavoriteOrAppsButton()
                        }
                    }
                }
            },
            onPrewarmComplete = {
                if (!isFinishing && !isDestroyed) {
                    channelAdapter.notifyDataSetChanged()
                    drawerAdapter.notifyDataSetChanged()
                }
            }
        )
    }

    private fun focusFirstFavoriteOrAppsButton() {
        // Avoid stealing touch mode on mobile phones unless D-Pad / TV non-touch mode is active
        if (rvChannels.isInTouchMode) return
        val row0 = rvChannels.getChildAt(0) ?: return
        val strip = row0.findViewById<ViewGroup>(R.id.rvRowItems)
        if (strip != null && strip.childCount > 0) {
            val firstCard = strip.getChildAt(0)?.findViewById<View>(R.id.cardRoot)
            if (firstCard != null) {
                firstCard.requestFocus()
                return
            }
        }
        row0.findViewById<View>(R.id.btnChannelCircle)?.requestFocus()
    }

    private fun renderAllScreens() {
        val byPkg = allApps.associateBy { it.packageName }
        val favApps = prefs.getFavoritePackages().mapNotNull { byPkg[it] }
        val favSet = favApps.map { it.packageName }.toHashSet()

        val recentApps = prefs.getRecentPackages().mapNotNull { byPkg[it] }
        val mediaPool = LinkedHashMap<String, AppItem>()
        for (r in recentApps) {
            mediaPool[r.packageName] = r
        }
        for (app in allApps) {
            if (repository.isMediaOrTvApp(app)) {
                mediaPool[app.packageName] = app
            }
        }
        if (mediaPool.size < 6) {
            for (app in allApps) {
                mediaPool[app.packageName] = app
                if (mediaPool.size >= 8) break
            }
        }

        val moreApps = allApps.filter { !mediaPool.containsKey(it.packageName) }
            .ifEmpty { allApps }

        val rows = listOf(
            ChannelRowAdapter.ChannelRow(
                id = 1L,
                title = getString(R.string.row_apps),
                circleBgRes = R.drawable.bg_red_circle_selector,
                iconRes = R.drawable.ic_grid_3x3_white,
                cardStyle = RowStripAdapter.CardStyle.BANNER_16_9,
                showAddTile = true,
                apps = favApps
            ),
            ChannelRowAdapter.ChannelRow(
                id = 2L,
                title = getString(R.string.row_media),
                circleBgRes = R.drawable.bg_white_circle_selector,
                iconRes = R.drawable.ic_play_clapper_red,
                cardStyle = RowStripAdapter.CardStyle.POSTER_2_3,
                showAddTile = false,
                apps = mediaPool.values.toList()
            ),
            ChannelRowAdapter.ChannelRow(
                id = 3L,
                title = getString(R.string.row_more_apps),
                circleBgRes = R.drawable.bg_white_circle_selector,
                iconRes = R.drawable.ic_layers_red,
                cardStyle = RowStripAdapter.CardStyle.POSTER_2_3,
                showAddTile = false,
                apps = moreApps
            )
        )

        channelAdapter.submitChannels(rows)
        drawerAdapter.submitData(allApps, favSet)
        tvDrawerTitle.text = "All Applications (${allApps.size})"
    }

    private fun openAllAppsDrawer() {
        appsDrawerOverlay.visibility = View.VISIBLE
        homeContainer.visibility = View.INVISIBLE
        rvAllAppsGrid.scrollToPosition(0)
        if (!rvAllAppsGrid.isInTouchMode) {
            rvAllAppsGrid.post {
                val firstTile = rvAllAppsGrid.getChildAt(0)?.findViewById<View>(R.id.cardRoot)
                (firstTile ?: btnCloseDrawer).requestFocus()
            }
        }
    }

    private fun closeAllAppsDrawer() {
        appsDrawerOverlay.visibility = View.GONE
        homeContainer.visibility = View.VISIBLE
        if (!rvChannels.isInTouchMode) {
            rvChannels.post {
                val row0Circle = rvChannels.getChildAt(0)?.findViewById<View>(R.id.btnChannelCircle)
                (row0Circle ?: btnSearch).requestFocus()
            }
        }
    }

    private fun triggerSearchOrOpenDrawer() {
        val searchCandidates = listOf(
            Intent(Intent.ACTION_SEARCH_LONG_PRESS),
            Intent(RecognizerIntent.ACTION_WEB_SEARCH).apply {
                putExtra(
                    RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                )
            }
        )
        for (intent in searchCandidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(packageManager) != null) {
                    startActivity(intent)
                    return
                }
            } catch (_: Throwable) {
            }
        }
        openAllAppsDrawer()
    }

    private fun updateSystemStatus() {
        val isSecured = DefaultLauncherHelper.isHomeFullySecured(this)
        btnSetDefault.visibility = if (isSecured) View.GONE else View.VISIBLE

        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val activeNet = cm.activeNetwork
            val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null

            when {
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ->
                    ivNetIcon.setImageResource(R.drawable.ic_ethernet)
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ->
                    ivNetIcon.setImageResource(R.drawable.ic_wifi)
                caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ->
                    ivNetIcon.setImageResource(R.drawable.ic_wifi)
                else -> {
                    @Suppress("DEPRECATION")
                    val legacyInfo = cm.activeNetworkInfo
                    @Suppress("DEPRECATION")
                    if (legacyInfo != null && legacyInfo.isConnected) {
                        if (legacyInfo.type == ConnectivityManager.TYPE_ETHERNET) {
                            ivNetIcon.setImageResource(R.drawable.ic_ethernet)
                        } else {
                            ivNetIcon.setImageResource(R.drawable.ic_wifi)
                        }
                    } else {
                        ivNetIcon.setImageResource(R.drawable.ic_offline)
                    }
                }
            }
        } catch (_: Throwable) {
            ivNetIcon.setImageResource(R.drawable.ic_wifi)
        }
    }

    private fun performQuickRamBoost() {
        System.gc()
        val ramStr = try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            "${memInfo.availMem / (1024L * 1024L)} MB Free"
        } catch (_: Throwable) {
            "Done"
        }
        Toast.makeText(
            this,
            "Memory cleaned • $ramStr (Hold OK for Home Lock)",
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun openDefaultLauncherSetup() {
        DefaultLauncherHelper.showSetDefaultDialog(this, prefs) {
            updateSystemStatus()
        }
    }

    private fun showAppOptionsDialog(app: AppItem) {
        val dialog = Dialog(this, R.style.PatchWallDialog)
        dialog.setContentView(R.layout.dialog_app_options)

        val ivIcon: ImageView = dialog.findViewById(R.id.ivDialogIcon)
        val tvTitle: TextView = dialog.findViewById(R.id.tvDialogTitle)
        val tvPkg: TextView = dialog.findViewById(R.id.tvDialogPkg)
        val btnOpen: TextView = dialog.findViewById(R.id.btnOptOpen)
        val btnFavToggle: TextView = dialog.findViewById(R.id.btnOptFavToggle)
        val btnFavFirst: TextView = dialog.findViewById(R.id.btnOptFavFirst)
        val btnAppInfo: TextView = dialog.findViewById(R.id.btnOptAppInfo)
        val btnDefaultHome: TextView = dialog.findViewById(R.id.btnOptDefaultHome)

        tvTitle.text = app.label
        tvPkg.text = app.packageName
        repository.loadVisualsAsync(app) { _, _, icon ->
            ivIcon.setImageBitmap(icon)
        }

        val isFav = prefs.isFavorite(app.packageName)
        btnFavToggle.setText(if (isFav) R.string.opt_fav_remove else R.string.opt_fav_add)
        btnFavFirst.visibility = if (isFav) View.VISIBLE else View.GONE

        btnOpen.setOnClickListener {
            dialog.dismiss()
            repository.launchApp(app, prefs)
        }

        btnFavToggle.setOnClickListener {
            val added = prefs.toggleFavorite(app.packageName)
            dialog.dismiss()
            renderAllScreens()
            val msg = if (added) "Pinned to Apps row" else "Removed from Apps row"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        btnFavFirst.setOnClickListener {
            prefs.moveFavoriteToFront(app.packageName)
            dialog.dismiss()
            renderAllScreens()
            Toast.makeText(this, "Moved to front of Apps row", Toast.LENGTH_SHORT).show()
        }

        btnAppInfo.setOnClickListener {
            dialog.dismiss()
            openAppDetails(app.packageName)
        }

        btnDefaultHome.setOnClickListener {
            dialog.dismiss()
            openDefaultLauncherSetup()
        }

        dialog.show()
        if (!rvChannels.isInTouchMode) {
            btnOpen.requestFocus()
        }
    }

    private fun openAppDetails(packageName: String) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Throwable) {
            openSystemSettings()
        }
    }

    private fun openWifiOrNetworkSettings() {
        val candidates = listOf(
            Intent(Settings.ACTION_WIFI_SETTINGS),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        startFirstWorkingIntent(candidates)
    }

    private fun openSystemSettings() {
        val droidLogicIntent = Intent().apply {
            component = ComponentName(
                "com.droidlogic.tv.settings",
                "com.droidlogic.tv.settings.MainSettings"
            )
        }
        val candidates = listOf(
            Intent(Settings.ACTION_SETTINGS),
            droidLogicIntent
        )
        startFirstWorkingIntent(candidates)
    }

    private fun startFirstWorkingIntent(intents: List<Intent>) {
        for (intent in intents) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(packageManager) != null) {
                    startActivity(intent)
                    return
                }
            } catch (_: Throwable) {
            }
        }
        Toast.makeText(this, "Settings unavailable", Toast.LENGTH_SHORT).show()
    }

    private fun registerPackageChanges() {
        try {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(packageReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(packageReceiver, filter)
            }
            receiverRegistered = true
        } catch (_: Throwable) {
            receiverRegistered = false
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (appsDrawerOverlay.visibility == View.VISIBLE) {
                closeAllAppsDrawer()
            } else {
                rvChannels.scrollToPosition(0)
                focusFirstFavoriteOrAppsButton()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (appsDrawerOverlay.visibility == View.VISIBLE) {
            closeAllAppsDrawer()
        } else {
            rvChannels.scrollToPosition(0)
        }
    }
}
