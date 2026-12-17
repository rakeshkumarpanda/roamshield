package com.roamshield.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.roamshield.engine.BlockAction
import com.roamshield.engine.EngineSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** How the app decides whether the phone is roaming. */
enum class RoamingMode { AUTO, ALWAYS_ON, OFF }

data class AppSettings(
    val engine: EngineSettings = EngineSettings(),
    val roamingMode: RoamingMode = RoamingMode.AUTO,
    /** Empty means "use the SIM's country". */
    val homeRegionOverride: String = "",
    val notifyBlocked: Boolean = true,
    val notifyWarned: Boolean = true,
    val notifyAllowedUnknown: Boolean = false,
    val historyDays: Int = 90,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val strictRoaming = booleanPreferencesKey("strict_roaming")
        val strictRoamingAction = stringPreferencesKey("strict_roaming_action")
        val blockHidden = booleanPreferencesKey("block_hidden")
        val aiEnabled = booleanPreferencesKey("ai_enabled")
        val blockThreshold = doublePreferencesKey("block_threshold")
        val warnThreshold = doublePreferencesKey("warn_threshold")
        val aiBlockAction = stringPreferencesKey("ai_block_action")
        val roamingMode = stringPreferencesKey("roaming_mode")
        val homeRegion = stringPreferencesKey("home_region")
        val notifyBlocked = booleanPreferencesKey("notify_blocked")
        val notifyWarned = booleanPreferencesKey("notify_warned")
        val notifyAllowed = booleanPreferencesKey("notify_allowed_unknown")
        val onboardingDone = booleanPreferencesKey("onboarding_done")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { it.toSettings() }

    val onboardingDone: Flow<Boolean> = context.dataStore.data.map { it[Keys.onboardingDone] ?: false }

    suspend fun current(): AppSettings = settings.first()

    suspend fun setOnboardingDone() {
        context.dataStore.edit { it[Keys.onboardingDone] = true }
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val next = transform(prefs.toSettings())
            val e = next.engine
            prefs[Keys.strictRoaming] = e.strictRoaming
            prefs[Keys.strictRoamingAction] = e.strictRoamingAction.name
            prefs[Keys.blockHidden] = e.blockHiddenNumbers
            prefs[Keys.aiEnabled] = e.aiEnabled
            prefs[Keys.blockThreshold] = e.blockThreshold
            prefs[Keys.warnThreshold] = e.warnThreshold
            prefs[Keys.aiBlockAction] = e.aiBlockAction.name
            prefs[Keys.roamingMode] = next.roamingMode.name
            prefs[Keys.homeRegion] = next.homeRegionOverride
            prefs[Keys.notifyBlocked] = next.notifyBlocked
            prefs[Keys.notifyWarned] = next.notifyWarned
            prefs[Keys.notifyAllowed] = next.notifyAllowedUnknown
        }
    }

    private fun Preferences.toSettings(): AppSettings {
        val d = AppSettings()
        val de = d.engine
        return AppSettings(
            engine = EngineSettings(
                strictRoaming = this[Keys.strictRoaming] ?: de.strictRoaming,
                strictRoamingAction = enumOr(this[Keys.strictRoamingAction], de.strictRoamingAction),
                blockHiddenNumbers = this[Keys.blockHidden] ?: de.blockHiddenNumbers,
                aiEnabled = this[Keys.aiEnabled] ?: de.aiEnabled,
                blockThreshold = this[Keys.blockThreshold] ?: de.blockThreshold,
                warnThreshold = this[Keys.warnThreshold] ?: de.warnThreshold,
                aiBlockAction = enumOr(this[Keys.aiBlockAction], de.aiBlockAction),
            ),
            roamingMode = this[Keys.roamingMode]?.let { v -> RoamingMode.entries.firstOrNull { it.name == v } } ?: d.roamingMode,
            homeRegionOverride = this[Keys.homeRegion] ?: d.homeRegionOverride,
            notifyBlocked = this[Keys.notifyBlocked] ?: d.notifyBlocked,
            notifyWarned = this[Keys.notifyWarned] ?: d.notifyWarned,
            notifyAllowedUnknown = this[Keys.notifyAllowed] ?: d.notifyAllowedUnknown,
        )
    }

    private fun enumOr(value: String?, default: BlockAction): BlockAction =
        BlockAction.entries.firstOrNull { it.name == value } ?: default
}
