package com.roamshield.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The JSON file used to back up and restore rules. */
@Serializable
data class RulesBackup(
    val format: String = FORMAT,
    val version: Int = VERSION,
    val exportedAt: Long,
    val rules: List<Rule>,
) {
    companion object {
        const val FORMAT = "roamshield-rules"
        const val VERSION = 1

        private val json = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun encode(rules: List<Rule>, now: Long): String =
            json.encodeToString(serializer(), RulesBackup(exportedAt = now, rules = rules))

        /** Reads a backup. Throws [IllegalArgumentException] with a readable message when the file is wrong. */
        fun decode(text: String): RulesBackup {
            val backup = try {
                json.decodeFromString(serializer(), text)
            } catch (e: SerializationException) {
                throw IllegalArgumentException("This file is not a RoamShield rules backup.", e)
            } catch (e: IllegalArgumentException) {
                throw IllegalArgumentException("This file is not a RoamShield rules backup.", e)
            }
            require(backup.format == FORMAT) { "This file is not a RoamShield rules backup." }
            require(backup.version <= VERSION) { "This backup was made by a newer version of RoamShield." }
            return backup
        }
    }
}
