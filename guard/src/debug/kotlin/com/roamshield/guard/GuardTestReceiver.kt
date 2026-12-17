package com.roamshield.guard

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Debug builds only. Lets CI open the real power menu on the emulator, whose power button
 * long press does not open it, to check that the lock screen guard closes it.
 */
class GuardTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val service = LockGuardService.instance
        Log.i(LockGuardService.TAG, "Test: opening the power menu (service ${if (service == null) "not running" else "running"})")
        service?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_POWER_DIALOG)
    }
}
