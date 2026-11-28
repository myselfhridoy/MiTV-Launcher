package com.tx3mini.mitvlauncher.ui

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.recyclerview.widget.RecyclerView

class TvHorizontalRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RecyclerView(context, attrs, defStyleAttr) {

    private val sharpInterpolator = DecelerateInterpolator(2.0f)
    private val comfortMarginPx: Int = (56f * resources.displayMetrics.density).toInt()

    init {
        isChildrenDrawingOrderEnabled = true
        descendantFocusability = FOCUS_AFTER_DESCENDANTS
        itemAnimator = null
    }

    override fun getChildDrawingOrder(childCount: Int, i: Int): Int {
        if (i < 0 || i >= childCount) return i
        val focused = focusedChild ?: return i
        val focusedIndex = indexOfChild(focused)
        if (focusedIndex < 0 || focusedIndex >= childCount) return i
        return when {
            i == childCount - 1 -> focusedIndex
            i >= focusedIndex -> i + 1
            else -> i
        }
    }

    override fun requestChildRectangleOnScreen(
        child: View,
        rect: Rect,
        immediate: Boolean
    ): Boolean {
        val childLeft = child.left + rect.left
        val childRight = child.left + rect.right

        val visibleLeft = paddingLeft + comfortMarginPx
        val visibleRight = width - paddingRight - comfortMarginPx

        var dx = 0
        if (childRight > visibleRight) {
            dx = childRight - visibleRight
        } else if (childLeft < visibleLeft) {
            val pos = getChildAdapterPosition(child)
            dx = if (pos == 0) child.left - paddingLeft else childLeft - visibleLeft
        }

        if (dx != 0) {
            stopScroll()
            if (immediate) {
                scrollBy(dx, 0)
            } else {
                smoothScrollBy(dx, 0, sharpInterpolator, 90)
            }
            return true
        }
        return false
    }
}
