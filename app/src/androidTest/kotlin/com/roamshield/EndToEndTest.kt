package com.roamshield

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.roamshield.data.RoamingMode
import com.roamshield.engine.Rule
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real incoming calls on the emulator. CI runs it in three steps (see .github/workflows/android.yml):
 *  1. `seed` writes rules into the installed app,
 *  2. the host places calls with `adb emu gsm call`,
 *  3. `verify` checks what the screening service recorded.
 * Skipped unless the runner passes `-e e2e true`.
 */
@RunWith(AndroidJUnit4::class)
class EndToEndTest {
    private val container get() = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RoamShieldApp).container

    @Before fun onlyWhenAsked() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("e2e") == "true")
    }

    @Test fun seed() = runBlocking {
        container.db.clearAllTables()
        container.settings.setOnboardingDone()
        container.settings.update { it.copy(homeRegionOverride = "IN", roamingMode = RoamingMode.OFF, lockGuard = true) }
        container.rules.save(Rule(name = "Telemarketing 140 series", type = RuleType.PREFIX, value = "140", action = RuleAction.REJECT))
        container.rules.save(Rule(name = "Loan caller", type = RuleType.EXACT, value = "+917011122233", action = RuleAction.SILENCE))
        assertEquals(2, container.db.rules().getAll().size)
    }

    @Test fun verify() = runBlocking {
        val calls = container.db.calls().recent(20).associateBy { it.number }
        println("Screened calls: ${calls.values.joinToString { "${it.number} ${it.verdict} ${it.reason}" }}")
        val promo = calls["+911401234567"]
        assertTrue("140 call was not screened. Saw: ${calls.keys}", promo != null)
        assertEquals("REJECT", promo!!.verdict)
        assertEquals("Telemarketing 140 series", promo.reason)

        val loan = calls["+917011122233"]
        assertTrue("loan call was not screened. Saw: ${calls.keys}", loan != null)
        assertEquals("SILENCE", loan!!.verdict)

        val friend = calls["+919876543210"]
        assertTrue("ordinary call was not screened. Saw: ${calls.keys}", friend != null)
        assertEquals("ALLOW", friend!!.verdict)
    }
}
