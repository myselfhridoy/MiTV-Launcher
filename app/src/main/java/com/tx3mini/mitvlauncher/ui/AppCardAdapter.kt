package com.tx3mini.mitvlauncher.ui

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

    fun submitList(newItems: List<AppItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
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
        private val tvBannerLabel: TextView = itemView.findViewById(R.id.tvBannerLabel)
        private val layoutFallback: LinearLayout = itemView.findViewById(R.id.layoutIconFallback)
        private val ivIcon: ImageView = itemView.findViewById(R.id.ivIcon)
        private val tvAppName: TextView = itemView.findViewById(R.id.tvAppName)
        private var boundPkg: String? = null

        fun bind(app: AppItem) {
            boundPkg = app.packageName
            val radiusPx = 12f * itemView.resources.displayMetrics.density
            cardRoot.background = repository.createStudioCardBackground(app.packageName, radiusPx)

            tvAppName.text = app.label
            tvBannerLabel.text = app.label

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

            // Reset initial placeholder state before async/cached bind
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
}
