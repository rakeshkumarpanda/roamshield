package com.roamshield.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DecisionEngineTest {
    private val engine = DecisionEngine()
    private val home = CallContext(homeRegion = "IN", isRoaming = false, minuteOfDay = 12 * 60)
    private val roaming = home.copy(isRoaming = true)
    private val noAi = EngineSettings(aiEnabled = false)

    private var nextId = 1L
    private fun rule(type: RuleType, value: String, action: RuleAction, name: String = "rule${nextId}") =
        Rule(id = nextId++, name = name, type = type, value = value, action = action)

    private fun decide(raw: String?, rules: List<Rule>, ctx: CallContext = home, settings: EngineSettings = noAi, stats: CallerStats = CallerStats.EMPTY) =
        engine.decide(raw, ctx, RuleSet(rules, ctx.homeRegion), settings, stats)

    @Test fun allowRuleBeatsEveryBlockRule() {
        val rules = listOf(
            rule(RuleType.EXACT, "+919876543210", RuleAction.REJECT),
            rule(RuleType.PREFIX, "+9198", RuleAction.REJECT),
            rule(RuleType.COUNTRY, "+91", RuleAction.REJECT),
            rule(RuleType.EXACT, "+919876543210", RuleAction.ALLOW, name = "Mum"),
        )
        val d = decide("9876543210", rules, settings = EngineSettings(strictRoaming = true), ctx = roaming)
        assertEquals(Verdict.ALLOW, d.verdict)
        assertEquals(DecisionSource.ALLOW_RULE, d.source)
        assertEquals("Mum", d.reason)
    }

    @Test fun allowCountryCodeKeepsUaeCallsWhileStrictRoaming() {
        val rules = listOf(rule(RuleType.COUNTRY, "+971", RuleAction.ALLOW, name = "UAE numbers"))
        val strict = EngineSettings(strictRoaming = true, aiEnabled = false)
        assertEquals(Verdict.ALLOW, decide("+971501234567", rules, roaming, strict).verdict)
        val other = decide("+919876543210", rules, roaming, strict)
        assertEquals(Verdict.REJECT, other.verdict)
        assertEquals(DecisionSource.STRICT_ROAMING, other.source)
    }

    @Test fun exactBeatsSeriesBeatsCountry() {
        val exact = rule(RuleType.EXACT, "+911401234567", RuleAction.SILENCE, name = "exact")
        val series = rule(RuleType.PREFIX, "+91140", RuleAction.REJECT, name = "Jio promo series")
        val country = rule(RuleType.COUNTRY, "+91", RuleAction.SILENCE, name = "country")
        val rules = listOf(country, series, exact)

        val a = decide("1401234567", rules)
        assertEquals(DecisionSource.EXACT_RULE, a.source)
        assertEquals(Verdict.SILENCE, a.verdict)

        val b = decide("1409999999", rules)
        assertEquals(DecisionSource.SERIES_RULE, b.source)
        assertEquals(Verdict.REJECT, b.verdict)
        assertEquals("Blocked: Jio promo series", b.label)

        val c = decide("9876543210", rules)
        assertEquals(DecisionSource.COUNTRY_RULE, c.source)
        assertEquals(Verdict.SILENCE, c.verdict)
    }

    @Test fun roamingOnlyRulesApplyOnlyWhileRoaming() {
        val r = rule(RuleType.PREFIX, "+9198", RuleAction.REJECT).copy(activeIn = ActiveIn.ROAMING_ONLY)
        assertEquals(Verdict.ALLOW, decide("9876543210", listOf(r), home).verdict)
        assertEquals(Verdict.REJECT, decide("9876543210", listOf(r), roaming).verdict)
    }

    @Test fun disabledRulesAreIgnored() {
        val r = rule(RuleType.PREFIX, "+9198", RuleAction.REJECT).copy(enabled = false)
        assertEquals(Verdict.ALLOW, decide("9876543210", listOf(r)).verdict)
    }

    @Test fun strictRoamingOnlyWhenRoaming() {
        val strict = EngineSettings(strictRoaming = true, aiEnabled = false, strictRoamingAction = BlockAction.SILENCE)
        assertEquals(Verdict.ALLOW, decide("9876543210", emptyList(), home, strict).verdict)
        assertEquals(Verdict.SILENCE, decide("9876543210", emptyList(), roaming, strict).verdict)
    }

    @Test fun hiddenNumbers() {
        assertEquals(Verdict.ALLOW, decide(null, emptyList()).verdict)
        val d = decide("", emptyList(), settings = noAi.copy(blockHiddenNumbers = true))
        assertEquals(Verdict.REJECT, d.verdict)
        assertEquals(DecisionSource.HIDDEN_NUMBER, d.source)
        assertNull(d.number)
        assertEquals(Verdict.REJECT, decide(null, emptyList(), roaming, noAi.copy(strictRoaming = true)).verdict)
    }

    @Test fun aiScoreBlocksTelemarketingSeries() {
        val settings = EngineSettings(aiEnabled = true, aiBlockAction = BlockAction.SILENCE)
        val d = decide("1401234567", emptyList(), settings = settings)
        assertEquals(Verdict.SILENCE, d.verdict)
        assertEquals(DecisionSource.AI_SCORE, d.source)
        assertTrue(d.score!!.reasons.first().contains("140"))
        assertTrue(d.reason.startsWith("likely spam ("))
    }

    @Test fun aiWarnsInTheMiddleBand() {
        val settings = EngineSettings(aiEnabled = true)
        val stats = CallerStats(numberCalls7d = 3, seriesCalls7d = 5)
        val d = decide("9876543210", emptyList(), settings = settings, stats = stats)
        assertEquals(Verdict.WARN, d.verdict, "score was ${d.score}")
    }

    @Test fun ordinaryNumberRingsWithAiOn() {
        val d = decide("9876543210", emptyList(), settings = EngineSettings())
        assertEquals(Verdict.ALLOW, d.verdict)
        assertEquals(DecisionSource.DEFAULT, d.source)
    }

    @Test fun notSpamFeedbackOverridesAi() {
        val stats = CallerStats(numberMarkedNotSpam = 1)
        assertEquals(Verdict.ALLOW, decide("1401234567", emptyList(), settings = EngineSettings(), stats = stats).verdict)
    }

    @Test fun everyBlockHasAReason() {
        val rules = listOf(rule(RuleType.PREFIX, "+91140", RuleAction.REJECT, name = "Promo"))
        val d = decide("1401234567", rules)
        assertTrue(d.verdict.isBlocked)
        assertTrue(d.reason.isNotBlank())
    }
}
