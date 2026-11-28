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
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import com.tx3mini.mitvlauncher.data.AppRepository
import com.tx3mini.mitvlauncher.data.PrefsManager
import com.tx3mini.mitvlauncher.model.AppItem
import com.tx3mini.mitvlauncher.ui.HomeAdapter
import com.tx3mini.mitvlauncher.ui.TvGridRecyclerView
import com.tx3mini.mitvlauncher.util.DefaultLauncherHelper

class MainActivity : Activity() {

    private lateinit var repository: AppRepository
    private lateinit var prefs: PrefsManager
    private lateinit var homeAdapter: HomeAdapter
    private lateinit var gridLayoutManager: GridLayoutManager

    private lateinit var tabHome: TextView
    private lateinit var tabApps: TextView
    private lateinit var tabFavorites: TextView
    private lateinit var btnSetDefault: TextView
    private lateinit var btnRamBoost: LinearLayout
    private lateinit var tvRamInfo: TextView
    private lateinit var btnNetwork: LinearLayout
    private lateinit var ivNetIcon: ImageView
    private lateinit var tvNetLabel: TextView
    private lateinit var btnSettings: FrameLayout
    private lateinit var rvMain: TvGridRecyclerView

    private var allApps: List<AppItem> = emptyList()
    private var currentTab: HomeAdapter.TabMode = HomeAdapter.TabMode.HOME
    private var initialFocusSet = false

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

        bindHeaderViews()
        setupRecyclerView()
        registerPackageChanges()
        refreshApps()
    }

    override fun onResume() {
        super.onResume()
        DefaultLauncherHelper.ensureFakeHomeDisabled(this)
        updateSystemStatus()
        if (allApps.isNotEmpty()) {
            renderCurrentTab()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == DefaultLauncherHelper.REQ_ROLE_HOME) {
            updateSystemStatus()
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(packageReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    private fun bindHeaderViews() {
        tabHome = findViewById(R.id.tabHome)
        tabApps = findViewById(R.id.tabApps)
        tabFavorites = findViewById(R.id.tabFavorites)
        btnSetDefault = findViewById(R.id.btnSetDefault)
        btnRamBoost = findViewById(R.id.btnRamBoost)
        tvRamInfo = findViewById(R.id.tvRamInfo)
        btnNetwork = findViewById(R.id.btnNetwork)
        ivNetIcon = findViewById(R.id.ivNetIcon)
        tvNetLabel = findViewById(R.id.tvNetLabel)
        btnSettings = findViewById(R.id.btnSettings)
        rvMain = findViewById(R.id.rvMain)

        tabHome.setOnClickListener { switchTab(HomeAdapter.TabMode.HOME) }
        tabApps.setOnClickListener { switchTab(HomeAdapter.TabMode.APPS) }
        tabFavorites.setOnClickListener { switchTab(HomeAdapter.TabMode.FAVORITES) }

        btnSetDefault.setOnClickListener { openDefaultLauncherSetup() }
        btnRamBoost.setOnClickListener { performQuickRamBoost() }
        btnNetwork.setOnClickListener { openWifiOrNetworkSettings() }
        btnSettings.setOnClickListener { openSystemSettings() }
        btnSettings.setOnLongClickListener {
            openDefaultLauncherSetup()
            true
        }

        updateTabHighlight()
    }

    private fun setupRecyclerView() {
        val spanCount = 5
        homeAdapter = HomeAdapter(
            repository = repository,
            onAppClick = { app ->
                repository.launchApp(app, prefs)
            },
            onAppOptions = { app ->
                showAppOptionsDialog(app)
            },
            onOpenAllAppsTab = {
                switchTab(HomeAdapter.TabMode.APPS)
            },
            onOpenSettings = {
                openSystemSettings()
            },
            onOpenDefaultHomeSetup = {
                openDefaultLauncherSetup()
            }
        )

        gridLayoutManager = GridLayoutManager(this, spanCount).apply {
            isItemPrefetchEnabled = true
            initialPrefetchItemCount = 10
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int): Int {
                    return homeAdapter.getSpanSize(position, spanCount)
                }
            }
        }

        rvMain.layoutManager = gridLayoutManager
        rvMain.itemAnimator = null
        rvMain.setHasFixedSize(false)
        rvMain.setItemViewCacheSize(25)
        rvMain.recycledViewPool.setMaxRecycledViews(HomeAdapter.TYPE_APP_TILE, 35)
        rvMain.adapter = homeAdapter
    }

    private fun refreshApps() {
        repository.loadInstalledAppsAsync(
            onLoaded = { loaded ->
                allApps = loaded
                prefs.ensureDefaultFavoritesIfFirstRun(loaded)
                renderCurrentTab()
                if (!initialFocusSet) {
                    initialFocusSet = true
                    rvMain.post {
                        val firstChild = rvMain.getChildAt(0)
                        val hero = firstChild?.findViewById<View>(R.id.cardHeroFeatured)
                        when {
                            hero != null -> hero.requestFocus()
                            firstChild != null -> firstChild.requestFocus()
                            else -> tabHome.requestFocus()
                        }
                    }
                }
            },
            onPrewarmComplete = {
                homeAdapter.notifyDataSetChanged()
            }
        )
    }

    private fun switchTab(newTab: HomeAdapter.TabMode) {
        if (currentTab == newTab) {
            rvMain.scrollToPosition(0)
            return
        }
        currentTab = newTab
        updateTabHighlight()
        renderCurrentTab()
        rvMain.scrollToPosition(0)
    }

    private fun updateTabHighlight() {
        tabHome.isSelected = currentTab == HomeAdapter.TabMode.HOME
        tabApps.isSelected = currentTab == HomeAdapter.TabMode.APPS
        tabFavorites.isSelected = currentTab == HomeAdapter.TabMode.FAVORITES

        val activeColor = resources.getColor(R.color.text_primary, theme)
        val inactiveColor = resources.getColor(R.color.text_secondary, theme)

        tabHome.setTextColor(if (tabHome.isSelected) activeColor else inactiveColor)
        tabApps.setTextColor(if (tabApps.isSelected) activeColor else inactiveColor)
        tabFavorites.setTextColor(if (tabFavorites.isSelected) activeColor else inactiveColor)
    }

    private fun renderCurrentTab() {
        val byPkg = allApps.associateBy { it.packageName }
        val favApps = prefs.getFavoritePackages().mapNotNull { byPkg[it] }
        val featuredApp = prefs.getLastLaunchedPackage()?.let { byPkg[it] }
            ?: favApps.firstOrNull()
            ?: allApps.firstOrNull()

        homeAdapter.submitData(
            mode = currentTab,
            allApps = allApps,
            favoriteApps = favApps,
            featuredApp = featuredApp
        )
    }

    private fun updateSystemStatus() {
        // 0. Show prominent "Set Default" pill until Mi TV Home is the active Home Launcher
        val isDefault = DefaultLauncherHelper.isDefaultLauncher(this)
        btnSetDefault.visibility = if (isDefault) View.GONE else View.VISIBLE

        // 1. Live Free RAM on TX3 Mini
        try {
            val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            val memInfo = ActivityManager.MemoryInfo()
            am.getMemoryInfo(memInfo)
            val availMb = memInfo.availMem / (1024L * 1024L)
            tvRamInfo.text = "${availMb}MB Free"
        } catch (_: Exception) {
            tvRamInfo.text = "Boost"
        }

        // 2. Network Status (LAN Ethernet vs Wi-Fi vs Offline)
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val activeNet = cm.activeNetwork
            val caps = if (activeNet != null) cm.getNetworkCapabilities(activeNet) else null

            when {
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> {
                    ivNetIcon.setImageResource(R.drawable.ic_ethernet)
                    tvNetLabel.setText(R.string.net_lan)
                }
                caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> {
                    ivNetIcon.setImageResource(R.drawable.ic_wifi)
                    tvNetLabel.setText(R.string.net_wifi)
                }
                caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> {
                    ivNetIcon.setImageResource(R.drawable.ic_wifi)
                    tvNetLabel.setText(R.string.net_wifi)
                }
                else -> {
                    @Suppress("DEPRECATION")
                    val legacyInfo = cm.activeNetworkInfo
                    @Suppress("DEPRECATION")
                    if (legacyInfo != null && legacyInfo.isConnected) {
                        if (legacyInfo.type == ConnectivityManager.TYPE_ETHERNET) {
                            ivNetIcon.setImageResource(R.drawable.ic_ethernet)
                            tvNetLabel.setText(R.string.net_lan)
                        } else {
                            ivNetIcon.setImageResource(R.drawable.ic_wifi)
                            tvNetLabel.setText(R.string.net_wifi)
                        }
                    } else {
                        ivNetIcon.setImageResource(R.drawable.ic_offline)
                        tvNetLabel.setText(R.string.net_offline)
                    }
                }
            }
        } catch (_: Exception) {
            ivNetIcon.setImageResource(R.drawable.ic_wifi)
            tvNetLabel.setText(R.string.net_wifi)
        }
    }

    private fun performQuickRamBoost() {
        System.gc()
        updateSystemStatus()
        Toast.makeText(
            this,
            "RAM optimized • ${tvRamInfo.text}",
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
            renderCurrentTab()
            val msg = if (added) "Added to Favorites" else "Removed from Favorites"
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }

        btnFavFirst.setOnClickListener {
            prefs.moveFavoriteToFront(app.packageName)
            dialog.dismiss()
            renderCurrentTab()
            Toast.makeText(this, "Moved to front of Favorites", Toast.LENGTH_SHORT).show()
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
        btnOpen.requestFocus()
    }

    private fun openAppDetails(packageName: String) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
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
            } catch (_: Exception) {
            }
        }
        Toast.makeText(this, "Settings unavailable", Toast.LENGTH_SHORT).show()
    }

    private fun registerPackageChanges() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        registerReceiver(packageReceiver, filter)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (currentTab != HomeAdapter.TabMode.HOME) {
                switchTab(HomeAdapter.TabMode.HOME)
                tabHome.requestFocus()
            } else {
                rvMain.scrollToPosition(0)
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (currentTab != HomeAdapter.TabMode.HOME) {
            switchTab(HomeAdapter.TabMode.HOME)
        } else {
            rvMain.scrollToPosition(0)
        }
    }
}
