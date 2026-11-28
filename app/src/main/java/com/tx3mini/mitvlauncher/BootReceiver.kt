package com.tx3mini.mitvlauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tx3mini.mitvlauncher.data.PrefsManager

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            val prefs = PrefsManager(context)
            if (prefs.isAutoStartOnBoot()) {
                try {
                    val launch = Intent(context, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    }
                    context.startActivity(launch)
                } catch (_: Exception) {
                }
            }
        }
    }
}
