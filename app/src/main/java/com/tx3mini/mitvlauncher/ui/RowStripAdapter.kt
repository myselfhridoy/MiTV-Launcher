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

class RowStripAdapter(
    private val repository: AppRepository,
    private val cardStyle: CardStyle,
    private val showAddTileAtEnd: Boolean,
    private val onAppClick: (AppItem) -> Unit,
    private val onAppOptions: (AppItem) -> Unit,
    private val onAddTileClick: () -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    enum class CardStyle { BANNER_16_9, POSTER_2_3 }

    private val apps = ArrayList<AppItem>()

    init {
        setHasStableIds(true)
    }

    fun submitApps(newApps: List<AppItem>) {
        apps.clear()
        apps.addAll(newApps)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int {
        return apps.size + if (showAddTileAtEnd) 1 else 0
    }

    override fun getItemId(position: Int): Long {
        if (showAddTileAtEnd && position == apps.size) return -999L
        return apps[position].packageName.hashCode().toLong()
    }

    override fun getItemViewType(position: Int): Int {
        if (showAddTileAtEnd && position == apps.size) return TYPE_ADD_CARD
        return when (cardStyle) {
            CardStyle.BANNER_16_9 -> TYPE_BANNER_16_9
            CardStyle.POSTER_2_3 -> TYPE_POSTER_2_3
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_BANNER_16_9 -> BannerHolder(
                inflater.inflate(R.layout.item_atv_banner_card, parent, false)
            )
            TYPE_ADD_CARD -> AddTileHolder(
                inflater.inflate(R.layout.item_atv_add_card, parent, false)
            )
            else -> PosterHolder(
                inflater.inflate(R.layout.item_atv_poster_card, parent, false)
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (holder) {
            is BannerHolder -> holder.bind(apps[position])
            is PosterHolder -> holder.bind(apps[position])
            is AddTileHolder -> holder.bind()
        }
    }

    inner class BannerHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardRoot: FrameLayout = itemView.findViewById(R.id.cardRoot)
        private val ivBanner: ImageView = itemView.findViewById(R.id.ivBanner)
        private val layoutFallback: LinearLayout = itemView.findViewById(R.id.layoutIconFallback)
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivIcon)
        private val tvInsideName: TextView = itemView.findViewById(R.id.tvInsideName)
        private val tvFocusedCaption: TextView = itemView.findViewById(R.id.tvFocusedCaption)

        private val studioBg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF28354A.toInt(), 0xFF192231.toInt())
        ).apply {
            cornerRadius = 8f * itemView.resources.displayMetrics.density
        }
        private var currentApp: AppItem? = null

        init {
            cardRoot.background = studioBg
            FocusAnimator.attachOnce(
                view = cardRoot,
                captionView = tvFocusedCaption,
                focusScale = 1.10f,
                onMenuKey = { currentApp?.let(onAppOptions) }
            )
            cardRoot.setOnClickListener { currentApp?.let(onAppClick) }
            cardRoot.setOnLongClickListener {
                currentApp?.let(onAppOptions)
                true
            }
        }

        fun bind(app: AppItem) {
            currentApp = app
            studioBg.colors = repository.getStudioColors(app.packageName)
            tvInsideName.text = app.label
            tvInsideName.setTextColor(
                if (repository.isLightStudioCard(app.packageName)) 0xFF111827.toInt()
                else 0xFFF8FAFC.toInt()
            )
            tvFocusedCaption.text = app.label
            tvFocusedCaption.alpha = if (cardRoot.isFocused) 1f else 0f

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

    inner class PosterHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardPosterRoot: FrameLayout = itemView.findViewById(R.id.cardPosterRoot)
        private val ivPosterIcon: ImageView = itemView.findViewById(R.id.ivPosterIcon)
        private val tvPosterTitle: TextView = itemView.findViewById(R.id.tvPosterTitle)
        private val tvPosterCaption: TextView = itemView.findViewById(R.id.tvPosterCaption)

        private val posterBg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0xFF1E3A5F.toInt(), 0xFF0F172A.toInt())
        ).apply {
            cornerRadius = 8f * itemView.resources.displayMetrics.density
        }
        private var currentApp: AppItem? = null

        init {
            cardPosterRoot.background = posterBg
            FocusAnimator.attachOnce(
                view = cardPosterRoot,
                captionView = tvPosterCaption,
                focusScale = 1.09f,
                onMenuKey = { currentApp?.let(onAppOptions) }
            )
            cardPosterRoot.setOnClickListener { currentApp?.let(onAppClick) }
            cardPosterRoot.setOnLongClickListener {
                currentApp?.let(onAppOptions)
                true
            }
        }

        fun bind(app: AppItem) {
            currentApp = app
            posterBg.colors = repository.getPosterColors(app.packageName)
            tvPosterTitle.text = app.label
            tvPosterCaption.text = app.label
            tvPosterCaption.alpha = if (cardPosterRoot.isFocused) 1f else 0f

            val fastIcon = repository.getCachedIconBitmap(app.packageName)
            ivPosterIcon.setImageBitmap(fastIcon)

            if (fastIcon == null) {
                repository.loadVisualsAsync(app) { pkg, _, icon ->
                    if (currentApp?.packageName != pkg) return@loadVisualsAsync
                    ivPosterIcon.setImageBitmap(icon)
                }
            }
        }
    }

    inner class AddTileHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardAddRoot: FrameLayout = itemView.findViewById(R.id.cardAddRoot)
        private val tvAddCaption: TextView = itemView.findViewById(R.id.tvAddCaption)

        init {
            FocusAnimator.attachOnce(
                view = cardAddRoot,
                captionView = tvAddCaption,
                focusScale = 1.09f
            )
            cardAddRoot.setOnClickListener { onAddTileClick() }
        }

        fun bind() {
            tvAddCaption.alpha = if (cardAddRoot.isFocused) 1f else 0f
        }
    }

    companion object {
        private const val TYPE_BANNER_16_9 = 0
        private const val TYPE_POSTER_2_3 = 1
        private const val TYPE_ADD_CARD = 2
    }
}
