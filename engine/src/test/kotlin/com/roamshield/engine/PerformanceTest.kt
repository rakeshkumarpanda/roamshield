package com.roamshield.engine

import kotlin.test.Test
import kotlin.test.assertTrue

/** Plan target: a decision in under 50 ms. The JVM here is faster than a phone, so the bar is 5 ms. */
class PerformanceTest {
    @Test fun thousandRulesDecideQuickly() {
        val rules = (0 until 1000).map { i ->
            val type = RuleType.entries[i % 4]
            val value = when (type) {
                RuleType.PREFIX -> "+91${700 + i}"
                RuleType.EXACT -> "+9198765${10000 + i}"
                RuleType.COUNTRY -> listOf("+92", "+44", "+1", "+234")[i % 4]
                RuleType.PATTERN -> "+91${800 + i}####*"
            }
            Rule(id = i.toLong(), name = "r$i", type = type, value = value,
                action = if (i % 10 == 0) RuleAction.ALLOW else RuleAction.REJECT)
        }
        val ctx = CallContext("IN", isRoaming = false, minuteOfDay = 720)
        val set = RuleSet(rules, "IN")
        val engine = DecisionEngine()
        PhoneNormalizer.warmUp("IN")
        repeat(200) { engine.decide("+91999${it}12345", ctx, set, EngineSettings()) }

        val runs = 1000
        val start = System.nanoTime()
        repeat(runs) { engine.decide("+91999${it % 10}123456", ctx, set, EngineSettings()) }
        val avgMs = (System.nanoTime() - start) / 1e6 / runs
        println("Average decision time with ${set.size} rules: %.3f ms".format(avgMs))
        assertTrue(avgMs < 5.0, "average decision took $avgMs ms")
    }
}
