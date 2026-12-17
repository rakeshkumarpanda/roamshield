package com.roamshield.engine

import kotlinx.serialization.Serializable

/** How a rule's value is compared with the caller's number. */
@Serializable
enum class RuleType {
    /** Number starts with the value, for example +91140 (a whole series). */
    PREFIX,

    /** Number's country calling code equals the value, for example +92. */
    COUNTRY,

    /** Full number equals the value. */
    EXACT,

    /** Simple wildcard. `#` is exactly one digit, `*` is any number of digits. */
    PATTERN,
}

/** What happens when a rule matches. */
@Serializable
enum class RuleAction {
    /** Reject the call before it rings. */
    REJECT,

    /** Let the call through without ringing. It still shows as a missed call. */
    SILENCE,

    /** Always let the call ring. Allow rules win over every block rule. */
    ALLOW,
}

/** When a rule is in force, based on the phone's roaming state. */
@Serializable
enum class ActiveIn { ALWAYS, ROAMING_ONLY, HOME_ONLY }

/**
 * A daily time window in minutes after midnight, local time.
 * A window may cross midnight, for example 22:00 to 07:00.
 * When start equals end the window covers the whole day.
 */
@Serializable
data class TimeWindow(val startMinute: Int, val endMinute: Int) {
    init {
        require(startMinute in 0 until MINUTES_PER_DAY) { "startMinute out of range: $startMinute" }
        require(endMinute in 0 until MINUTES_PER_DAY) { "endMinute out of range: $endMinute" }
    }

    fun contains(minuteOfDay: Int): Boolean = when {
        startMinute == endMinute -> true
        startMinute < endMinute -> minuteOfDay in startMinute until endMinute
        else -> minuteOfDay >= startMinute || minuteOfDay < endMinute
    }

    fun label(): String = "${hhmm(startMinute)} to ${hhmm(endMinute)}"

    companion object {
        const val MINUTES_PER_DAY = 24 * 60

        fun hhmm(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)

        /** Parses "HH:mm". Returns null when the text is not a valid time. */
        fun parseMinute(text: String): Int? {
            val parts = text.trim().split(":")
            if (parts.size != 2) return null
            val h = parts[0].toIntOrNull() ?: return null
            val m = parts[1].toIntOrNull() ?: return null
            if (h !in 0..23 || m !in 0..59) return null
            return h * 60 + m
        }
    }
}

@Serializable
data class Rule(
    val id: Long = 0,
    val name: String,
    val type: RuleType,
    val value: String,
    val action: RuleAction,
    val activeIn: ActiveIn = ActiveIn.ALWAYS,
    val timeWindow: TimeWindow? = null,
    val enabled: Boolean = true,
    val createdAt: Long = 0,
) {
    val isAllow: Boolean get() = action == RuleAction.ALLOW

    /** True when the rule is enabled and in force for this roaming state and time. */
    fun isActive(ctx: CallContext): Boolean {
        if (!enabled) return false
        val stateOk = when (activeIn) {
            ActiveIn.ALWAYS -> true
            ActiveIn.ROAMING_ONLY -> ctx.isRoaming
            ActiveIn.HOME_ONLY -> !ctx.isRoaming
        }
        if (!stateOk) return false
        return timeWindow?.contains(ctx.minuteOfDay) ?: true
    }
}
