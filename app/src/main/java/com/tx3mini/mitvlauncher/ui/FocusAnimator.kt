package com.tx3mini.mitvlauncher.ui

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator

/**
 * Zero-FBO, Zero-Shadow GPU Focus Scaler for Mali-450 (TX3 Mini).
 * Avoids clipToOutline offscreen render targets and translationZ dynamic 3D shadows
 * so scrolling & D-Pad transitions stay locked at 60 FPS.
 */
object FocusAnimator {

    private val snappyInterpolator = DecelerateInterpolator(1.8f)

    fun attachOnce(
        view: View,
        focusScale: Float = 1.075f,
        onMenuKey: (() -> Unit)? = null
    ) {
        view.setOnFocusChangeListener { v, hasFocus ->
            v.animate().cancel()
            if (hasFocus) {
                (v.parent as? ViewGroup)?.invalidate()
            }
            val target = if (hasFocus) focusScale else 1.0f
            v.animate()
                .scaleX(target)
                .scaleY(target)
                .setDuration(75L)
                .setInterpolator(snappyInterpolator)
                .start()
        }

        if (onMenuKey != null) {
            view.setOnKeyListener { _, keyCode, event ->
                if (event.action == KeyEvent.ACTION_DOWN && keyCode == KeyEvent.KEYCODE_MENU) {
                    onMenuKey()
                    true
                } else {
                    false
                }
            }
        }
    }
}
