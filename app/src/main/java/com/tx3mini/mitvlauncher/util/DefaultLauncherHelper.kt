package com.tx3mini.mitvlauncher.util

import android.annotation.TargetApi
import android.app.Activity
import android.app.Dialog
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.TextView
import android.widget.Toast
import com.tx3mini.mitvlauncher.FakeHomeActivity
import com.tx3mini.mitvlauncher.MainActivity
import com.tx3mini.mitvlauncher.R
import com.tx3mini.mitvlauncher.data.PrefsManager

object DefaultLauncherHelper {

    const val REQ_ROLE_HOME = 901
    private val mainHandler = Handler(Looper.getMainLooper())

    fun getCurrentDefaultHomePackage(context: Context): String? {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
            }
            val resolveInfo = context.packageManager.resolveActivity(
                intent,
                PackageManager.MATCH_DEFAULT_ONLY
            )
            resolveInfo?.activityInfo?.packageName
        } catch (_: Exception) {
            null
        }
    }

    fun isDefaultLauncher(context: Context): Boolean {
        return getCurrentDefaultHomePackage(context) == context.packageName
    }

    fun ensureFakeHomeDisabled(context: Context) {
        try {
            val comp = ComponentName(context, FakeHomeActivity::class.java)
            val state = context.packageManager.getComponentEnabledSetting(comp)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                context.packageManager.setComponentEnabledSetting(
                    comp,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        } catch (_: Exception) {
        }
    }

    fun showSetDefaultDialog(
        activity: Activity,
        prefs: PrefsManager,
        onStateChanged: () -> Unit
    ) {
        val dialog = Dialog(activity, R.style.PatchWallDialog)
        dialog.setContentView(R.layout.dialog_default_launcher)

        val tvCurrentStatus: TextView = dialog.findViewById(R.id.tvCurrentHomeStatus)
        val btnPopupChooser: TextView = dialog.findViewById(R.id.btnForceHomePopup)
        val btnClearOldDefault: TextView = dialog.findViewById(R.id.btnClearOldLauncher)
        val btnSystemHomeSettings: TextView = dialog.findViewById(R.id.btnOpenHomeSettings)
        val btnBootToggle: TextView = dialog.findViewById(R.id.btnToggleBootStart)

        val currentPkg = getCurrentDefaultHomePackage(activity)
        val pm = activity.packageManager
        val isAlreadyDefault = currentPkg == activity.packageName
        val hasOtherLockedDefault = currentPkg != null &&
            currentPkg != "android" &&
            !currentPkg.contains("ResolverActivity") &&
            currentPkg != activity.packageName

        val currentLabel = if (hasOtherLockedDefault && currentPkg != null) {
            try {
                val ai = pm.getApplicationInfo(currentPkg, 0)
                pm.getApplicationLabel(ai).toString()
            } catch (_: Exception) {
                currentPkg
            }
        } else {
            null
        }

        tvCurrentStatus.text = when {
            isAlreadyDefault -> "Current Home: Mi TV Home (Active)"
            currentLabel != null -> "Current Home: $currentLabel ($currentPkg)"
            else -> "Current Home: Not locked yet — click below & choose Always"
        }

        btnPopupChooser.setOnClickListener {
            dialog.dismiss()
            triggerHomeChooserPopup(activity)
        }

        if (hasOtherLockedDefault && currentPkg != null) {
            btnClearOldDefault.visibility = View.VISIBLE
            btnClearOldDefault.text = "Clear Default of \"$currentLabel\" (App Info)"
            btnClearOldDefault.setOnClickListener {
                dialog.dismiss()
                openOldLauncherAppInfo(activity, currentPkg)
            }
        } else {
            btnClearOldDefault.visibility = View.GONE
        }

        btnSystemHomeSettings.setOnClickListener {
            dialog.dismiss()
            openSystemHomeSettings(activity)
        }

        fun updateBootLabel() {
            val status = if (prefs.isAutoStartOnBoot()) "ON" else "OFF"
            btnBootToggle.text = "Auto-Open on TV Box Boot: $status"
        }
        updateBootLabel()

        btnBootToggle.setOnClickListener {
            val next = !prefs.isAutoStartOnBoot()
            prefs.setAutoStartOnBoot(next)
            updateBootLabel()
            onStateChanged()
        }

        dialog.show()
        btnPopupChooser.requestFocus()
    }

    fun triggerHomeChooserPopup(activity: Activity) {
        // 1. Android 10+ (API 29+) official RoleManager prompt (isolated for Android 6/7 AOT!)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (Api29RoleHelper.requestHomeRole(activity)) {
                return
            }
        }

        // 2. Android 6.0 / 7.0 / 7.1.2 / 8.1 / 9.0 (TX3 Mini!)
        val currentPkg = getCurrentDefaultHomePackage(activity)
        val noDefaultLocked = currentPkg == null ||
            currentPkg == "android" ||
            currentPkg.contains("internal.app")

        if (noDefaultLocked) {
            // Directly pop up Android's "Select a Home app -> Always" chooser!
            launchCleanHomeIntent(activity)
            return
        }

        if (currentPkg == activity.packageName) {
            Toast.makeText(
                activity,
                "Mi TV Home is already set as Default Launcher!",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        // 3. Another launcher is locked as "Always": use 2-phase FakeHomeActivity reset
        // Phase A: Enable FakeHomeActivity & resolve HOME -> wipes old PreferredActivity in PMS
        // Phase B: Disable FakeHomeActivity & re-launch HOME -> clean chooser with real launchers!
        try {
            val pm = activity.packageManager
            val fakeComp = ComponentName(activity, FakeHomeActivity::class.java)

            pm.setComponentEnabledSetting(
                fakeComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            val wipeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(wipeIntent)

            mainHandler.postDelayed({
                try {
                    pm.setComponentEnabledSetting(
                        fakeComp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                    // Close the temporary chooser that included FakeHomeActivity
                    val bringBack = Intent(activity, MainActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                        )
                    }
                    activity.startActivity(bringBack)

                    // Re-open clean chooser so "Always" saves permanently!
                    mainHandler.postDelayed({
                        launchCleanHomeIntent(activity)
                    }, 150L)
                } catch (_: Exception) {
                    ensureFakeHomeDisabled(activity)
                }
            }, 200L)
        } catch (_: Exception) {
            ensureFakeHomeDisabled(activity)
            openSystemHomeSettings(activity)
        }
    }

    private fun launchCleanHomeIntent(activity: Activity) {
        try {
            Toast.makeText(
                activity,
                "Select \"Mi TV Home\" and tap \"Always\"",
                Toast.LENGTH_LONG
            ).show()
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(homeIntent)
        } catch (_: Exception) {
            openSystemHomeSettings(activity)
        }
    }

    private fun openOldLauncherAppInfo(activity: Activity, oldLauncherPkg: String) {
        try {
            Toast.makeText(
                activity,
                "Click \"Open by default\" -> \"Clear defaults\", then press HOME button!",
                Toast.LENGTH_LONG
            ).show()
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", oldLauncherPkg, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activity.startActivity(intent)
        } catch (_: Exception) {
            openSystemHomeSettings(activity)
        }
    }

    fun openSystemHomeSettings(activity: Activity) {
        val pm = activity.packageManager
        val candidates = ArrayList<Intent>()

        // Tanix / TX3 Mini Dual-Launcher Home Picker packages if installed
        for (pkg in listOf("com.tanix.homepicker", "com.droidlogic.homepicker")) {
            pm.getLaunchIntentForPackage(pkg)?.let { candidates.add(it) }
        }

        candidates.add(Intent(Settings.ACTION_HOME_SETTINGS))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            candidates.add(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
        }
        candidates.add(
            Intent().apply {
                component = ComponentName(
                    "com.android.tv.settings",
                    "com.android.tv.settings.MainSettings"
                )
            }
        )
        candidates.add(Intent(Settings.ACTION_APPLICATION_SETTINGS))
        candidates.add(Intent(Settings.ACTION_SETTINGS))

        for (intent in candidates) {
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (intent.resolveActivity(pm) != null) {
                    activity.startActivity(intent)
                    return
                }
            } catch (_: Exception) {
            }
        }
    }

    @TargetApi(Build.VERSION_CODES.Q)
    private object Api29RoleHelper {
        fun requestHomeRole(activity: Activity): Boolean {
            return try {
                val roleManager = activity.getSystemService(RoleManager::class.java)
                if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    if (!roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                        val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
                        activity.startActivityForResult(intent, REQ_ROLE_HOME)
                    } else {
                        Toast.makeText(
                            activity,
                            "Mi TV Home is already your Default Launcher!",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    true
                } else {
                    false
                }
            } catch (_: Exception) {
                false
            }
        }
    }
}
