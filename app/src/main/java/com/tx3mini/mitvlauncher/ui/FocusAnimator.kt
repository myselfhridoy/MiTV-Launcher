package com.tx3mini.mitvlauncher.ui

import android.graphics.Outline
import android.view.KeyEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator

object FocusAnimator {

    private val interpolator = DecelerateInterpolator()

    fun attachCardBehavior(
        view: View,
        cornerRadiusDp: Float = 12f,
        focusScale: Float = 1.07f,
        onMenuKey: (() -> Unit)? = null
    ) {
        val density = view.resources.displayMetrics.density
        val radiusPx = cornerRadiusDp * density
        val elevatedZ = 10f * density

        view.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, outline: Outline) {
                if (v.width > 0 && v.height > 0) {
                    outline.setRoundRect(0, 0, v.width, v.height, radiusPx)
                }
            }
        }
        view.clipToOutline = true

        view.setOnFocusChangeListener { v, hasFocus ->
            v.animate().cancel()
            val targetScale = if (hasFocus) focusScale else 1.0f
            val targetZ = if (hasFocus) elevatedZ else 0f
            v.animate()
                .scaleX(targetScale)
                .scaleY(targetScale)
                .translationZ(targetZ)
                .setDuration(110L)
                .setInterpolator(interpolator)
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
