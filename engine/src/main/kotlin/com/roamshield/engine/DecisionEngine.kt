package com.roamshield.engine

/** What the phone does with the call. */
enum class Verdict {
    /** Rings normally. */
    ALLOW,

    /** Rings, with a warning label. */
    WARN,

    /** Does not ring. Shows as a missed call. */
    SILENCE,

    /** Rejected before it rings. */
    REJECT;

    val isBlocked: Boolean get() = this == SILENCE || this == REJECT
}

/** Which step of the decision order produced the result. */
enum class DecisionSource {
    ALLOW_RULE, HIDDEN_NUMBER, EXACT_RULE, SERIES_RULE, COUNTRY_RULE, STRICT_ROAMING, COMMUNITY_LIST, AI_SCORE, DEFAULT
}

data class Decision(
    val verdict: Verdict,
    val source: DecisionSource,
    /** Short human-readable reason. Every block stores one. */
    val reason: String,
    val number: NormalizedNumber?,
    val rule: Rule? = null,
    val score: SpamScore? = null,
) {
    /** Label for notifications and history, for example "Blocked: Jio promo series". */
    val label: String
        get() = when (verdict) {
            Verdict.REJECT -> "Blocked: $reason"
            Verdict.SILENCE -> "Silenced: $reason"
            Verdict.WARN -> "Possible spam: $reason"
            Verdict.ALLOW -> "Allowed: $reason"
        }
}

/**
 * Decides what to do with an incoming call from a number that is not a contact.
 * Order, first match wins (plan section 8):
 *  1. allow rules, 2. exact block rules, 3. prefix and pattern rules (most specific first),
 *  4. country rules, 5. strict roaming, 6. downloaded spam list,
 *  7. AI score, 8. default allow.
 * Runs fully on the device. It never touches the network.
 */
class DecisionEngine(
    private val scorer: SpamScorer = WeightedSpamScorer(),
) {
    fun decide(
        rawNumber: String?,
        ctx: CallContext,
        rules: RuleSet,
        settings: EngineSettings,
        stats: CallerStats = CallerStats.EMPTY,
        community: CommunityList = CommunityList.EMPTY,
    ): Decision {
        val number = PhoneNormalizer.normalize(rawNumber, ctx.homeRegion)
            ?: return hiddenNumber(ctx, settings)

        rules.allowMatch(number, ctx)?.let {
            return Decision(Verdict.ALLOW, DecisionSource.ALLOW_RULE, it.name, number, rule = it)
        }
        rules.exactBlock(number, ctx)?.let { return blockByRule(it, number, DecisionSource.EXACT_RULE) }
        rules.seriesBlock(number, ctx)?.let { return blockByRule(it, number, DecisionSource.SERIES_RULE) }
        rules.countryBlock(number, ctx)?.let { return blockByRule(it, number, DecisionSource.COUNTRY_RULE) }

        if (ctx.isRoaming && settings.strictRoaming) {
            return Decision(
                settings.strictRoamingAction.toVerdict(), DecisionSource.STRICT_ROAMING,
                "strict roaming mode", number,
            )
        }

        if (settings.communityEnabled) {
            community.match(number)?.let { m ->
                return Decision(settings.communityAction.toVerdict(), DecisionSource.COMMUNITY_LIST, m.reason, number)
            }
        }

        if (settings.aiEnabled) {
            val score = scorer.score(number, ctx, stats)
            val reasonText = "likely spam (${score.percent}%)"
            if (score.value >= settings.blockThreshold) {
                return Decision(settings.aiBlockAction.toVerdict(), DecisionSource.AI_SCORE, reasonText, number, score = score)
            }
            if (score.value >= settings.warnThreshold) {
                return Decision(Verdict.WARN, DecisionSource.AI_SCORE, reasonText, number, score = score)
            }
            return Decision(Verdict.ALLOW, DecisionSource.DEFAULT, "no rule matched", number, score = score)
        }
        return Decision(Verdict.ALLOW, DecisionSource.DEFAULT, "no rule matched", number)
    }

    private fun hiddenNumber(ctx: CallContext, settings: EngineSettings): Decision =
        if (settings.blockHiddenNumbers || (ctx.isRoaming && settings.strictRoaming)) {
            Decision(Verdict.REJECT, DecisionSource.HIDDEN_NUMBER, "hidden number", null)
        } else {
            Decision(Verdict.ALLOW, DecisionSource.HIDDEN_NUMBER, "hidden number", null)
        }

    private fun blockByRule(rule: Rule, number: NormalizedNumber, source: DecisionSource): Decision {
        val verdict = if (rule.action == RuleAction.SILENCE) Verdict.SILENCE else Verdict.REJECT
        return Decision(verdict, source, rule.name, number, rule = rule)
    }

    private fun BlockAction.toVerdict(): Verdict = if (this == BlockAction.SILENCE) Verdict.SILENCE else Verdict.REJECT
}
