package com.roamshield.screening

import com.roamshield.data.AppDatabase
import com.roamshield.data.AppSettings
import com.roamshield.data.RulesRepository
import com.roamshield.data.ScreenedCallEntity
import com.roamshield.data.SettingsRepository
import com.roamshield.data.SpamListRepository
import com.roamshield.engine.CallContext
import com.roamshield.engine.CallerStats
import com.roamshield.engine.Decision
import com.roamshield.engine.DecisionEngine
import com.roamshield.engine.NormalizedNumber
import com.roamshield.engine.PhoneNormalizer
import com.roamshield.engine.Verification
import java.time.Instant
import java.time.ZoneId

/**
 * Glue between Android and the pure Kotlin decision engine.
 * Reads rules, settings and local history, decides, then records the result.
 * Everything here is on the phone. Nothing goes over the network.
 */
class CallScreener(
    private val db: AppDatabase,
    private val rules: RulesRepository,
    private val settingsRepo: SettingsRepository,
    private val device: DeviceState,
    private val spamList: SpamListRepository,
    private val engine: DecisionEngine = DecisionEngine(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Result(
        val decision: Decision,
        val ctx: CallContext,
        val settings: AppSettings,
        val elapsedMs: Long,
        /** Name the network showed for the caller (CNAP), if any. */
        val callerName: String? = null,
    )

    suspend fun decide(
        rawNumber: String?,
        verification: Verification,
        roamingOverride: Boolean? = null,
        settingsOverride: AppSettings? = null,
        callerName: String? = null,
    ): Result {
        val started = System.nanoTime()
        val settings = settingsOverride ?: settingsRepo.current()
        val info = device.network()
        val region = device.homeRegion(settings, info)
        val now = clock()
        val local = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
        val ctx = CallContext(
            homeRegion = region,
            isRoaming = roamingOverride ?: device.isRoaming(settings, info),
            minuteOfDay = local.hour * 60 + local.minute,
            dayOfWeek = local.dayOfWeek.value,
            verification = verification,
        )
        val ruleSet = rules.ruleSet(region)
        val number = PhoneNormalizer.normalize(rawNumber, region)
        val stats = if (number != null && settings.engine.aiEnabled) stats(number, now) else CallerStats.EMPTY
        val community = if (settings.engine.communityEnabled) spamList.list() else com.roamshield.engine.CommunityList.EMPTY
        val decision = engine.decide(rawNumber, ctx, ruleSet, settings.engine, stats, community)
        return Result(decision, ctx, settings, (System.nanoTime() - started) / 1_000_000, callerName?.trim()?.ifEmpty { null })
    }

    suspend fun stats(number: NormalizedNumber, now: Long): CallerStats {
        val calls = db.calls()
        val fb = db.feedback()
        val series = PhoneNormalizer.seriesOf(number)
        return CallerStats(
            numberCalls7d = calls.countNumberSince(number.e164, now - DAY * 7),
            seriesCalls1d = calls.countSeriesSince(series, now - DAY),
            seriesCalls7d = calls.countSeriesSince(series, now - DAY * 7),
            seriesCalls30d = calls.countSeriesSince(series, now - DAY * 30),
            numberMarkedSpam = fb.countForNumber(number.e164, SPAM),
            numberMarkedNotSpam = fb.countForNumber(number.e164, NOT_SPAM),
            seriesMarkedSpam = fb.countForSeries(series, SPAM),
            seriesMarkedNotSpam = fb.countForSeries(series, NOT_SPAM),
        )
    }

    /** Stores the screened call in the in-app history. Returns its id. */
    suspend fun record(result: Result): Long {
        val d = result.decision
        val entity = ScreenedCallEntity(
            number = d.number?.e164.orEmpty(),
            series = d.number?.let { PhoneNormalizer.seriesOf(it) }.orEmpty(),
            time = clock(),
            verdict = d.verdict.name,
            source = d.source.name,
            reason = d.reason,
            ruleId = d.rule?.id,
            aiScore = d.score?.value,
            aiReasons = d.score?.reasons?.joinToString("\n").orEmpty(),
            roaming = result.ctx.isRoaming,
            callerName = result.callerName,
        )
        val id = db.calls().insert(entity)
        db.calls().deleteOlderThan(clock() - DAY * result.settings.historyDays)
        return id
    }

    companion object {
        const val DAY = 24L * 60 * 60 * 1000
        const val SPAM = "SPAM"
        const val NOT_SPAM = "NOT_SPAM"
    }
}
