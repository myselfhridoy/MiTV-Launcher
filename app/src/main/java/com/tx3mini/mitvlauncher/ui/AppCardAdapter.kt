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

class AppCardAdapter(
    private val repository: AppRepository,
    private val onAppClick: (AppItem) -> Unit,
    private val onAppOptions: (AppItem) -> Unit
) : RecyclerView.Adapter<AppCardAdapter.CardHolder>() {

    private val items = ArrayList<AppItem>()

    init {
        setHasStableIds(true)
    }

    fun submitList(newItems: List<AppItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun getItemId(position: Int): Long {
        return items[position].packageName.hashCode().toLong()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CardHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_card_horizontal, parent, false)
        return CardHolder(view)
    }

    override fun onBindViewHolder(holder: CardHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class CardHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val cardRoot: FrameLayout = itemView.findViewById(R.id.cardRoot)
        private val ivBanner: ImageView = itemView.findViewById(R.id.ivBanner)
        private val layoutFallback: LinearLayout = itemView.findViewById(R.id.layoutIconFallback)
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivIcon)
        private val tvAppName: TextView = itemView.findViewById(R.id.tvAppName)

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

        fun bind(app: AppItem) {
            currentApp = app
            studioBg.colors = repository.getStudioColors(app.packageName)
            tvAppName.text = app.label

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
