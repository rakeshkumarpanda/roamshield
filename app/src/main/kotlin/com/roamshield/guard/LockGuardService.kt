package com.roamshield.guard

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Lock screen guard. While the phone is locked and the switch in Settings is on, it closes
 * Quick Settings and the power menu as soon as either opens, so a thief can't turn on
 * airplane mode or switch the phone off without unlocking it first.
 *
 * Android gives apps no way to disable these panels, so this watches System UI windows
 * through accessibility and closes them. It does nothing while the phone is unlocked.
 */
class LockGuardService : AccessibilityService() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var keyguard: KeyguardManager

    @Volatile private var enabled = false
    private var lastCheck = 0L
    private var lastAction = 0L
    private val recheck = Runnable { check() }

    private var switchListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    override fun onServiceConnected() {
        instance = this
        keyguard = getSystemService(KeyguardManager::class.java)
        // Read from device-protected storage, so this also works after a restart before the first unlock.
        enabled = GuardSwitch.isOn(this)
        Log.i(TAG, "Lock screen guard connected, switch ${if (enabled) "on" else "off"}")
        switchListener?.let { GuardSwitch.stopListening(this, it) }
        switchListener = GuardSwitch.listen(this) {
            enabled = it
            Log.i(TAG, if (it) "Lock screen guard on" else "Lock screen guard off")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (!enabled || event?.packageName != SYSTEM_UI) return
        if (event.className?.contains("GlobalActions") == true) {
            if (keyguard.isKeyguardLocked) closePowerMenu("dialog")
            return
        }
        // Content events arrive many times per second while the shade moves: check at most
        // every 120 ms, and once more after the pull-down animation settles.
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastCheck >= 120) check()
        handler.removeCallbacks(recheck)
        handler.postDelayed(recheck, 250)
    }

    private fun check() {
        lastCheck = android.os.SystemClock.uptimeMillis()
        if (!enabled || !keyguard.isKeyguardLocked) return
        val roots = systemUiRoots()
        try {
            val power = roots.firstNotNullOfOrNull { PanelDetector.powerMenu(it) }
            val quick = if (power == null) roots.firstNotNullOfOrNull { PanelDetector.quickSettings(it) } else null
            when {
                power != null -> closePowerMenu(power)
                quick != null -> closeShade(quick)
            }
        } finally {
            if (Build.VERSION.SDK_INT < 33) {
                @Suppress("DEPRECATION")
                roots.forEach { it.recycle() }
            }
        }
    }

    private fun systemUiRoots(): List<AccessibilityNodeInfo> {
        val fromWindows = runCatching { windows }.getOrNull().orEmpty()
            .mapNotNull { it.root }
            .filter { it.packageName == SYSTEM_UI }
        if (fromWindows.isNotEmpty()) return fromWindows
        return listOfNotNull(rootInActiveWindow?.takeIf { it.packageName == SYSTEM_UI })
    }

    /** Allows one close action per 300 ms, so a panel that is already closing isn't hit again. */
    private fun mayAct(): Boolean {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastAction < 300) return false
        lastAction = now
        return true
    }

    private fun closePowerMenu(how: String) {
        if (!mayAct()) return
        Log.i(TAG, "Closed the power menu on the lock screen ($how)")
        performGlobalAction(GLOBAL_ACTION_BACK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
    }

    private fun closeShade(how: String) {
        if (!mayAct()) return
        Log.i(TAG, "Closed Quick Settings on the lock screen ($how)")
        // On the lock screen, collapsing the shade alone leaves Quick Settings open over the
        // keyguard. Back closes it there, then the shade collapse tidies up what is left.
        performGlobalAction(GLOBAL_ACTION_BACK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            handler.postDelayed({ performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE) }, 120)
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        switchListener?.let { GuardSwitch.stopListening(this, it) }
        if (instance === this) instance = null
        super.onDestroy()
    }

    companion object {
        const val TAG = "RoamShieldGuard"

        /** The running service, if any. Used only by the debug build's CI test hook. */
        @Volatile var instance: LockGuardService? = null
            private set
        private const val SYSTEM_UI = "com.android.systemui"

        /** True when the user has switched this service on in the phone's Accessibility settings. */
        fun isServiceOn(context: Context): Boolean {
            val me = ComponentName(context, LockGuardService::class.java)
            val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            return list.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
