package com.roamshield.engine

import kotlin.math.exp
import kotlin.math.min

/** A spam score from 0 to 1 and the reasons that raised it most. */
data class SpamScore(val value: Double, val reasons: List<String>) {
    val percent: Int get() = (value * 100).toInt()
}

fun interface SpamScorer {
    fun score(number: NormalizedNumber, ctx: CallContext, stats: CallerStats): SpamScore
}

/**
 * Version 2, step 1 of the plan: a weighted score that runs on the phone with no network.
 * Each signal adds to a log-odds total that a sigmoid turns into a 0 to 1 score.
 * The weights are hand set and conservative. A trained model can replace this class later
 * because the engine only depends on [SpamScorer].
 */
class WeightedSpamScorer : SpamScorer {

    private data class Signal(val weight: Double, val reason: String)

    override fun score(number: NormalizedNumber, ctx: CallContext, stats: CallerStats): SpamScore {
        val signals = mutableListOf<Signal>()
        val homeCc = PhoneNormalizer.countryCodeFor(ctx.homeRegion)

        if (number.countryCode == INDIA_CC && number.nationalNumber.startsWith("140")) {
            signals += Signal(4.0, "140 series is reserved for telemarketing in India")
        }
        when (ctx.verification) {
            Verification.FAILED -> signals += Signal(2.5, "network says the caller ID failed verification")
            Verification.PASSED -> signals += Signal(-1.0, "network verified the caller ID")
            else -> Unit
        }
        if (!number.isValid) signals += Signal(0.8, "number format is not valid for its country")
        if (number.countryCode != 0 && number.countryCode != homeCc && !ctx.isRoaming) {
            signals += Signal(0.8, "international number")
        }
        if (stats.numberCalls7d >= 2) {
            signals += Signal(0.5 * min(stats.numberCalls7d, 6), "this number called ${stats.numberCalls7d} times this week")
        }
        if (stats.seriesCalls7d >= 3) {
            signals += Signal(0.35 * min(stats.seriesCalls7d, 10), "series called ${stats.seriesCalls7d} times this week")
        }
        if (stats.numberMarkedSpam > 0) signals += Signal(4.0, "you marked this number as spam")
        if (stats.numberMarkedNotSpam > 0) signals += Signal(-5.0, "you marked this number as not spam")
        if (stats.seriesMarkedSpam > 0) {
            signals += Signal(1.2 * min(stats.seriesMarkedSpam, 3), "you marked ${stats.seriesMarkedSpam} numbers in this series as spam")
        }
        if (stats.seriesMarkedNotSpam > 0) {
            signals += Signal(-1.5 * min(stats.seriesMarkedNotSpam, 3), "you marked numbers in this series as not spam")
        }
        if (ctx.minuteOfDay < 8 * 60 || ctx.minuteOfDay >= 21 * 60) {
            signals += Signal(0.3, "call at an unusual hour")
        }

        val logit = BIAS + signals.sumOf { it.weight }
        val value = 1.0 / (1.0 + exp(-logit))
        val reasons = signals.filter { it.weight > 0 }.sortedByDescending { it.weight }.take(3).map { it.reason }
        return SpamScore(value, reasons)
    }

    companion object {
        const val BIAS = -2.2
        const val INDIA_CC = 91
    }
}
