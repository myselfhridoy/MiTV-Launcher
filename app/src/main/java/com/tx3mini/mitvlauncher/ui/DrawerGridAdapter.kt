package com.tx3mini.mitvlauncher.ui

import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.tx3mini.mitvlauncher.R
import com.tx3mini.mitvlauncher.data.AppRepository
import com.tx3mini.mitvlauncher.model.AppItem

class DrawerGridAdapter(
    private val repository: AppRepository,
    private val onAppClick: (AppItem) -> Unit,
    private val onAppOptions: (AppItem) -> Unit
) : RecyclerView.Adapter<DrawerGridAdapter.TileHolder>() {

    private val items = ArrayList<AppItem>()
    private var favSet: Set<String> = emptySet()

    init {
        setHasStableIds(true)
    }

    fun submitData(allApps: List<AppItem>, favorites: Set<String>) {
        items.clear()
        items.addAll(allApps)
        favSet = favorites
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = items.size

    override fun getItemId(position: Int): Long = items[position].packageName.hashCode().toLong()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TileHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_card_grid, parent, false)
        return TileHolder(view)
    }

    override fun onBindViewHolder(holder: TileHolder, position: Int) {
        val app = items[position]
        holder.bind(app, favSet.contains(app.packageName))
    }

    inner class TileHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardRoot: FrameLayout = itemView.findViewById(R.id.cardRoot)
        private val ivBanner: ImageView = itemView.findViewById(R.id.ivBanner)
        private val layoutFallback: LinearLayout = itemView.findViewById(R.id.layoutIconFallback)
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivIcon)
        private val tvAppName: TextView = itemView.findViewById(R.id.tvAppName)
        private val ivFavBadge: ImageView = itemView.findViewById(R.id.ivFavBadge)

        private val studioBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF28354A.toInt(), 0xFF192231.toInt())
        ).apply {
            cornerRadius = 10f * itemView.resources.displayMetrics.density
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

        fun bind(app: AppItem, isFav: Boolean) {
            currentApp = app
            studioBg.colors = repository.getStudioColors(app.packageName)
            tvAppName.text = app.label
            tvAppName.setTextColor(
                if (repository.isLightStudioCard(app.packageName)) 0xFF111827.toInt()
                else 0xFFF4F7FB.toInt()
            )
            ivFavBadge.visibility = if (isFav) View.VISIBLE else View.GONE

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
}
