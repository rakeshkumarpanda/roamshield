package com.roamshield.screening

import com.roamshield.data.AppDatabase
import com.roamshield.data.ScreenedCallEntity
import com.roamshield.data.SettingsRepository
import com.roamshield.data.SpamListRepository
import com.roamshield.engine.CallerStats
import com.roamshield.engine.CommunityMatch
import com.roamshield.engine.NumberInfo
import com.roamshield.engine.NumberLookup
import com.roamshield.engine.Verification

/** Everything the app knows about one number, all from data on the phone. */
data class LookupResult(
    val info: NumberInfo,
    /** Name the network showed the last time this number called, if it sent one. */
    val networkName: String?,
    val whatWouldHappen: CallScreener.Result,
    val stats: CallerStats,
    val lastCall: ScreenedCallEntity?,
    val spamListMatch: CommunityMatch?,
)

class LookupService(
    private val db: AppDatabase,
    private val screener: CallScreener,
    private val settings: SettingsRepository,
    private val device: DeviceState,
    private val spamList: SpamListRepository,
) {
    suspend fun lookup(raw: String): LookupResult? {
        val s = settings.current()
        val region = device.homeRegion(s)
        val info = NumberLookup.lookup(raw, region) ?: return null
        val e164 = info.number.e164
        return LookupResult(
            info = info,
            networkName = db.calls().latestCallerName(e164),
            whatWouldHappen = screener.decide(e164, Verification.UNKNOWN),
            stats = screener.stats(info.number, System.currentTimeMillis()),
            lastCall = db.calls().lastCallFrom(e164),
            spamListMatch = spamList.list().match(info.number),
        )
    }
}
