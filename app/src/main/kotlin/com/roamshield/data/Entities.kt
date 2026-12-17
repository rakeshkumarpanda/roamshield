package com.roamshield.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.roamshield.engine.ActiveIn
import com.roamshield.engine.Rule
import com.roamshield.engine.RuleAction
import com.roamshield.engine.RuleType
import com.roamshield.engine.TimeWindow

@Entity(tableName = "rules")
data class RuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String,
    val value: String,
    val action: String,
    val activeIn: String,
    val windowStart: Int?,
    val windowEnd: Int?,
    val enabled: Boolean,
    val createdAt: Long,
) {
    fun toRule(): Rule = Rule(
        id = id,
        name = name,
        type = RuleType.valueOf(type),
        value = value,
        action = RuleAction.valueOf(action),
        activeIn = ActiveIn.valueOf(activeIn),
        timeWindow = if (windowStart != null && windowEnd != null) TimeWindow(windowStart, windowEnd) else null,
        enabled = enabled,
        createdAt = createdAt,
    )

    companion object {
        fun from(rule: Rule): RuleEntity = RuleEntity(
            id = rule.id,
            name = rule.name,
            type = rule.type.name,
            value = rule.value,
            action = rule.action.name,
            activeIn = rule.activeIn.name,
            windowStart = rule.timeWindow?.startMinute,
            windowEnd = rule.timeWindow?.endMinute,
            enabled = rule.enabled,
            createdAt = rule.createdAt,
        )
    }
}

/** A call that RoamShield screened. Only calls from numbers outside the contacts reach the app. */
@Entity(
    tableName = "screened_calls",
    indices = [Index(value = ["number", "time"]), Index(value = ["series", "time"]), Index(value = ["time"])],
)
data class ScreenedCallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** E.164, or empty for a hidden number. */
    val number: String,
    val series: String,
    val time: Long,
    val verdict: String,
    val source: String,
    val reason: String,
    val ruleId: Long?,
    val aiScore: Double?,
    /** AI reasons joined with new lines. */
    val aiReasons: String,
    val roaming: Boolean,
    /** Unused since 0.3. Kept so the version 2 database schema does not change. */
    val callerName: String? = null,
)

/** One entry of the downloaded spam list. */
@Entity(tableName = "community_entries")
data class CommunityEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val value: String,
    val category: String,
    val label: String,
)

@Entity(
    tableName = "feedback",
    indices = [Index(value = ["number"]), Index(value = ["series"])],
)
data class FeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val callId: Long?,
    val number: String,
    val series: String,
    /** SPAM or NOT_SPAM. */
    val label: String,
    val time: Long,
)
