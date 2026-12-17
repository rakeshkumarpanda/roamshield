package com.roamshield.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.roamshield.engine.BlockAction
import com.roamshield.engine.EngineSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** How the app decides whether the phone is roaming. */
enum class RoamingMode { AUTO, ALWAYS_ON, OFF }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** State of the downloaded spam list. */
data class SpamListState(
    val lastChecked: Long = 0,
    val lastUpdated: String = "",
    val entries: Int = 0,
    val lastError: String = "",
)

data class AppSettings(
    val engine: EngineSettings = EngineSettings(),
    val roamingMode: RoamingMode = RoamingMode.AUTO,
    /** Empty means "use the SIM's country". */
    val homeRegionOverride: String = "",
    val notifyBlocked: Boolean = true,
    val notifyWarned: Boolean = true,
    val notifyAllowedUnknown: Boolean = false,
    val historyDays: Int = 90,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    /** Close Quick Settings and the power menu whenever they open on the lock screen. */
    val lockGuard: Boolean = false,
    val spamListUrl: String = DEFAULT_SPAM_LIST_URL,
    val spamList: SpamListState = SpamListState(),
) {
    companion object {
        const val DEFAULT_SPAM_LIST_URL =
            "https://raw.githubusercontent.com/rakeshkumarpanda/roamshield/main/spam-list/v1/list.json"
    }
}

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
        val communityEnabled = booleanPreferencesKey("community_enabled")
        val communityAction = stringPreferencesKey("community_action")
        val themeMode = stringPreferencesKey("theme_mode")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val lockGuard = booleanPreferencesKey("lock_guard")
        val spamListUrl = stringPreferencesKey("spam_list_url")
        val spamChecked = longPreferencesKey("spam_list_checked")
        val spamUpdated = stringPreferencesKey("spam_list_updated")
        val spamEntries = intPreferencesKey("spam_list_entries")
        val spamError = stringPreferencesKey("spam_list_error")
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
            prefs[Keys.communityEnabled] = e.communityEnabled
            prefs[Keys.communityAction] = e.communityAction.name
            prefs[Keys.themeMode] = next.themeMode.name
            prefs[Keys.dynamicColor] = next.dynamicColor
            prefs[Keys.lockGuard] = next.lockGuard
            prefs[Keys.spamListUrl] = next.spamListUrl
            prefs[Keys.spamChecked] = next.spamList.lastChecked
            prefs[Keys.spamUpdated] = next.spamList.lastUpdated
            prefs[Keys.spamEntries] = next.spamList.entries
            prefs[Keys.spamError] = next.spamList.lastError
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
                communityEnabled = this[Keys.communityEnabled] ?: de.communityEnabled,
                communityAction = enumOr(this[Keys.communityAction], de.communityAction),
            ),
            roamingMode = this[Keys.roamingMode]?.let { v -> RoamingMode.entries.firstOrNull { it.name == v } } ?: d.roamingMode,
            homeRegionOverride = this[Keys.homeRegion] ?: d.homeRegionOverride,
            notifyBlocked = this[Keys.notifyBlocked] ?: d.notifyBlocked,
            notifyWarned = this[Keys.notifyWarned] ?: d.notifyWarned,
            notifyAllowedUnknown = this[Keys.notifyAllowed] ?: d.notifyAllowedUnknown,
            themeMode = this[Keys.themeMode]?.let { v -> ThemeMode.entries.firstOrNull { it.name == v } } ?: d.themeMode,
            dynamicColor = this[Keys.dynamicColor] ?: d.dynamicColor,
            lockGuard = this[Keys.lockGuard] ?: d.lockGuard,
            spamListUrl = this[Keys.spamListUrl]?.ifBlank { null } ?: d.spamListUrl,
            spamList = SpamListState(
                lastChecked = this[Keys.spamChecked] ?: 0,
                lastUpdated = this[Keys.spamUpdated] ?: "",
                entries = this[Keys.spamEntries] ?: 0,
                lastError = this[Keys.spamError] ?: "",
            ),
        )
    }

    private fun enumOr(value: String?, default: BlockAction): BlockAction =
        BlockAction.entries.firstOrNull { it.name == value } ?: default
}
