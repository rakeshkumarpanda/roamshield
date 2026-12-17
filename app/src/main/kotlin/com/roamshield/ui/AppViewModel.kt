package com.roamshield.ui

import android.app.Application
import android.app.role.RoleManager
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.roamshield.RoamShieldApp
import com.roamshield.data.AppSettings
import com.roamshield.data.ScreenedCallEntity
import com.roamshield.engine.PhoneNormalizer
import com.roamshield.engine.Rule
import com.roamshield.engine.Verification
import com.roamshield.data.SpamListRepository
import com.roamshield.data.SpamListWorker
import com.roamshield.screening.CallScreener
import com.roamshield.screening.NetworkInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as RoamShieldApp).container
    private val startOfToday = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    val rules: StateFlow<List<Rule>> =
        container.rules.rules.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val history: StateFlow<List<ScreenedCallEntity>> =
        container.db.calls().observeRecent().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings: StateFlow<AppSettings> =
        container.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())
    val onboardingDone: StateFlow<Boolean?> =
        container.settings.onboardingDone.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val blockedToday: StateFlow<Int> =
        container.db.calls().observeBlockedSince(startOfToday).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)
    val blockedWeek: StateFlow<Int> =
        container.db.calls().observeBlockedSince(startOfToday - 6 * CallScreener.DAY)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _network = MutableStateFlow(container.device.network())
    val network: StateFlow<NetworkInfo> = _network.asStateFlow()

    private val _roleHeld = MutableStateFlow(false)
    val roleHeld: StateFlow<Boolean> = _roleHeld.asStateFlow()

    private val _notificationsAllowed = MutableStateFlow(true)
    val notificationsAllowed: StateFlow<Boolean> = _notificationsAllowed.asStateFlow()

    private val _testResult = MutableStateFlow<CallScreener.Result?>(null)
    val testResult: StateFlow<CallScreener.Result?> = _testResult.asStateFlow()

    val spamListSize: StateFlow<Int> =
        container.db.community().observeCount().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    private val _spamUpdating = MutableStateFlow(false)
    val spamUpdating: StateFlow<Boolean> = _spamUpdating.asStateFlow()

    private val _guard = MutableStateFlow(GuardState.NOT_INSTALLED)
    /** State of the separate RoamShield Guard app. */
    val guard: StateFlow<GuardState> = _guard.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    fun refresh() {
        val app = getApplication<Application>()
        _network.value = container.device.network()
        _roleHeld.value = app.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) == true
        _notificationsAllowed.value = container.notifier.canPost()
        _guard.value = GuardState.of(app)
    }

    fun homeRegion(s: AppSettings = settings.value): String = container.device.homeRegion(s, network.value)
    fun isRoaming(s: AppSettings = settings.value): Boolean = container.device.isRoaming(s, network.value)

    fun finishOnboarding() = viewModelScope.launch { container.settings.setOnboardingDone() }

    fun saveRule(rule: Rule) = viewModelScope.launch {
        container.rules.save(rule)
        say("Rule saved")
    }

    fun deleteRule(rule: Rule) = viewModelScope.launch {
        container.rules.delete(rule)
        say("Rule deleted")
    }

    fun setRuleEnabled(rule: Rule, enabled: Boolean) = viewModelScope.launch {
        container.rules.save(rule.copy(enabled = enabled))
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) = viewModelScope.launch {
        container.settings.update(transform)
    }

    fun blockNumber(e164: String) = viewModelScope.launch {
        container.actions.blockNumber(e164); say("Blocked $e164")
    }

    fun allowNumber(e164: String) = viewModelScope.launch {
        container.actions.allowNumber(e164); say("$e164 will always ring")
    }

    fun blockSeries(prefix: String) = viewModelScope.launch {
        container.actions.blockSeries(prefix); say("Blocked every number starting $prefix")
    }

    fun feedback(call: ScreenedCallEntity, spam: Boolean) = viewModelScope.launch {
        if (call.number.isEmpty()) return@launch
        container.actions.feedback(call.id, call.number, spam)
        say(if (spam) "Marked as spam. Future calls from this series score higher." else "Marked as not spam")
    }

    fun markNumber(e164: String, spam: Boolean) = viewModelScope.launch {
        container.actions.feedback(null, e164, spam)
        say(if (spam) "Marked $e164 as spam" else "Marked $e164 as not spam")
    }

    fun clearHistory() = viewModelScope.launch {
        container.db.calls().clear(); say("History cleared")
    }

    fun testNumber(raw: String, asRoaming: Boolean?) = viewModelScope.launch {
        _testResult.value = container.screener.decide(raw, Verification.UNKNOWN, roamingOverride = asRoaming)
    }

    fun clearTest() {
        _testResult.value = null
    }

    fun updateSpamList() = viewModelScope.launch {
        if (_spamUpdating.value) return@launch
        _spamUpdating.value = true
        val r = container.spamList.update()
        _spamUpdating.value = false
        say(
            when (r) {
                is SpamListRepository.Result.Updated -> "Spam list updated: ${r.entries} entries"
                is SpamListRepository.Result.Failed -> "Could not update the spam list. It will retry when you are online."
            },
        )
        if (r is SpamListRepository.Result.Failed) SpamListWorker.runSoon(getApplication<Application>())
    }

    /** Prefixes offered by "block this series": country code plus 2 to 7 national digits. */
    fun seriesOptions(e164: String): List<String> {
        val n = PhoneNormalizer.normalize(e164, homeRegion()) ?: return emptyList()
        val max = (n.nationalNumber.length - 2).coerceAtMost(7)
        return (2..max).map { PhoneNormalizer.seriesOf(n, it) }.distinct()
    }

    fun exportRules(uri: Uri) = viewModelScope.launch {
        val result = runCatching {
            val json = container.rules.exportJson()
            withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toByteArray()) }
            }
        }
        say(if (result.isSuccess) "Rules exported" else "Export failed: ${result.exceptionOrNull()?.message}")
    }

    fun importRules(uri: Uri, replace: Boolean) = viewModelScope.launch {
        val result = runCatching {
            val text = withContext(Dispatchers.IO) {
                getApplication<Application>().contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            }
            container.rules.importJson(text, replace)
        }
        say(result.fold({ "Imported $it rules" }, { "Import failed: ${it.message}" }))
    }

    private fun say(text: String) {
        _messages.tryEmit(text)
    }
}

enum class GuardState {
    NOT_INSTALLED, OFF, ON;

    companion object {
        const val PACKAGE = "com.roamshield.guard"

        fun of(context: android.content.Context): GuardState {
            val installed = context.packageManager.getLaunchIntentForPackage(PACKAGE) != null
            if (!installed) return NOT_INSTALLED
            val enabled = android.provider.Settings.Secure.getString(
                context.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            return if (enabled.split(':').any { it.startsWith("$PACKAGE/") }) ON else OFF
        }
    }
}
