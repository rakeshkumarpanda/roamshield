package com.roamshield.screening

import android.os.Build
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection
import android.util.Log
import com.roamshield.RoamShieldApp
import com.roamshield.engine.Verdict
import com.roamshield.engine.Verification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Android calls this for every incoming call from a number that is not in the contacts,
 * once RoamShield holds the "Caller ID and spam" role.
 */
class RoamShieldScreeningService : CallScreeningService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onScreenCall(details: Call.Details) {
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) {
            respondToCall(details, CallResponse.Builder().build())
            return
        }
        val app = application as RoamShieldApp
        val raw = details.handle?.schemeSpecificPart
        val verification = verificationOf(details)
        // The name the network sends (CNAP in India), when it is allowed to be shown.
        val callerName = details.callerDisplayName
            ?.takeIf { details.callerDisplayNamePresentation == android.telecom.TelecomManager.PRESENTATION_ALLOWED }
        val responded = AtomicBoolean(false)

        scope.launch {
            val result = withTimeoutOrNull(DECISION_TIMEOUT_MS) {
                app.container.screener.decide(raw, verification, callerName = callerName)
            }
            val response = if (result == null) {
                Log.w(TAG, "Decision timed out, letting the call ring")
                CallResponse.Builder().build()
            } else {
                Log.i(TAG, "${result.decision.verdict} ${result.decision.reason} in ${result.elapsedMs} ms")
                buildResponse(result.decision.verdict)
            }
            if (responded.compareAndSet(false, true)) respondToCall(details, response)

            // Record and notify after answering, in the app scope so it survives the service unbinding.
            if (result != null) app.container.afterScreening(result)
        }
    }

    private fun buildResponse(verdict: Verdict): CallResponse {
        val b = CallResponse.Builder()
        when (verdict) {
            Verdict.REJECT -> b.setDisallowCall(true).setRejectCall(true).setSkipNotification(true).setSkipCallLog(false)
            Verdict.SILENCE -> b.setSilenceCall(true)
            Verdict.WARN, Verdict.ALLOW -> Unit
        }
        return b.build()
    }

    private fun verificationOf(details: Call.Details): Verification {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return Verification.UNKNOWN
        return when (details.callerNumberVerificationStatus) {
            Connection.VERIFICATION_STATUS_PASSED -> Verification.PASSED
            Connection.VERIFICATION_STATUS_FAILED -> Verification.FAILED
            Connection.VERIFICATION_STATUS_NOT_VERIFIED -> Verification.NOT_VERIFIED
            else -> Verification.UNKNOWN
        }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "RoamShield"
        /** Android waits about 5 seconds for an answer. Stay well inside that. */
        private const val DECISION_TIMEOUT_MS = 3_000L
    }
}
