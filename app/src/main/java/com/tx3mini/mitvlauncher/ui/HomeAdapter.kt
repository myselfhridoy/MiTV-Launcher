package com.tx3mini.mitvlauncher.ui

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tx3mini.mitvlauncher.R
import com.tx3mini.mitvlauncher.data.AppRepository
import com.tx3mini.mitvlauncher.model.AppItem

class HomeAdapter(
    private val repository: AppRepository,
    private val onAppClick: (AppItem) -> Unit,
    private val onAppOptions: (AppItem) -> Unit,
    private val onOpenAllAppsTab: () -> Unit,
    private val onOpenSettings: () -> Unit,
    private val onOpenDefaultHomeSetup: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    enum class TabMode { HOME, APPS, FAVORITES }

    sealed class RowItem {
        data class Spotlight(val featuredApp: AppItem?, val totalAppsCount: Int) : RowItem()
        data class FavoritesStrip(val favorites: List<AppItem>) : RowItem()
        data class SectionHeader(val title: String, val rightHint: String) : RowItem()
        data class AppGridTile(val app: AppItem, val isFavorite: Boolean) : RowItem()
    }

    private val rows = ArrayList<RowItem>()

    init {
        setHasStableIds(true)
    }

    fun submitData(
        mode: TabMode,
        allApps: List<AppItem>,
        favoriteApps: List<AppItem>,
        featuredApp: AppItem?
    ) {
        rows.clear()
        val favSet = favoriteApps.map { it.packageName }.toHashSet()

        when (mode) {
            TabMode.HOME -> {
                rows.add(RowItem.Spotlight(featuredApp, allApps.size))
                if (favoriteApps.isNotEmpty()) {
                    rows.add(RowItem.FavoritesStrip(favoriteApps))
                }
                rows.add(
                    RowItem.SectionHeader(
                        title = "All Applications (${allApps.size})",
                        rightHint = "Hold OK / Menu for options"
                    )
                )
                for (app in allApps) {
                    rows.add(RowItem.AppGridTile(app, favSet.contains(app.packageName)))
                }
            }

            TabMode.APPS -> {
                rows.add(
                    RowItem.SectionHeader(
                        title = "All Installed Apps (${allApps.size})",
                        rightHint = "Hold OK / Menu to pin to Favorites"
                    )
                )
                for (app in allApps) {
                    rows.add(RowItem.AppGridTile(app, favSet.contains(app.packageName)))
                }
            }

            TabMode.FAVORITES -> {
                val hint = if (favoriteApps.isEmpty()) {
                    "Go to Apps and hold OK on any app to add"
                } else {
                    "Hold OK / Menu to reorder or remove"
                }
                rows.add(
                    RowItem.SectionHeader(
                        title = "My Favorites (${favoriteApps.size})",
                        rightHint = hint
                    )
                )
                for (app in favoriteApps) {
                    rows.add(RowItem.AppGridTile(app, true))
                }
            }
        }

        notifyDataSetChanged()
    }

    override fun getItemId(position: Int): Long {
        return when (val item = rows[position]) {
            is RowItem.Spotlight -> -100L
            is RowItem.FavoritesStrip -> -200L
            is RowItem.SectionHeader -> -300L - item.title.hashCode()
            is RowItem.AppGridTile -> item.app.packageName.hashCode().toLong()
        }
    }

    fun getSpanSize(position: Int, maxSpans: Int): Int {
        if (position !in rows.indices) return maxSpans
        return when (rows[position]) {
            is RowItem.Spotlight,
            is RowItem.FavoritesStrip,
            is RowItem.SectionHeader -> maxSpans
            is RowItem.AppGridTile -> 1
        }
    }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int {
        return when (rows[position]) {
            is RowItem.Spotlight -> TYPE_SPOTLIGHT
            is RowItem.FavoritesStrip -> TYPE_FAVORITES
            is RowItem.SectionHeader -> TYPE_HEADER
            is RowItem.AppGridTile -> TYPE_APP_TILE
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_SPOTLIGHT -> SpotlightHolder(
                inflater.inflate(R.layout.item_spotlight_row, parent, false)
            )
            TYPE_FAVORITES -> FavoritesRowHolder(
                inflater.inflate(R.layout.item_favorites_section, parent, false)
            )
            TYPE_HEADER -> SectionHeaderHolder(
                inflater.inflate(R.layout.item_section_header, parent, false)
            )
            else -> GridAppHolder(
                inflater.inflate(R.layout.item_app_card_grid, parent, false)
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = rows[position]) {
            is RowItem.Spotlight -> (holder as SpotlightHolder).bind(item)
            is RowItem.FavoritesStrip -> (holder as FavoritesRowHolder).bind(item)
            is RowItem.SectionHeader -> (holder as SectionHeaderHolder).bind(item)
            is RowItem.AppGridTile -> (holder as GridAppHolder).bind(item)
        }
    }

    inner class SpotlightHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardHero: FrameLayout = itemView.findViewById(R.id.cardHeroFeatured)
        private val ivHeroBanner: ImageView = itemView.findViewById(R.id.ivHeroBanner)
        private val ivHeroIcon: ImageView = itemView.findViewById(R.id.ivHeroIcon)
        private val tvHeroTitle: TextView = itemView.findViewById(R.id.tvHeroTitle)
        private val cardAllApps: FrameLayout = itemView.findViewById(R.id.cardHeroAllApps)
        private val tvAllAppsCount: TextView = itemView.findViewById(R.id.tvAllAppsCount)
        private val cardSettings: FrameLayout = itemView.findViewById(R.id.cardHeroSettings)
        private var currentFeatured: AppItem? = null

        init {
            FocusAnimator.attachOnce(cardHero, focusScale = 1.035f) {
                currentFeatured?.let(onAppOptions)
            }
            FocusAnimator.attachOnce(cardAllApps, focusScale = 1.05f)
            FocusAnimator.attachOnce(cardSettings, focusScale = 1.05f) {
                onOpenDefaultHomeSetup()
            }

            cardAllApps.setOnClickListener { onOpenAllAppsTab() }
            cardSettings.setOnClickListener { onOpenDefaultHomeSetup() }
            cardSettings.setOnLongClickListener {
                onOpenSettings()
                true
            }
        }

        fun bind(data: RowItem.Spotlight) {
            tvAllAppsCount.text = "${data.totalAppsCount} Installed"
            val featured = data.featuredApp
            currentFeatured = featured

            if (featured != null) {
                tvHeroTitle.text = featured.label
                cardHero.setOnClickListener { onAppClick(featured) }
                cardHero.setOnLongClickListener {
                    onAppOptions(featured)
                    true
                }

                val fastBanner = repository.getCachedBannerBitmap(featured.packageName)
                val fastIcon = repository.getCachedIconBitmap(featured.packageName)

                ivHeroIcon.setImageBitmap(fastIcon)
                if (fastBanner != null) {
                    ivHeroBanner.setImageBitmap(fastBanner)
                    ivHeroBanner.visibility = View.VISIBLE
                } else {
                    ivHeroBanner.visibility = View.GONE
                }

                if (fastIcon == null || (fastBanner == null && !repository.hasKnownNoBanner(featured.packageName))) {
                    repository.loadVisualsAsync(featured) { pkg, banner, icon ->
                        if (currentFeatured?.packageName != pkg) return@loadVisualsAsync
                        ivHeroIcon.setImageBitmap(icon)
                        if (banner != null) {
                            ivHeroBanner.setImageBitmap(banner)
                            ivHeroBanner.visibility = View.VISIBLE
                        } else {
                            ivHeroBanner.visibility = View.GONE
                        }
                    }
                }
            } else {
                tvHeroTitle.text = "Mi TV PatchWall"
                ivHeroBanner.visibility = View.GONE
                ivHeroIcon.setImageResource(R.mipmap.ic_launcher)
                cardHero.setOnClickListener { onOpenAllAppsTab() }
            }
        }
    }

    inner class FavoritesRowHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvFavCount: TextView = itemView.findViewById(R.id.tvFavCount)
        private val rvFavorites: TvHorizontalRecyclerView = itemView.findViewById(R.id.rvFavorites)
        private val favAdapter = AppCardAdapter(repository, onAppClick, onAppOptions)

        init {
            rvFavorites.layoutManager = LinearLayoutManager(
                itemView.context,
                LinearLayoutManager.HORIZONTAL,
                false
            ).apply {
                isItemPrefetchEnabled = true
                initialPrefetchItemCount = 6
            }
            rvFavorites.setItemViewCacheSize(10)
            rvFavorites.adapter = favAdapter
        }

        fun bind(data: RowItem.FavoritesStrip) {
            tvFavCount.text = "(${data.favorites.size})"
            favAdapter.submitList(data.favorites)
        }
    }

    class SectionHeaderHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvTitle: TextView = itemView.findViewById(R.id.tvSectionTitle)
        private val tvRight: TextView = itemView.findViewById(R.id.tvSectionRight)

        fun bind(data: RowItem.SectionHeader) {
            tvTitle.text = data.title
            tvRight.text = data.rightHint
        }
    }

    inner class GridAppHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardRoot: FrameLayout = itemView.findViewById(R.id.cardRoot)
        private val ivBanner: ImageView = itemView.findViewById(R.id.ivBanner)
        private val layoutFallback: LinearLayout = itemView.findViewById(R.id.layoutIconFallback)
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivIcon)
        private val tvAppName: TextView = itemView.findViewById(R.id.tvAppName)
        private val ivFavBadge: ImageView = itemView.findViewById(R.id.ivFavBadge)

        private val studioBg = GradientDrawable().apply {
            orientation = GradientDrawable.Orientation.TL_BR
            cornerRadius = 12f * itemView.resources.displayMetrics.density
        }
        private var currentApp: AppItem? = null

        init {
            cardRoot.background = studioBg
            FocusAnimator.attachOnce(
                view = cardRoot,
                focusScale = 1.075f,
                onMenuKey = { currentApp?.let(onAppOptions) }
            )
            cardRoot.setOnClickListener { currentApp?.let(onAppClick) }
            cardRoot.setOnLongClickListener {
                currentApp?.let(onAppOptions)
                true
            }
        }

        fun bind(tile: RowItem.AppGridTile) {
            val app = tile.app
            currentApp = app

            studioBg.colors = repository.getStudioColors(app.packageName)
            tvAppName.text = app.label
            ivFavBadge.visibility = if (tile.isFavorite) View.VISIBLE else View.GONE

            val fastBanner = repository.getCachedBannerBitmap(app.packageName)
            val fastIcon = repository.getCachedIconBitmap(app.packageName)

            if (fastBanner != null) {
                ivBanner.setImageBitmap(fastBanner)
                ivBanner.visibility = View.VISIBLE
                layoutFallback.visibility = View.GONE
                return
            }

            if (fastIcon != null && repository.hasKnownNoBanner(app.packageName)) {
                ivBanner.visibility = View.GONE
                layoutFallback.visibility = View.VISIBLE
                ivIcon.setImageBitmap(fastIcon)
                return
            }

            ivBanner.visibility = View.GONE
            layoutFallback.visibility = View.VISIBLE
            ivIcon.setImageBitmap(fastIcon)

            repository.loadVisualsAsync(app) { pkg, banner, icon ->
                if (currentApp?.packageName != pkg) return@loadVisualsAsync
                if (banner != null) {
                    ivBanner.setImageBitmap(banner)
                    ivBanner.visibility = View.VISIBLE
                    layoutFallback.visibility = View.GONE
                } else {
                    ivBanner.visibility = View.GONE
                    layoutFallback.visibility = View.VISIBLE
                    ivIcon.setImageBitmap(icon)
                }
            }
        }
    }

    companion object {
        const val TYPE_SPOTLIGHT = 0
        const val TYPE_FAVORITES = 1
        const val TYPE_HEADER = 2
        const val TYPE_APP_TILE = 3
    }
}
