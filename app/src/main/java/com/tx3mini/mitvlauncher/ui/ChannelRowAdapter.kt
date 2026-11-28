package com.tx3mini.mitvlauncher.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.tx3mini.mitvlauncher.R
import com.tx3mini.mitvlauncher.data.AppRepository
import com.tx3mini.mitvlauncher.model.AppItem

class ChannelRowAdapter(
    private val repository: AppRepository,
    private val onAppClick: (AppItem) -> Unit,
    private val onAppOptions: (AppItem) -> Unit,
    private val onOpenAllAppsDrawer: () -> Unit
) : RecyclerView.Adapter<ChannelRowAdapter.ChannelHolder>() {

    data class ChannelRow(
        val id: Long,
        val title: String,
        val circleBgRes: Int,
        val iconRes: Int,
        val cardStyle: RowStripAdapter.CardStyle,
        val showAddTile: Boolean,
        val apps: List<AppItem>
    )

    private val channels = ArrayList<ChannelRow>()

    init {
        setHasStableIds(true)
    }

    fun submitChannels(newChannels: List<ChannelRow>) {
        channels.clear()
        channels.addAll(newChannels)
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = channels.size

    override fun getItemId(position: Int): Long = channels[position].id

    override fun getItemViewType(position: Int): Int {
        return channels[position].cardStyle.ordinal
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChannelHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_channel_row, parent, false)
        val style = RowStripAdapter.CardStyle.values()[viewType]
        return ChannelHolder(view, style)
    }

    override fun onBindViewHolder(holder: ChannelHolder, position: Int) {
        holder.bind(channels[position])
    }

    inner class ChannelHolder(
        itemView: View,
        cardStyle: RowStripAdapter.CardStyle
    ) : RecyclerView.ViewHolder(itemView) {

        private val btnChannelCircle: FrameLayout = itemView.findViewById(R.id.btnChannelCircle)
        private val ivChannelGlyph: ImageView = itemView.findViewById(R.id.ivChannelGlyph)
        private val tvChannelLabel: TextView = itemView.findViewById(R.id.tvChannelLabel)
        private val rvRowItems: TvHorizontalRecyclerView = itemView.findViewById(R.id.rvRowItems)

        private var stripAdapter: RowStripAdapter? = null
        private var currentShowAdd: Boolean? = null
        private val currentStyle: RowStripAdapter.CardStyle = cardStyle

        init {
            FocusAnimator.attachOnce(view = btnChannelCircle, focusScale = 1.12f)
            btnChannelCircle.setOnClickListener { onOpenAllAppsDrawer() }

            rvRowItems.layoutManager = LinearLayoutManager(
                itemView.context,
                LinearLayoutManager.HORIZONTAL,
                false
            ).apply {
                isItemPrefetchEnabled = true
                initialPrefetchItemCount = 7
            }
            rvRowItems.setItemViewCacheSize(12)
        }

        fun bind(row: ChannelRow) {
            btnChannelCircle.setBackgroundResource(row.circleBgRes)
            ivChannelGlyph.setImageResource(row.iconRes)
            tvChannelLabel.text = row.title

            if (stripAdapter == null || currentShowAdd != row.showAddTile) {
                currentShowAdd = row.showAddTile
                stripAdapter = RowStripAdapter(
                    repository = repository,
                    cardStyle = currentStyle,
                    showAddTileAtEnd = row.showAddTile,
                    onAppClick = onAppClick,
                    onAppOptions = onAppOptions,
                    onAddTileClick = onOpenAllAppsDrawer
                )
                rvRowItems.adapter = stripAdapter
            }

            stripAdapter?.submitApps(row.apps)
        }
    }
}
