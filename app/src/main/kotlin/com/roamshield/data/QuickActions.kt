package com.roamshield.data

import com.roamshield.engine.PhoneNormalizer
import com.roamshield.engine.Rule
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleType
import com.roamshield.screening.CallScreener

/** One-tap actions from history and notifications. Numbers passed in are already E.164. */
class QuickActions(
    private val rules: RulesRepository,
    private val db: AppDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun blockNumber(e164: String): Long =
        rules.save(Rule(name = "Blocked $e164", type = RuleType.EXACT, value = e164, action = RuleAction.REJECT))

    suspend fun allowNumber(e164: String): Long =
        rules.save(Rule(name = "Allowed $e164", type = RuleType.EXACT, value = e164, action = RuleAction.ALLOW))

    /** Blocks every number that starts with [prefix], for example "+9114012". */
    suspend fun blockSeries(prefix: String): Long =
        rules.save(Rule(name = "Series $prefix", type = RuleType.PREFIX, value = prefix, action = RuleAction.REJECT))

    suspend fun feedback(callId: Long?, e164: String, spam: Boolean) {
        val n = PhoneNormalizer.normalize(e164, "IN") ?: return
        db.feedback().insert(
            FeedbackEntity(
                callId = callId,
                number = n.e164,
                series = PhoneNormalizer.seriesOf(n),
                label = if (spam) CallScreener.SPAM else CallScreener.NOT_SPAM,
                time = clock(),
            ),
        )
    }
}
