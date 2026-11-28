package com.tx3mini.mitvlauncher.ui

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
    private val onOpenDefaultHomeChooser: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    enum class TabMode { HOME, APPS, FAVORITES }

    sealed class RowItem {
        data class Spotlight(val featuredApp: AppItem?, val totalAppsCount: Int) : RowItem()
        data class FavoritesStrip(val favorites: List<AppItem>) : RowItem()
        data class SectionHeader(val title: String, val rightHint: String) : RowItem()
        data class AppGridTile(val app: AppItem, val isFavorite: Boolean) : RowItem()
    }

    private val rows = ArrayList<RowItem>()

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
        private var boundPkg: String? = null

        fun bind(data: RowItem.Spotlight) {
            FocusAnimator.attachCardBehavior(cardHero, cornerRadiusDp = 12f, focusScale = 1.04f) {
                data.featuredApp?.let { onAppOptions(it) }
            }
            FocusAnimator.attachCardBehavior(cardAllApps, cornerRadiusDp = 12f, focusScale = 1.05f)
            FocusAnimator.attachCardBehavior(cardSettings, cornerRadiusDp = 12f, focusScale = 1.05f) {
                onOpenDefaultHomeChooser()
            }

            tvAllAppsCount.text = "${data.totalAppsCount} Installed"
            cardAllApps.setOnClickListener { onOpenAllAppsTab() }

            cardSettings.setOnClickListener { onOpenSettings() }
            cardSettings.setOnLongClickListener {
                onOpenDefaultHomeChooser()
                true
            }

            val featured = data.featuredApp
            if (featured != null) {
                boundPkg = featured.packageName
                tvHeroTitle.text = featured.label
                cardHero.setOnClickListener { onAppClick(featured) }
                cardHero.setOnLongClickListener {
                    onAppOptions(featured)
                    true
                }

                ivHeroBanner.visibility = View.GONE
                ivHeroIcon.setImageDrawable(repository.getCachedIcon(featured.packageName))

                repository.loadVisualsAsync(featured) { pkg, banner, icon ->
                    if (boundPkg != pkg) return@loadVisualsAsync
                    ivHeroIcon.setImageDrawable(icon)
                    if (banner != null) {
                        ivHeroBanner.setImageDrawable(banner)
                        ivHeroBanner.visibility = View.VISIBLE
                    } else {
                        ivHeroBanner.visibility = View.GONE
                    }
                }
            } else {
                boundPkg = null
                tvHeroTitle.text = "Mi TV PatchWall"
                ivHeroBanner.visibility = View.GONE
                ivHeroIcon.setImageResource(R.mipmap.ic_launcher)
                cardHero.setOnClickListener { onOpenAllAppsTab() }
            }
        }
    }

    inner class FavoritesRowHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvFavCount: TextView = itemView.findViewById(R.id.tvFavCount)
        private val rvFavorites: RecyclerView = itemView.findViewById(R.id.rvFavorites)
        private val favAdapter = AppCardAdapter(repository, onAppClick, onAppOptions)

        init {
            rvFavorites.layoutManager = LinearLayoutManager(
                itemView.context,
                LinearLayoutManager.HORIZONTAL,
                false
            )
            rvFavorites.itemAnimator = null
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
        private val tvBannerLabel: TextView = itemView.findViewById(R.id.tvBannerLabel)
        private val layoutFallback: LinearLayout = itemView.findViewById(R.id.layoutIconFallback)
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivIcon)
        private val tvAppName: TextView = itemView.findViewById(R.id.tvAppName)
        private val ivFavBadge: ImageView = itemView.findViewById(R.id.ivFavBadge)
        private var boundPkg: String? = null

        fun bind(tile: RowItem.AppGridTile) {
            val app = tile.app
            boundPkg = app.packageName

            val radiusPx = 12f * itemView.resources.displayMetrics.density
            cardRoot.background = repository.createStudioCardBackground(app.packageName, radiusPx)

            tvAppName.text = app.label
            tvBannerLabel.text = app.label
            ivFavBadge.visibility = if (tile.isFavorite) View.VISIBLE else View.GONE

            FocusAnimator.attachCardBehavior(
                view = cardRoot,
                cornerRadiusDp = 12f,
                focusScale = 1.07f,
                onMenuKey = { onAppOptions(app) }
            )

            cardRoot.setOnClickListener { onAppClick(app) }
            cardRoot.setOnLongClickListener {
                onAppOptions(app)
                true
            }

            ivBanner.visibility = View.GONE
            tvBannerLabel.visibility = View.GONE
            layoutFallback.visibility = View.VISIBLE
            ivIcon.setImageDrawable(repository.getCachedIcon(app.packageName))

            repository.loadVisualsAsync(app) { pkg, banner, icon ->
                if (boundPkg != pkg) return@loadVisualsAsync
                if (banner != null) {
                    ivBanner.setImageDrawable(banner)
                    ivBanner.visibility = View.VISIBLE
                    tvBannerLabel.visibility = View.VISIBLE
                    layoutFallback.visibility = View.GONE
                } else {
                    ivBanner.visibility = View.GONE
                    tvBannerLabel.visibility = View.GONE
                    layoutFallback.visibility = View.VISIBLE
                    ivIcon.setImageDrawable(icon)
                }
            }
        }
    }

    companion object {
        private const val TYPE_SPOTLIGHT = 0
        private const val TYPE_FAVORITES = 1
        private const val TYPE_HEADER = 2
        private const val TYPE_APP_TILE = 3
    }
}
