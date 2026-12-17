package com.roamshield

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import androidx.core.content.ContextCompat
import com.roamshield.data.AppDatabase
import com.roamshield.data.QuickActions
import com.roamshield.data.RulesRepository
import com.roamshield.data.SettingsRepository
import com.roamshield.data.SpamListRepository
import com.roamshield.data.SpamListWorker
import com.roamshield.engine.PhoneNormalizer
import com.roamshield.notify.Notifier
import com.roamshield.screening.CallScreener
import com.roamshield.screening.DeviceState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.roamshield.guard.GuardSwitch
import kotlinx.coroutines.launch

class RoamShieldApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // The lock screen guard can start this process right after a restart, before the first
        // unlock. Rules, history and settings are only readable after that unlock, so wait for it.
        if (getSystemService(UserManager::class.java).isUserUnlocked) {
            startContainer()
        } else {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    unregisterReceiver(this)
                    startContainer()
                }
            }
            ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_USER_UNLOCKED), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    private fun startContainer() {
        if (::container.isInitialized) return
        container = AppContainer(this)
        container.start()
    }
}

/** Hand-made dependency container. Small app, no DI framework. */
class AppContainer(private val context: Context, val db: AppDatabase = AppDatabase.create(context)) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsRepository(context)
    val device = DeviceState(context)
    val rules = RulesRepository(db.rules())
    val spamList = SpamListRepository(db.community(), settings)
    val screener = CallScreener(db, rules, settings, device, spamList)
    val notifier = Notifier(context)
    val actions = QuickActions(rules, db)

    fun start() {
        notifier.createChannels()
        SpamListWorker.schedule(context)
        appScope.launch {
            settings.current().spamList.let { if (it.lastChecked == 0L || it.entries == 0) SpamListWorker.runSoon(context) }
            db.calls().forgetCallerNames()
        }
        appScope.launch {
            // Mirror the lock screen guard switch where the guard can read it before the first unlock.
            settings.settings.map { it.lockGuard }.distinctUntilChanged().collect { GuardSwitch.set(context, it) }
        }
        appScope.launch {
            // Load phone metadata and rules early, so the first call is screened fast.
            val s = settings.current()
            PhoneNormalizer.warmUp(device.homeRegion(s))
            combine(rules.rules, settings.settings) { r, st -> r to device.homeRegion(st) }
                .collect { (r, region) -> rules.onRulesChanged(r, region) }
        }
    }

    /** Runs after the call has been answered: history entry and label notification. */
    fun afterScreening(result: CallScreener.Result) {
        appScope.launch {
            val id = screener.record(result)
            notifier.onScreened(id, result.decision, result.settings)
        }
    }
}
