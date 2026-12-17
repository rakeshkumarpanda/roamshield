package com.roamshield.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.roamshield.R
import com.roamshield.data.AppSettings
import com.roamshield.engine.Decision
import com.roamshield.engine.DecisionSource
import com.roamshield.engine.Verdict
import com.roamshield.ui.MainActivity

/** Short labels for screened calls, for example "Blocked: Jio promo series". */
class Notifier(private val context: Context) {

    fun createChannels() {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_BLOCKED, "Blocked calls", NotificationManager.IMPORTANCE_LOW).apply {
                description = "A short label each time RoamShield blocks or silences a call"
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_LABELS, "Caller labels", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Warnings and labels for unknown callers while the phone rings"
            },
        )
    }

    fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun onScreened(callId: Long, decision: Decision, settings: AppSettings, callerName: String? = null) {
        if (!canPost()) return
        val verdict = decision.verdict
        val wanted = when {
            verdict.isBlocked -> settings.notifyBlocked
            verdict == Verdict.WARN -> settings.notifyWarned
            decision.source == DecisionSource.DEFAULT -> settings.notifyAllowedUnknown
            else -> false
        }
        if (!wanted) return

        val number = listOfNotNull(callerName, decision.number?.e164 ?: "Hidden number").joinToString("  ·  ")
        val reasons = decision.score?.reasons.orEmpty()
        val text = buildString {
            append(number)
            if (reasons.isNotEmpty()) append("\n").append(reasons.joinToString("\n") { "• $it" })
        }
        val title = when (verdict) {
            Verdict.ALLOW -> "Unknown caller from series ${decision.number?.let { com.roamshield.engine.PhoneNormalizer.seriesOf(it) } ?: ""}"
            else -> decision.label
        }
        val channel = if (verdict.isBlocked) CHANNEL_BLOCKED else CHANNEL_LABELS

        val builder = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_shield)
            .setContentTitle(title)
            .setContentText(number)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setCategory(if (verdict.isBlocked) NotificationCompat.CATEGORY_STATUS else NotificationCompat.CATEGORY_CALL)
            .setContentIntent(openApp())

        val e164 = decision.number?.e164
        if (e164 != null) {
            if (verdict.isBlocked) {
                builder.addAction(0, "Allow number", action(ActionReceiver.ACTION_ALLOW, callId, e164))
                builder.addAction(0, "Not spam", action(ActionReceiver.ACTION_NOT_SPAM, callId, e164))
            } else {
                builder.addAction(0, "Block number", action(ActionReceiver.ACTION_BLOCK, callId, e164))
                builder.addAction(0, if (verdict == Verdict.WARN) "Not spam" else "Spam",
                    action(if (verdict == Verdict.WARN) ActionReceiver.ACTION_NOT_SPAM else ActionReceiver.ACTION_SPAM, callId, e164))
            }
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId(callId), builder.build())
        } catch (_: SecurityException) {
            // Permission was revoked between the check and the post.
        }
    }

    fun cancel(callId: Long) {
        NotificationManagerCompat.from(context).cancel(notificationId(callId))
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_HISTORY),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun action(action: String, callId: Long, number: String): PendingIntent {
        val intent = Intent(context, ActionReceiver::class.java)
            .setAction(action)
            .putExtra(ActionReceiver.EXTRA_CALL_ID, callId)
            .putExtra(ActionReceiver.EXTRA_NUMBER, number)
        val requestCode = (callId * 8 + action.hashCode() % 8).toInt()
        return PendingIntent.getBroadcast(context, requestCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun notificationId(callId: Long): Int = (callId % Int.MAX_VALUE).toInt() + 1000

    companion object {
        const val CHANNEL_BLOCKED = "blocked"
        const val CHANNEL_LABELS = "labels"
    }
}
