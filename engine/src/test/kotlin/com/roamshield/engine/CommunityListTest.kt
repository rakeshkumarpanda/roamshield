package com.roamshield.engine

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CommunityListTest {
    private fun n(raw: String) = PhoneNormalizer.normalize(raw, "IN")!!
    private val list = CommunityList(
        listOf(
            SpamEntry(RuleType.PREFIX, "+91140", SpamCategory.TELEMARKETING, "Telemarketing 140 series"),
            SpamEntry(RuleType.PREFIX, "+9114012", SpamCategory.LOAN, "Loan series"),
            SpamEntry(RuleType.EXACT, "+919876500000", SpamCategory.SCAM, "Fake KYC call"),
            SpamEntry(RuleType.EXACT, "not a number", SpamCategory.SCAM),
            SpamEntry(RuleType.COUNTRY, "+92", SpamCategory.SCAM),
        ),
    )
    private val engine = DecisionEngine()
    private val ctx = CallContext("IN", isRoaming = false, minuteOfDay = 720)

    @Test fun matchesExactThenLongestPrefix() {
        assertEquals("Fake KYC call", list.match(n("9876500000"))?.reason)
        assertEquals("Loan series", list.match(n("1401234567"))?.reason)
        assertEquals("Telemarketing 140 series", list.match(n("1409999999"))?.reason)
        assertNull(list.match(n("9876543210")))
        assertEquals(3, list.size)
    }

    @Test fun engineBlocksListedNumbersAfterRules() {
        val settings = EngineSettings(aiEnabled = false)
        val d = engine.decide("9876500000", ctx, RuleSet(emptyList(), "IN"), settings, community = list)
        assertEquals(Verdict.REJECT, d.verdict)
        assertEquals(DecisionSource.COMMUNITY_LIST, d.source)
        assertEquals("Blocked: Fake KYC call", d.label)

        val allow = Rule(1, "Known", RuleType.EXACT, "+919876500000", RuleAction.ALLOW)
        assertEquals(Verdict.ALLOW, engine.decide("9876500000", ctx, RuleSet(listOf(allow), "IN"), settings, community = list).verdict)

        val off = settings.copy(communityEnabled = false)
        assertEquals(Verdict.ALLOW, engine.decide("9876500000", ctx, RuleSet(emptyList(), "IN"), off, community = list).verdict)

        val silence = settings.copy(communityAction = BlockAction.SILENCE)
        assertEquals(Verdict.SILENCE, engine.decide("9876500000", ctx, RuleSet(emptyList(), "IN"), silence, community = list).verdict)
    }

    @Test fun feedRoundTripAndValidation() {
        val feed = SpamListFeed(updatedAt = "2026-12-17T00:00:00Z", entries = listOf(SpamEntry(RuleType.PREFIX, "+91140")))
        assertEquals(feed, SpamListFeed.decode(SpamListFeed.encode(feed)))
        assertFailsWith<IllegalArgumentException> { SpamListFeed.decode("[]") }
        assertFailsWith<IllegalArgumentException> { SpamListFeed.decode("""{"format":"x","version":1}""") }
        assertFailsWith<IllegalArgumentException> { SpamListFeed.decode("""{"format":"roamshield-spam-list","version":9}""") }
    }

    /** The list published in this repository must always parse, or every phone stops updating. */
    @Test fun publishedListIsValid() {
        val file = File("../spam-list/v1/list.json").takeIf { it.exists() } ?: File("spam-list/v1/list.json")
        assertTrue(file.exists(), "spam list not found at ${file.absolutePath}")
        val feed = SpamListFeed.decode(file.readText())
        assertTrue(feed.entries.isNotEmpty())
        for (e in feed.entries) {
            assertTrue(e.type == RuleType.EXACT || e.type == RuleType.PREFIX, "unsupported type in $e")
            assertTrue(Regex("\\+\\d{2,15}").matches(e.value), "value must be + and digits: $e")
        }
        assertEquals(feed.entries.size, CommunityList(feed.entries).size)
    }
}
