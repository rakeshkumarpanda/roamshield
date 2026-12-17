package com.roamshield.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.roamshield.RoamShieldApp
import kotlinx.coroutines.launch

/** Handles the buttons on screened-call notifications. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as RoamShieldApp
        val number = intent.getStringExtra(EXTRA_NUMBER) ?: return
        val callId = intent.getLongExtra(EXTRA_CALL_ID, -1).takeIf { it >= 0 }
        val pending = goAsync()
        app.container.appScope.launch {
            try {
                val actions = app.container.actions
                when (intent.action) {
                    ACTION_ALLOW -> actions.allowNumber(number)
                    ACTION_BLOCK -> actions.blockNumber(number)
                    ACTION_SPAM -> actions.feedback(callId, number, spam = true)
                    ACTION_NOT_SPAM -> actions.feedback(callId, number, spam = false)
                }
                if (callId != null) app.container.notifier.cancel(callId)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_ALLOW = "com.roamshield.action.ALLOW"
        const val ACTION_BLOCK = "com.roamshield.action.BLOCK"
        const val ACTION_SPAM = "com.roamshield.action.SPAM"
        const val ACTION_NOT_SPAM = "com.roamshield.action.NOT_SPAM"
        const val EXTRA_NUMBER = "number"
        const val EXTRA_CALL_ID = "call_id"
    }
}
