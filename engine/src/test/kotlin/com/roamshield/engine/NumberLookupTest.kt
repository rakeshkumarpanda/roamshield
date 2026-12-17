package com.roamshield.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NumberLookupTest {
    @Test fun indianMobile() {
        val info = NumberLookup.lookup("09876543210", "IN")!!
        assertEquals("+919876543210", info.number.e164)
        assertEquals("India", info.country)
        assertEquals("Mobile", info.type)
        assertNotNull(info.operator)
        assertEquals("+91 98765 43210", info.international)
        assertTrue(info.notes.any { it.contains("first issued") })
    }

    @Test fun landlineHasCity() {
        val info = NumberLookup.lookup("+91 22 4000 1234", "IN")!!
        assertEquals("Landline", info.type)
        assertEquals("Mumbai", info.region)
    }

    @Test fun uaeMobileFromIndia() {
        val info = NumberLookup.lookup("+971 50 123 4567", "IN")!!
        assertEquals("United Arab Emirates", info.country)
        assertEquals("Etisalat", info.operator)
        assertNull(info.region)
    }

    @Test fun telemarketingNote() {
        val info = NumberLookup.lookup("1401234567", "IN")!!
        assertTrue(info.notes.first().contains("140"))
    }

    @Test fun nothingForEmptyInput() {
        assertNull(NumberLookup.lookup("", "IN"))
    }
}
