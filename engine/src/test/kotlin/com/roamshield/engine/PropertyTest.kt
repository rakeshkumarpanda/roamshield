package com.roamshield.engine

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Random numbers against random rule sets. Seeds are fixed so a failure can be replayed.
 */
class PropertyTest {
    private val engine = DecisionEngine()

    private fun randomDigits(r: Random, n: Int) = (1..n).joinToString("") { r.nextInt(10).toString() }

    private fun randomNumber(r: Random): String = when (r.nextInt(4)) {
        0 -> "+91" + (6 + r.nextInt(4)) + randomDigits(r, 9)
        1 -> "+91140" + randomDigits(r, 7)
        2 -> "+97150" + randomDigits(r, 7)
        else -> "+" + (1 + r.nextInt(98)) + randomDigits(r, 8 + r.nextInt(4))
    }

    private fun randomRule(r: Random, id: Long, sample: String): Rule {
        val type = RuleType.entries[r.nextInt(RuleType.entries.size)]
        val action = RuleAction.entries[r.nextInt(RuleAction.entries.size)]
        val value = when (type) {
            RuleType.PREFIX -> sample.take(3 + r.nextInt(sample.length - 3))
            RuleType.EXACT -> sample
            RuleType.COUNTRY -> listOf("+91", "+971", "+1", "+92", "+44")[r.nextInt(5)]
            RuleType.PATTERN -> sample.take(4) + "#".repeat(r.nextInt(3)) + "*"
        }
        return Rule(
            id = id, name = "r$id", type = type, value = value, action = action,
            activeIn = ActiveIn.entries[r.nextInt(ActiveIn.entries.size)],
            timeWindow = if (r.nextInt(4) == 0) TimeWindow(r.nextInt(1440), r.nextInt(1440)) else null,
            enabled = r.nextInt(10) != 0,
        )
    }

    @Test fun allowRulesAlwaysWin() {
        repeat(300) { seed ->
            val r = Random(seed)
            val numbers = List(20) { randomNumber(r) }
            val rules = List(15) { randomRule(r, it.toLong() + 1, numbers[r.nextInt(numbers.size)]) }
            val ctx = CallContext("IN", isRoaming = r.nextBoolean(), minuteOfDay = r.nextInt(1440))
            val settings = EngineSettings(strictRoaming = r.nextBoolean(), aiEnabled = r.nextBoolean(), blockHiddenNumbers = true)
            val set = RuleSet(rules, "IN")
            for (raw in numbers) {
                val n = PhoneNormalizer.normalize(raw, "IN")!!
                val anyAllow = rules.any { rule ->
                    rule.isAllow && rule.isActive(ctx) && CompiledRule.compile(rule, "IN")?.matches(n) == true
                }
                val d = engine.decide(raw, ctx, set, settings)
                if (anyAllow) {
                    assertEquals(Verdict.ALLOW, d.verdict, "seed=$seed number=$raw rules=$rules")
                    assertEquals(DecisionSource.ALLOW_RULE, d.source)
                }
                if (d.verdict.isBlocked) {
                    assertTrue(d.reason.isNotBlank(), "block without reason, seed=$seed")
                    assertTrue(!anyAllow)
                }
            }
        }
    }

    @Test fun ruleOrderDoesNotChangeWhichStepDecides() {
        val r = Random(42)
        val numbers = List(50) { randomNumber(r) }
        val rules = List(30) { randomRule(r, it.toLong() + 1, numbers[r.nextInt(numbers.size)]) }
        val ctx = CallContext("IN", isRoaming = true, minuteOfDay = 600)
        val a = RuleSet(rules, "IN")
        val b = RuleSet(rules.shuffled(r), "IN")
        for (raw in numbers) {
            val first = engine.decide(raw, ctx, a, EngineSettings())
            val second = engine.decide(raw, ctx, b, EngineSettings())
            assertEquals(first.source, second.source, "number=$raw")
            assertEquals(first.verdict == Verdict.ALLOW, second.verdict == Verdict.ALLOW, "number=$raw")
        }
    }
}
