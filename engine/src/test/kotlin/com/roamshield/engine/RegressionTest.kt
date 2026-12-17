package com.roamshield.engine

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Fixed list of numbers and expected decisions (plan section 11, item 8).
 * The rules below mirror a realistic setup. Edit regression.csv when behaviour changes on purpose.
 */
class RegressionTest {
    private val rules = listOf(
        Rule(1, "Family", RuleType.EXACT, "+919876543210", RuleAction.ALLOW),
        Rule(2, "UAE numbers", RuleType.COUNTRY, "+971", RuleAction.ALLOW),
        Rule(3, "Bank 1600 series", RuleType.PATTERN, "+91 1600 ######", RuleAction.ALLOW),
        Rule(4, "Telemarketing 140 series", RuleType.PREFIX, "140", RuleAction.REJECT),
        Rule(5, "Loan caller", RuleType.EXACT, "+917011122233", RuleAction.SILENCE),
        Rule(6, "Pakistan", RuleType.COUNTRY, "+92", RuleAction.REJECT),
        Rule(7, "Roaming promo series", RuleType.PREFIX, "+9170111", RuleAction.REJECT, activeIn = ActiveIn.ROAMING_ONLY),
        Rule(8, "Night calls UK", RuleType.COUNTRY, "+44", RuleAction.SILENCE, timeWindow = TimeWindow(22 * 60, 7 * 60)),
    )

    @Test fun regressionSet() {
        val engine = DecisionEngine()
        val set = RuleSet(rules, "IN")
        val lines = javaClass.getResource("/regression.csv")!!.readText().lines()
            .map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val failures = mutableListOf<String>()
        for (line in lines) {
            val c = line.split(",").map { it.trim() }
            val number = c[0].ifEmpty { null }
            val ctx = CallContext("IN", isRoaming = c[1] == "roaming", minuteOfDay = TimeWindow.parseMinute(c[2])!!)
            val settings = EngineSettings(strictRoaming = c[3] == "strict", aiEnabled = c[4] == "ai")
            val d = engine.decide(number, ctx, set, settings)
            val got = "${d.verdict},${d.source}"
            val want = "${c[5]},${c[6]}"
            if (got != want) failures += "$line -> got $got (${d.reason})"
        }
        assertEquals(emptyList(), failures)
    }
}
