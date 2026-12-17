package com.roamshield.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RuleMatcherTest {
    private val home = CallContext(homeRegion = "IN", isRoaming = false, minuteOfDay = 12 * 60)
    private val roaming = home.copy(isRoaming = true)

    private fun num(raw: String) = PhoneNormalizer.normalize(raw, "IN")!!
    private fun rule(type: RuleType, value: String, action: RuleAction = RuleAction.REJECT, id: Long = 1) =
        Rule(id = id, name = "r$id", type = type, value = value, action = action)

    private fun matches(r: Rule, raw: String) = CompiledRule.compile(r, "IN")!!.matches(num(raw))

    @Test fun prefixMatchesSeriesOnly() {
        val r = rule(RuleType.PREFIX, "+91 140")
        assertTrue(matches(r, "1401234567"))
        assertTrue(matches(r, "+91 140 999 0000"))
        assertFalse(matches(r, "9140123456"))
        assertFalse(matches(r, "+971140123456"))
    }

    @Test fun nationalPrefixIsReadInHomeRegion() {
        assertTrue(matches(rule(RuleType.PREFIX, "140"), "+911401234567"))
    }

    @Test fun patternWildcards() {
        val r = rule(RuleType.PATTERN, "+91 1600 ######")
        assertTrue(matches(r, "+911600123456"))
        assertFalse(matches(r, "+9116001234567"))
        assertFalse(matches(r, "+91160012345"))
        val star = rule(RuleType.PATTERN, "+9180*99")
        assertTrue(matches(star, "+918012345699"))
        assertFalse(matches(star, "+918012345600"))
    }

    @Test fun countryCode() {
        val r = rule(RuleType.COUNTRY, "+92")
        assertTrue(matches(r, "+92 300 1234567"))
        assertFalse(matches(r, "+971501234567"))
        // +1 must not match +1xxx style codes of other countries
        val us = rule(RuleType.COUNTRY, "+1")
        assertTrue(matches(us, "+1 650 253 0000"))
        assertFalse(matches(us, "+971501234567"))
    }

    @Test fun exactNumber() {
        val r = rule(RuleType.EXACT, "098765 43210")
        assertTrue(matches(r, "+919876543210"))
        assertFalse(matches(r, "+919876543211"))
    }

    @Test fun badValuesDoNotCompile() {
        assertNull(CompiledRule.compile(rule(RuleType.PREFIX, "abc"), "IN"))
        assertNull(CompiledRule.compile(rule(RuleType.COUNTRY, "+999"), "IN"))
        assertNotNull(RuleSet.validate(RuleType.PREFIX, "12a", "IN"))
        assertNull(RuleSet.validate(RuleType.PREFIX, "+91 140", "IN"))
        assertNotNull(RuleSet.validate(RuleType.PATTERN, "", "IN"))
    }

    @Test fun activeInRoamingState() {
        val r = rule(RuleType.PREFIX, "+91140").copy(activeIn = ActiveIn.ROAMING_ONLY)
        assertFalse(r.isActive(home))
        assertTrue(r.isActive(roaming))
        val h = r.copy(activeIn = ActiveIn.HOME_ONLY)
        assertTrue(h.isActive(home))
        assertFalse(h.isActive(roaming))
        assertFalse(r.copy(enabled = false).isActive(roaming))
    }

    @Test fun timeWindows() {
        val day = TimeWindow(9 * 60, 18 * 60)
        assertTrue(day.contains(9 * 60))
        assertTrue(day.contains(17 * 60 + 59))
        assertFalse(day.contains(18 * 60))
        assertFalse(day.contains(8 * 60))
        val night = TimeWindow(22 * 60, 7 * 60)
        assertTrue(night.contains(23 * 60))
        assertTrue(night.contains(0))
        assertTrue(night.contains(6 * 60 + 59))
        assertFalse(night.contains(7 * 60))
        assertFalse(night.contains(12 * 60))
        assertTrue(TimeWindow(0, 0).contains(500))
        assertEquals(22 * 60 + 5, TimeWindow.parseMinute("22:05"))
        assertNull(TimeWindow.parseMinute("24:00"))
        assertEquals("22:00 to 07:00", night.label())

        val r = rule(RuleType.PREFIX, "+91140").copy(timeWindow = night)
        assertFalse(r.isActive(home))
        assertTrue(r.isActive(home.copy(minuteOfDay = 23 * 60)))
    }

    @Test fun mostSpecificSeriesRuleWins() {
        val set = RuleSet(
            listOf(
                rule(RuleType.PREFIX, "+91140", id = 1).copy(name = "All 140"),
                rule(RuleType.PREFIX, "+9114012", RuleAction.SILENCE, id = 2).copy(name = "140 12 block"),
                rule(RuleType.PATTERN, "+911409#####*", id = 3).copy(name = "Pattern"),
            ),
            "IN",
        )
        assertEquals("140 12 block", set.seriesBlock(num("1401234567"), home)?.name)
        assertEquals("Pattern", set.seriesBlock(num("1409934567"), home)?.name)
    }
}
