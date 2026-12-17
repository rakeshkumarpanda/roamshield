package com.roamshield.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhoneNormalizerTest {
    private fun e164(raw: String, region: String = "IN") = PhoneNormalizer.normalize(raw, region)?.e164

    @Test fun indianMobileFormats() {
        assertEquals("+919876543210", e164("9876543210"))
        assertEquals("+919876543210", e164("09876543210"))
        assertEquals("+919876543210", e164("+91 98765 43210"))
        assertEquals("+919876543210", e164("+91-98765-43210"))
        assertEquals("+919876543210", e164("0091 9876543210"))
    }

    @Test fun indianTelemarketingSeries() {
        val n = PhoneNormalizer.normalize("1401234567", "IN")!!
        assertEquals("+911401234567", n.e164)
        assertEquals(91, n.countryCode)
        assertEquals("1401234567", n.nationalNumber)
    }

    @Test fun uaeNumberWhileHomeIsIndia() {
        val n = PhoneNormalizer.normalize("+971 50 123 4567", "IN")!!
        assertEquals("+971501234567", n.e164)
        assertEquals(971, n.countryCode)
        assertTrue(n.isValid)
    }

    @Test fun hiddenNumbersGiveNull() {
        assertNull(PhoneNormalizer.normalize(null, "IN"))
        assertNull(e164(""))
        assertNull(e164("   "))
        assertNull(e164("Unknown"))
    }

    @Test fun garbageFallsBackToDigits() {
        val n = PhoneNormalizer.normalize("+999123", "IN")!!
        assertEquals("+999123", n.e164)
        assertFalse(n.isValid)
    }

    @Test fun prefixValues() {
        assertEquals("+91140", PhoneNormalizer.normalizePrefix("+91 140", "IN"))
        assertEquals("+91140", PhoneNormalizer.normalizePrefix("140", "IN"))
        assertEquals("+91140", PhoneNormalizer.normalizePrefix("0140", "IN"))
        assertEquals("+971", PhoneNormalizer.normalizePrefix("00971", "IN"))
        assertEquals("+911600######", PhoneNormalizer.normalizePrefix("+91 1600 ######", "IN", allowWildcards = true))
        assertNull(PhoneNormalizer.normalizePrefix("+91#", "IN"))
        assertNull(PhoneNormalizer.normalizePrefix("abc", "IN"))
        assertNull(PhoneNormalizer.normalizePrefix("", "IN"))
    }

    @Test fun countryCodes() {
        assertEquals(92, PhoneNormalizer.parseCountryCode("+92"))
        assertEquals(971, PhoneNormalizer.parseCountryCode("00971"))
        assertEquals(1, PhoneNormalizer.parseCountryCode("1"))
        assertNull(PhoneNormalizer.parseCountryCode("+999"))
        assertNull(PhoneNormalizer.parseCountryCode("+12345"))
        assertNull(PhoneNormalizer.parseCountryCode("x"))
    }

    @Test fun seriesKey() {
        val n = PhoneNormalizer.normalize("+919876543210", "IN")!!
        assertEquals("+9198765", PhoneNormalizer.seriesOf(n))
        assertEquals("+91987", PhoneNormalizer.seriesOf(n, 3))
    }
}
