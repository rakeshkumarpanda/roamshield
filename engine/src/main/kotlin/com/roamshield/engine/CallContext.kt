package com.roamshield.engine

import kotlinx.serialization.Serializable

/** The network's check of the caller's number (STIR/SHAKEN style), as Android reports it. */
enum class Verification { UNKNOWN, NOT_VERIFIED, PASSED, FAILED }

/** Everything the engine knows about the moment of the call, apart from the number. */
data class CallContext(
    /** ISO 3166 region of the home SIM, for example "IN". Used to read numbers without a country code. */
    val homeRegion: String,
    val isRoaming: Boolean,
    /** Minutes after local midnight, 0 to 1439. */
    val minuteOfDay: Int,
    /** 1 = Monday to 7 = Sunday (ISO). */
    val dayOfWeek: Int = 1,
    val verification: Verification = Verification.UNKNOWN,
)

/** Default action used when the AI score or strict roaming blocks a call. */
@Serializable
enum class BlockAction { REJECT, SILENCE }

data class EngineSettings(
    /** While roaming, block every unknown number that no allow rule covers. */
    val strictRoaming: Boolean = false,
    val strictRoamingAction: BlockAction = BlockAction.REJECT,
    /** Block calls that show no number (private or withheld). */
    val blockHiddenNumbers: Boolean = false,
    val aiEnabled: Boolean = true,
    /** Score at or above this blocks the call. */
    val blockThreshold: Double = 0.85,
    /** Score at or above this lets the call ring with a warning label. */
    val warnThreshold: Double = 0.60,
    val aiBlockAction: BlockAction = BlockAction.SILENCE,
    /** Block numbers that appear in the downloaded spam list. */
    val communityEnabled: Boolean = true,
    val communityAction: BlockAction = BlockAction.REJECT,
)

/** History the app has collected about this caller and its series. All counts are local to the phone. */
data class CallerStats(
    val numberCalls7d: Int = 0,
    val seriesCalls1d: Int = 0,
    val seriesCalls7d: Int = 0,
    val seriesCalls30d: Int = 0,
    val numberMarkedSpam: Int = 0,
    val numberMarkedNotSpam: Int = 0,
    val seriesMarkedSpam: Int = 0,
    val seriesMarkedNotSpam: Int = 0,
) {
    companion object {
        val EMPTY = CallerStats()
    }
}
