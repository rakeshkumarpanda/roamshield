package com.roamshield.engine

/** A rule turned into a fast matcher for one home region. */
class CompiledRule private constructor(
    val rule: Rule,
    private val prefix: String?,
    private val regex: Regex?,
    private val countryCode: Int?,
    private val exact: String?,
    /** Higher means more specific. Used to pick the longest prefix or pattern first. */
    val specificity: Int,
) {
    fun matches(number: NormalizedNumber): Boolean = when (rule.type) {
        RuleType.PREFIX -> prefix != null && number.e164.startsWith(prefix)
        RuleType.PATTERN -> regex != null && regex.matches(number.e164)
        RuleType.COUNTRY -> countryCode != null && number.countryCode == countryCode
        RuleType.EXACT -> exact != null && number.e164 == exact
    }

    companion object {
        /** Returns null when the rule value cannot be read. Such rules never match. */
        fun compile(rule: Rule, homeRegion: String): CompiledRule? = when (rule.type) {
            RuleType.PREFIX -> PhoneNormalizer.normalizePrefix(rule.value, homeRegion)?.let {
                CompiledRule(rule, it, null, null, null, specificity = it.length - 1)
            }
            RuleType.PATTERN -> PhoneNormalizer.normalizePrefix(rule.value, homeRegion, allowWildcards = true)?.let {
                CompiledRule(rule, null, patternToRegex(it), null, null, specificity = it.count { c -> c.isDigit() || c == '#' })
            }
            RuleType.COUNTRY -> PhoneNormalizer.parseCountryCode(rule.value)?.let {
                CompiledRule(rule, null, null, it, null, specificity = it.toString().length)
            }
            RuleType.EXACT -> PhoneNormalizer.normalize(rule.value, homeRegion)?.let {
                CompiledRule(rule, null, null, null, it.e164, specificity = it.e164.length - 1)
            }
        }

        fun patternToRegex(pattern: String): Regex {
            val sb = StringBuilder()
            for (c in pattern) {
                when (c) {
                    '#' -> sb.append("\\d")
                    '*' -> sb.append("\\d*")
                    '+' -> sb.append("\\+")
                    else -> sb.append(c)
                }
            }
            return Regex(sb.toString())
        }
    }
}

/** All rules compiled once for a home region, grouped in decision order. */
class RuleSet(rules: List<Rule>, val homeRegion: String) {
    private val compiled = rules.mapNotNull { CompiledRule.compile(it, homeRegion) }

    private val allow = compiled.filter { it.rule.isAllow }.sortedByDescending { it.specificity }
    private val exactBlock = compiled.filter { !it.rule.isAllow && it.rule.type == RuleType.EXACT }
    private val seriesBlock = compiled
        .filter { !it.rule.isAllow && (it.rule.type == RuleType.PREFIX || it.rule.type == RuleType.PATTERN) }
        .sortedByDescending { it.specificity }
    private val countryBlock = compiled.filter { !it.rule.isAllow && it.rule.type == RuleType.COUNTRY }

    val size: Int get() = compiled.size

    fun allowMatch(n: NormalizedNumber, ctx: CallContext): Rule? = firstActive(allow, n, ctx)
    fun exactBlock(n: NormalizedNumber, ctx: CallContext): Rule? = firstActive(exactBlock, n, ctx)
    fun seriesBlock(n: NormalizedNumber, ctx: CallContext): Rule? = firstActive(seriesBlock, n, ctx)
    fun countryBlock(n: NormalizedNumber, ctx: CallContext): Rule? = firstActive(countryBlock, n, ctx)

    private fun firstActive(list: List<CompiledRule>, n: NormalizedNumber, ctx: CallContext): Rule? =
        list.firstOrNull { it.rule.isActive(ctx) && it.matches(n) }?.rule

    companion object {
        /** Checks a rule value before it is saved. Returns an error message, or null when it is fine. */
        fun validate(type: RuleType, value: String, homeRegion: String): String? {
            if (value.isBlank()) return "Enter a number, prefix or code."
            return when (type) {
                RuleType.PREFIX -> if (PhoneNormalizer.normalizePrefix(value, homeRegion) == null)
                    "A prefix can only hold digits and an optional leading +." else null
                RuleType.PATTERN -> if (PhoneNormalizer.normalizePrefix(value, homeRegion, allowWildcards = true) == null)
                    "Use digits, # for one digit and * for any digits." else null
                RuleType.COUNTRY -> if (PhoneNormalizer.parseCountryCode(value) == null)
                    "Enter a country calling code such as +92." else null
                RuleType.EXACT -> if (PhoneNormalizer.normalize(value, homeRegion) == null)
                    "Enter a full phone number." else null
            }
        }

        /** How the value will be read, shown in the rule editor. */
        fun preview(type: RuleType, value: String, homeRegion: String): String? = when (type) {
            RuleType.PREFIX -> PhoneNormalizer.normalizePrefix(value, homeRegion)?.let { "Numbers starting $it" }
            RuleType.PATTERN -> PhoneNormalizer.normalizePrefix(value, homeRegion, allowWildcards = true)?.let { "Numbers matching $it" }
            RuleType.COUNTRY -> PhoneNormalizer.parseCountryCode(value)?.let { cc ->
                val region = PhoneNormalizer.regionFor(cc)
                "All numbers with code +$cc" + (region?.let { " ($it)" } ?: "")
            }
            RuleType.EXACT -> PhoneNormalizer.normalize(value, homeRegion)?.let { "Only ${it.e164}" }
        }
    }
}
