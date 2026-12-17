package com.roamshield.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RulesBackupTest {
    @Test fun roundTrip() {
        val rules = listOf(
            Rule(1, "Jio promo", RuleType.PREFIX, "+91140", RuleAction.REJECT, ActiveIn.ROAMING_ONLY, TimeWindow(1320, 420), true, 99),
            Rule(2, "Family", RuleType.EXACT, "+919876543210", RuleAction.ALLOW),
        )
        val text = RulesBackup.encode(rules, now = 123)
        val back = RulesBackup.decode(text)
        assertEquals(rules, back.rules)
        assertEquals(123, back.exportedAt)
    }

    @Test fun rejectsOtherFiles() {
        assertFailsWith<IllegalArgumentException> { RulesBackup.decode("{\"hello\":1}") }
        assertFailsWith<IllegalArgumentException> { RulesBackup.decode("not json") }
        assertFailsWith<IllegalArgumentException> {
            RulesBackup.decode("""{"format":"other","version":1,"exportedAt":1,"rules":[]}""")
        }
        assertFailsWith<IllegalArgumentException> {
            RulesBackup.decode("""{"format":"roamshield-rules","version":99,"exportedAt":1,"rules":[]}""")
        }
    }
}
