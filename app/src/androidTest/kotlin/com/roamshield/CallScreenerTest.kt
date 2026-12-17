package com.roamshield

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.roamshield.data.AppDatabase
import com.roamshield.data.AppSettings
import com.roamshield.data.QuickActions
import com.roamshield.data.RoamingMode
import com.roamshield.data.RulesRepository
import com.roamshield.data.SettingsRepository
import com.roamshield.data.SpamListRepository
import com.roamshield.screening.LookupService
import com.roamshield.engine.ActiveIn
import com.roamshield.engine.DecisionSource
import com.roamshield.engine.EngineSettings
import com.roamshield.engine.Rule
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleType
import com.roamshield.engine.Verdict
import com.roamshield.engine.Verification
import com.roamshield.screening.CallScreener
import com.roamshield.screening.DeviceState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the real Android glue (Room, settings, libphonenumber on ART) against an in-memory database. */
@RunWith(AndroidJUnit4::class)
class CallScreenerTest {
    private lateinit var db: AppDatabase
    private lateinit var rules: RulesRepository
    private lateinit var screener: CallScreener
    private lateinit var actions: QuickActions
    private lateinit var spamList: SpamListRepository
    private lateinit var lookup: LookupService
    private var feed = """{"format":"roamshield-spam-list","version":1,"updatedAt":"2026-12-17T00:00:00Z",
        "entries":[{"type":"EXACT","value":"+919876500000","category":"SCAM","label":"Fake KYC call"}]}"""

    private val home = AppSettings(engine = EngineSettings(aiEnabled = false), homeRegionOverride = "IN", roamingMode = RoamingMode.OFF)
    private val roaming = home.copy(roamingMode = RoamingMode.ALWAYS_ON)

    @Before fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        db = AppDatabase.inMemory(ctx)
        rules = RulesRepository(db.rules())
        val settings = SettingsRepository(ctx)
        spamList = SpamListRepository(db.community(), settings, download = { feed })
        screener = CallScreener(db, rules, settings, DeviceState(ctx), spamList)
        actions = QuickActions(rules, db)
        lookup = LookupService(db, screener, settings, DeviceState(ctx), spamList)
    }

    @After fun tearDown() = db.close()

    private fun decide(raw: String?, settings: AppSettings = home) = runBlocking {
        screener.decide(raw, Verification.UNKNOWN, settingsOverride = settings)
    }

    @Test fun seriesRuleRejects() = runBlocking {
        rules.save(Rule(name = "Jio promo series", type = RuleType.PREFIX, value = "+91 140", action = RuleAction.REJECT))
        val r = decide("1401234567")
        assertEquals(Verdict.REJECT, r.decision.verdict)
        assertEquals("Blocked: Jio promo series", r.decision.label)
    }

    @Test fun roamingOnlyRule() = runBlocking {
        rules.save(Rule(name = "Roaming", type = RuleType.COUNTRY, value = "+91", action = RuleAction.SILENCE, activeIn = ActiveIn.ROAMING_ONLY))
        assertEquals(Verdict.ALLOW, decide("+919876543210", home).decision.verdict)
        assertEquals(Verdict.SILENCE, decide("+919876543210", roaming).decision.verdict)
    }

    @Test fun quickAllowBeatsSeriesBlock() = runBlocking {
        actions.blockSeries("+9198765")
        assertEquals(Verdict.REJECT, decide("+919876543210").decision.verdict)
        actions.allowNumber("+919876543210")
        val r = decide("+919876543210")
        assertEquals(Verdict.ALLOW, r.decision.verdict)
        assertEquals(DecisionSource.ALLOW_RULE, r.decision.source)
    }

    @Test fun historyFeedsTheSpamScore() = runBlocking {
        val ai = home.copy(engine = EngineSettings(aiEnabled = true))
        val before = decide("+919812345678", ai).decision.score!!.value
        repeat(6) { screener.record(decide("+9198123${40000 + it}", ai)) }
        val after = decide("+919812345678", ai).decision.score!!.value
        assertTrue("score should rise: $before -> $after", after > before)
        assertEquals(6, db.calls().recent(50).size)
    }

    @Test fun decisionIsFastOnDevice() = runBlocking {
        repeat(300) { i ->
            rules.save(Rule(name = "r$i", type = RuleType.PREFIX, value = "+91${7000 + i}", action = RuleAction.REJECT))
        }
        decide("+919876543210") // warm-up: phone metadata and compiled rules
        val times = (1..20).map { decide("+91987654${3200 + it}").elapsedMs }
        val avg = times.average()
        assertTrue("average decision $avg ms, target is under 50 ms", avg < 50)
    }

    @Test fun backupRoundTrip() = runBlocking {
        rules.save(Rule(name = "A", type = RuleType.EXACT, value = "+919876543210", action = RuleAction.ALLOW))
        rules.save(Rule(name = "B", type = RuleType.PREFIX, value = "+91140", action = RuleAction.REJECT))
        val json = rules.exportJson()
        assertEquals(2, rules.importJson(json, replace = true))
        assertEquals(2, db.rules().getAll().size)
        assertEquals(2, rules.importJson(json, replace = false))
        assertEquals(4, db.rules().getAll().size)
    }

    @Test fun spamListBlocksAfterUpdate() = runBlocking {
        assertEquals(Verdict.ALLOW, decide("+919876500000").decision.verdict)
        val r = spamList.update()
        assertTrue(r is SpamListRepository.Result.Updated)
        val d = decide("+919876500000").decision
        assertEquals(Verdict.REJECT, d.verdict)
        assertEquals(DecisionSource.COMMUNITY_LIST, d.source)
        assertEquals(1, db.community().getAll().size)
    }

    @Test fun brokenSpamListKeepsTheOldCopy() = runBlocking {
        spamList.update()
        feed = "<html>oops</html>"
        val r = spamList.update()
        assertTrue(r is SpamListRepository.Result.Failed)
        assertEquals(1, db.community().getAll().size)
        assertEquals(Verdict.REJECT, decide("+919876500000").decision.verdict)
    }

    @Test fun callerNameIsRecordedAndShownInLookup() = runBlocking {
        val r = screener.decide("+919812345678", Verification.UNKNOWN, settingsOverride = home, callerName = "  RAVI KUMAR ")
        screener.record(r)
        val found = lookup.lookup("+91 98123 45678")!!
        assertEquals("RAVI KUMAR", found.networkName)
        assertEquals("+919812345678", found.info.number.e164)
        assertEquals("Mobile", found.info.type)
        assertTrue(found.info.operator != null)
        assertEquals(1, found.stats.numberCalls7d)
    }
}
