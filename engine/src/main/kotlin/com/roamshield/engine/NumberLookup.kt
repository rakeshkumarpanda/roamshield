package com.roamshield.engine

import com.google.i18n.phonenumbers.PhoneNumberToCarrierMapper
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.geocoding.PhoneNumberOfflineGeocoder
import java.util.Locale

/** What can be learned about a number offline, from Google's libphonenumber data. */
data class NumberInfo(
    val number: NormalizedNumber,
    val international: String,
    val national: String,
    val country: String,
    val region: String?,
    /** Operator the number block was first issued to. Ported numbers keep this name. */
    val operator: String?,
    val type: String,
    val isValid: Boolean,
    val series: String,
    val notes: List<String>,
)

object NumberLookup {
    private val util by lazy { PhoneNumberUtil.getInstance() }
    private val carriers by lazy { PhoneNumberToCarrierMapper.getInstance() }
    private val geocoder by lazy { PhoneNumberOfflineGeocoder.getInstance() }

    fun lookup(raw: String, homeRegion: String, locale: Locale = Locale.ENGLISH): NumberInfo? {
        val n = PhoneNormalizer.normalize(raw, homeRegion) ?: return null
        val parsed = runCatching { util.parse(n.e164, homeRegion.uppercase()) }.getOrNull()
        val regionCode = parsed?.let { util.getRegionCodeForNumber(it) }
        val country = regionCode?.let { Locale.Builder().setRegion(it).build().getDisplayCountry(locale) }?.ifBlank { null }
            ?: PhoneNormalizer.regionFor(n.countryCode)?.let { Locale.Builder().setRegion(it).build().getDisplayCountry(locale) }
            ?: "Unknown"
        val geo = parsed?.let { geocoder.getDescriptionForNumber(it, locale) }?.takeIf { it.isNotBlank() && it != country }
        val operator = parsed?.let { carriers.getNameForNumber(it, locale) }?.takeIf { it.isNotBlank() }
        val type = parsed?.let { typeLabel(util.getNumberType(it)) } ?: "Unknown"

        val notes = buildList {
            if (n.countryCode == 91 && n.nationalNumber.startsWith("140")) add("140 series is reserved for telemarketing and promotional calls in India.")
            if (n.countryCode == 91 && n.nationalNumber.startsWith("1600")) add("1600 series is used by banks, insurers and other regulated firms for service calls.")
            if (operator != null && n.countryCode == 91) add("Operator is where this number was first issued. It may have moved to another operator since.")
            if (!n.isValid) add("This number does not follow the numbering plan of its country.")
        }

        return NumberInfo(
            number = n,
            international = parsed?.let { util.format(it, PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL) } ?: n.e164,
            national = parsed?.let { util.format(it, PhoneNumberUtil.PhoneNumberFormat.NATIONAL) } ?: n.nationalNumber,
            country = country,
            region = geo,
            operator = operator,
            type = type,
            isValid = n.isValid,
            series = PhoneNormalizer.seriesOf(n),
            notes = notes,
        )
    }

    private fun typeLabel(t: PhoneNumberUtil.PhoneNumberType): String = when (t) {
        PhoneNumberUtil.PhoneNumberType.MOBILE -> "Mobile"
        PhoneNumberUtil.PhoneNumberType.FIXED_LINE -> "Landline"
        PhoneNumberUtil.PhoneNumberType.FIXED_LINE_OR_MOBILE -> "Landline or mobile"
        PhoneNumberUtil.PhoneNumberType.TOLL_FREE -> "Toll free"
        PhoneNumberUtil.PhoneNumberType.PREMIUM_RATE -> "Premium rate"
        PhoneNumberUtil.PhoneNumberType.SHARED_COST -> "Shared cost"
        PhoneNumberUtil.PhoneNumberType.VOIP -> "Internet calling (VoIP)"
        PhoneNumberUtil.PhoneNumberType.PERSONAL_NUMBER -> "Personal number"
        PhoneNumberUtil.PhoneNumberType.PAGER -> "Pager"
        PhoneNumberUtil.PhoneNumberType.UAN -> "Business number (UAN)"
        PhoneNumberUtil.PhoneNumberType.VOICEMAIL -> "Voicemail"
        else -> "Unknown"
    }
}
