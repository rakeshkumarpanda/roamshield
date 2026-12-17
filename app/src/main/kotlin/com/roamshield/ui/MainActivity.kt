package com.roamshield.ui

import android.Manifest
import android.app.role.RoleManager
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
        tab = intent?.getIntExtra(EXTRA_TAB, TAB_HOME) ?: TAB_HOME
        setContent {
            RoamShieldTheme {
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
                    ),
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        tab = intent.getIntExtra(EXTRA_TAB, tab)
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
)
