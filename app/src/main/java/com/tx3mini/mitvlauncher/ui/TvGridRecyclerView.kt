package com.tx3mini.mitvlauncher.ui

import android.content.Context
import android.graphics.Rect
import android.os.SystemClock
import android.util.AttributeSet
import android.view.KeyEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.recyclerview.widget.RecyclerView

/**
 * High-precision TV RecyclerView tuned for D-Pad remotes & Mali-450 GPUs:
 * 1. Draws the focused child last so scaled cards render cleanly on top with zero 3D shadow cost.
 * 2. Keeps an 80dp vertical look-ahead comfort zone so focused tiles never hug screen edges.
 * 3. Uses a razor-sharp 95ms easing curve on single D-Pad presses and 0ms instant scroll on key-hold.
 */
class TvGridRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RecyclerView(context, attrs, defStyleAttr) {

    private val sharpInterpolator = DecelerateInterpolator(2.0f)
    private val comfortMarginPx: Int = (80f * resources.displayMetrics.density).toInt()
    private var isRepeatingKey = false
    private var lastRepeatTimeMs = 0L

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

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val isDpadMove = event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_UP ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                event.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT

            if (isDpadMove && event.repeatCount > 0) {
                isRepeatingKey = true
                val now = SystemClock.uptimeMillis()
                if (now - lastRepeatTimeMs < 55L) {
                    return true
                }
                lastRepeatTimeMs = now
            } else {
                isRepeatingKey = false
            }
        } else if (event.action == KeyEvent.ACTION_UP) {
            isRepeatingKey = false
        }
        return super.dispatchKeyEvent(event)
    }

    override fun requestChildRectangleOnScreen(
        child: View,
        rect: Rect,
        immediate: Boolean
    ): Boolean {
        val childTop = child.top + rect.top
        val childBottom = child.top + rect.bottom

        val visibleTop = paddingTop + comfortMarginPx
        val visibleBottom = height - paddingBottom - comfortMarginPx

        var dy = 0
        if (childBottom > visibleBottom) {
            dy = childBottom - visibleBottom
        } else if (childTop < visibleTop) {
            // Snap cleanly all the way to top when focusing the first row
            val pos = getChildAdapterPosition(child)
            dy = if (pos == 0) {
                child.top - paddingTop
            } else {
                childTop - visibleTop
            }
        }

        if (dy != 0) {
            if (immediate || isRepeatingKey) {
                stopScroll()
                scrollBy(0, dy)
            } else {
                stopScroll()
                smoothScrollBy(0, dy, sharpInterpolator, 95)
            }
            return true
        }
        return false
    }
}
