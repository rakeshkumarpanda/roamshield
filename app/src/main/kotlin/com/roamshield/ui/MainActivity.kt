package com.roamshield.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.roamshield.ui.theme.RoamShieldTheme

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()
    private var tab by mutableIntStateOf(TAB_HOME)
    private var pendingImportReplace = false

    private val roleRequest = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { vm.refresh() }
    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refresh() }
    private val exportRequest = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportRules(uri)
    }
    private val importRequest = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importRules(uri, pendingImportReplace)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handle(intent, initial = savedInstanceState == null)
        setContent {
            val settings by vm.settings.collectAsStateWithLifecycle()
            RoamShieldTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                RoamShieldRoot(
                    vm = vm,
                    tab = tab,
                    onTab = { tab = it },
                    actions = RootActions(
                        requestRole = ::requestRole,
                        requestNotifications = ::requestNotifications,
                        exportRules = { exportRequest.launch("roamshield-rules.json") },
                        importRules = { replace ->
                            pendingImportReplace = replace
                            importRequest.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        openAccessibilitySettings = ::openAccessibilitySettings,
                    ),
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent, initial = true)
    }

    /** Opens the tab named in the intent, if any. */
    private fun handle(intent: Intent?, initial: Boolean) {
        if (intent == null || !initial) return
        if (intent.hasExtra(EXTRA_TAB)) {
            tab = intent.getIntExtra(EXTRA_TAB, TAB_HOME).coerceIn(TAB_HOME, TAB_SETTINGS)
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
    }

    private fun requestRole() {
        val rm = getSystemService(RoleManager::class.java) ?: return
        if (rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) && !rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) {
            roleRequest.launch(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
        }
    }

    /** Opens RoamShield's page in Accessibility settings, or the Accessibility list on older phones. */
    private fun openAccessibilitySettings() {
        val me = android.content.ComponentName(this, com.roamshield.guard.LockGuardService::class.java)
        val details = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(Intent.EXTRA_COMPONENT_NAME, me.flattenToString())
        val fallback = Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)
        runCatching { startActivity(details) }.onFailure { runCatching { startActivity(fallback) } }
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val TAB_HOME = 0
        const val TAB_RULES = 1
        const val TAB_HISTORY = 2
        const val TAB_SETTINGS = 3
    }
}

class RootActions(
    val requestRole: () -> Unit,
    val requestNotifications: () -> Unit,
    val exportRules: () -> Unit,
    val importRules: (replace: Boolean) -> Unit,
    val openAccessibilitySettings: () -> Unit,
)
