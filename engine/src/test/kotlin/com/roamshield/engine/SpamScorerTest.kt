package com.roamshield.engine

import kotlin.test.Test
import kotlin.test.assertTrue

class SpamScorerTest {
    private val scorer = WeightedSpamScorer()
    private val ctx = CallContext(homeRegion = "IN", isRoaming = false, minuteOfDay = 12 * 60)
    private fun n(raw: String) = PhoneNormalizer.normalize(raw, "IN")!!

    @Test fun plainMobileIsLowRisk() {
        assertTrue(scorer.score(n("9876543210"), ctx, CallerStats.EMPTY).value < 0.2)
    }

    @Test fun moreSeriesCallsRaiseTheScore() {
        val low = scorer.score(n("9876543210"), ctx, CallerStats(seriesCalls7d = 3)).value
        val high = scorer.score(n("9876543210"), ctx, CallerStats(seriesCalls7d = 9)).value
        assertTrue(high > low)
    }

    @Test fun failedVerificationRaisesScore() {
        val base = scorer.score(n("9876543210"), ctx, CallerStats.EMPTY).value
        val failed = scorer.score(n("9876543210"), ctx.copy(verification = Verification.FAILED), CallerStats.EMPTY)
        assertTrue(failed.value > base)
        assertTrue(failed.reasons.any { it.contains("verification") })
    }

    @Test fun reasonsAreAtMostThree() {
        val stats = CallerStats(numberCalls7d = 5, seriesCalls7d = 9, numberMarkedSpam = 1, seriesMarkedSpam = 2)
        val s = scorer.score(n("1401234567"), ctx.copy(minuteOfDay = 23 * 60, verification = Verification.FAILED), stats)
        assertTrue(s.reasons.size == 3)
        assertTrue(s.value > 0.99)
    }

    @Test fun internationalOnlyCountsAtHome() {
        val uae = n("+971501234567")
        val atHome = scorer.score(uae, ctx, CallerStats.EMPTY).value
        val roaming = scorer.score(uae, ctx.copy(isRoaming = true), CallerStats.EMPTY).value
        assertTrue(atHome > roaming)
    }
}
