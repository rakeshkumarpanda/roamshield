package com.roamshield.screening

import android.content.Context
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.roamshield.data.AppSettings
import com.roamshield.data.RoamingMode
import java.util.Locale

/** What the phone knows about its SIM and network. Needs no runtime permission. */
data class NetworkInfo(
    val simCountry: String,
    val networkCountry: String,
    val networkRoaming: Boolean,
)

class DeviceState(private val context: Context) {

    private fun telephony(): TelephonyManager? {
        val base = context.getSystemService(TelephonyManager::class.java) ?: return null
        val subId = SubscriptionManager.getDefaultVoiceSubscriptionId()
        return if (subId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) base.createForSubscriptionId(subId) else base
    }

    /** isNetworkRoaming, simCountryIso and networkCountryIso need no permission. */
    fun network(): NetworkInfo {
        val tm = telephony()
        return NetworkInfo(
            simCountry = tm?.simCountryIso.orEmpty().uppercase(Locale.ROOT),
            networkCountry = tm?.networkCountryIso.orEmpty().uppercase(Locale.ROOT),
            networkRoaming = runCatching { tm?.isNetworkRoaming ?: false }.getOrDefault(false),
        )
    }

    fun homeRegion(settings: AppSettings, info: NetworkInfo = network()): String =
        settings.homeRegionOverride.trim().uppercase(Locale.ROOT).ifEmpty { null }
            ?: info.simCountry.ifEmpty { null }
            ?: Locale.getDefault().country.uppercase(Locale.ROOT).ifEmpty { null }
            ?: "IN"

    fun isRoaming(settings: AppSettings, info: NetworkInfo = network()): Boolean = when (settings.roamingMode) {
        RoamingMode.ALWAYS_ON -> true
        RoamingMode.OFF -> false
        RoamingMode.AUTO -> info.networkRoaming
    }
}
