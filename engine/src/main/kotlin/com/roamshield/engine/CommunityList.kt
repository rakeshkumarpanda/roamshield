package com.roamshield.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
enum class SpamCategory { TELEMARKETING, SCAM, LOAN, ROBOCALL, OTHER }

/** One entry of the downloaded spam list. [type] is EXACT or PREFIX. Values are E.164 or a prefix of one. */
@Serializable
data class SpamEntry(
    val type: RuleType,
    val value: String,
    val category: SpamCategory = SpamCategory.OTHER,
    val label: String = "",
)

/** The file the app downloads (spam-list/v1/list.json in the repository). */
@Serializable
data class SpamListFeed(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val updatedAt: String = "",
    val entries: List<SpamEntry> = emptyList(),
) {
    companion object {
        const val FORMAT = "roamshield-spam-list"
        const val VERSION = 1
        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

        fun decode(text: String): SpamListFeed {
            val feed = try {
                json.decodeFromString(serializer(), text)
            } catch (e: SerializationException) {
                throw IllegalArgumentException("The spam list is not in the expected format.", e)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("The spam list is not in the expected format.", e)
            }
            require(feed.format == FORMAT) { "The spam list is not in the expected format." }
            require(feed.version <= VERSION) { "The spam list needs a newer version of RoamShield." }
            return feed
        }

        fun encode(feed: SpamListFeed): String = json.encodeToString(serializer(), feed)
    }
}

/** A match against the spam list. */
data class CommunityMatch(val entry: SpamEntry) {
    val reason: String
        get() = entry.label.ifBlank { "spam list: " + entry.category.name.lowercase().replace('_', ' ') }
}

/**
 * The downloaded spam list held in memory for fast lookups at ring time.
 * Only EXACT and PREFIX entries are used. Other types are ignored.
 */
class CommunityList(entries: List<SpamEntry>) {
    private val exact: Map<String, SpamEntry>
    private val prefixes: List<Pair<String, SpamEntry>>

    init {
        val ex = HashMap<String, SpamEntry>()
        val pre = ArrayList<Pair<String, SpamEntry>>()
        for (e in entries) {
            val v = e.value.trim().replace(Regex("[\\s\\-()]"), "")
            if (!v.startsWith("+") || v.length < 3 || !v.substring(1).all { it.isDigit() }) continue
            when (e.type) {
                RuleType.EXACT -> ex[v] = e
                RuleType.PREFIX -> pre += v to e
                else -> Unit
            }
        }
        exact = ex
        prefixes = pre.sortedByDescending { it.first.length }
    }

    val size: Int get() = exact.size + prefixes.size

    fun match(number: NormalizedNumber): CommunityMatch? {
        exact[number.e164]?.let { return CommunityMatch(it) }
        return prefixes.firstOrNull { number.e164.startsWith(it.first) }?.let { CommunityMatch(it.second) }
    }

    companion object {
        val EMPTY = CommunityList(emptyList())
    }
}
