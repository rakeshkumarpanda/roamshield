package com.roamshield.engine

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil

/** A caller number in E.164 form with its parts. */
data class NormalizedNumber(
    /** For example "+911401234567". */
    val e164: String,
    /** Country calling code, for example 91. Zero when it could not be read. */
    val countryCode: Int,
    /** Digits after the country code. */
    val nationalNumber: String,
    /** True when libphonenumber accepts the number as a real number for its country. */
    val isValid: Boolean = true,
)

/**
 * Turns raw numbers and rule values into E.164 so that every comparison uses one format.
 * Uses Google's libphonenumber and needs no network.
 */
object PhoneNormalizer {
    private val util: PhoneNumberUtil by lazy { PhoneNumberUtil.getInstance() }

    private val separators = Regex("[\\s\\-().]")

    /** Loads phone metadata ahead of the first call so screening stays fast. */
    fun warmUp(region: String) {
        normalize("+911234567890", region)
        normalize("1234567890", region)
    }

    fun countryCodeFor(region: String): Int = util.getCountryCodeForRegion(region.uppercase())

    /** Normalises a caller number. Returns null when it holds no digits (hidden or private number). */
    fun normalize(raw: String?, homeRegion: String): NormalizedNumber? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace(separators, "")
        if (cleaned.none { it.isDigit() }) return null
        return try {
            val parsed = util.parse(cleaned, homeRegion.uppercase())
            val national = util.getNationalSignificantNumber(parsed)
            if (national.isEmpty()) return fallback(cleaned, homeRegion)
            NormalizedNumber(
                e164 = "+${parsed.countryCode}$national",
                countryCode = parsed.countryCode,
                nationalNumber = national,
                isValid = util.isValidNumber(parsed),
            )
        } catch (_: NumberParseException) {
            fallback(cleaned, homeRegion)
        }
    }

    private fun fallback(cleaned: String, homeRegion: String): NormalizedNumber? {
        val digits = cleaned.filter { it.isDigit() }
        if (digits.isEmpty()) return null
        return if (cleaned.startsWith("+")) {
            NormalizedNumber("+$digits", 0, digits, isValid = false)
        } else {
            val cc = countryCodeFor(homeRegion)
            val national = digits.trimStart('0').ifEmpty { digits }
            NormalizedNumber("+$cc$national", cc, national, isValid = false)
        }
    }

    /**
     * Normalises a prefix or pattern written by the user.
     * "+91 140" stays international. "00971" becomes "+971". "140" or "0140" is read as a
     * national prefix in the home region, so in India it becomes "+91140".
     * Wildcards `#` and `*` are kept when [allowWildcards] is true.
     */
    fun normalizePrefix(value: String, homeRegion: String, allowWildcards: Boolean = false): String? {
        val cleaned = value.trim().replace(separators, "")
        if (cleaned.isEmpty()) return null
        val allowed: (Char) -> Boolean = { it.isDigit() || (allowWildcards && (it == '#' || it == '*')) }
        return when {
            cleaned.startsWith("+") -> {
                val body = cleaned.substring(1)
                if (body.isEmpty() || !body.all(allowed)) null else "+$body"
            }
            cleaned.startsWith("00") -> {
                val body = cleaned.substring(2)
                if (body.isEmpty() || !body.all(allowed)) null else "+$body"
            }
            else -> {
                if (!cleaned.all(allowed)) return null
                val cc = countryCodeFor(homeRegion)
                if (cc == 0) return null
                val national = cleaned.trimStart('0')
                "+$cc$national"
            }
        }
    }

    /** Reads a country code such as "+92", "92" or "0092". Returns null when it is not a code. */
    fun parseCountryCode(value: String): Int? {
        val digits = value.trim().removePrefix("+").removePrefix("00").replace(separators, "")
        if (digits.isEmpty() || digits.length > 3 || !digits.all { it.isDigit() }) return null
        val code = digits.toInt()
        return if (util.getRegionCodeForCountryCode(code) == "ZZ") null else code
    }

    /** ISO region for a country code, for example 971 gives "AE". */
    fun regionFor(countryCode: Int): String? =
        util.getRegionCodeForCountryCode(countryCode).takeIf { it != "ZZ" }

    /**
     * The series of a number, used for counting calls from the same block of numbers.
     * It is the country code plus the first [nationalDigits] digits, for example "+9114012".
     */
    fun seriesOf(number: NormalizedNumber, nationalDigits: Int = DEFAULT_SERIES_DIGITS): String {
        val cc = if (number.countryCode > 0) number.countryCode.toString() else ""
        val keep = nationalDigits.coerceAtMost((number.nationalNumber.length - 2).coerceAtLeast(1))
        return "+$cc${number.nationalNumber.take(keep)}"
    }

    const val DEFAULT_SERIES_DIGITS = 5
}
