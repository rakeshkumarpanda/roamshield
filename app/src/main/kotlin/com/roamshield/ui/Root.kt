@file:OptIn(ExperimentalMaterial3Api::class)

package com.roamshield.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Rule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Rule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private data class TabSpec(val title: String, val selected: ImageVector, val unselected: ImageVector)

private val tabs = listOf(
    TabSpec("Home", Icons.Filled.Shield, Icons.Outlined.Shield),
    TabSpec("Lookup", Icons.Filled.PersonSearch, Icons.Outlined.PersonSearch),
    TabSpec("Rules", Icons.Filled.Rule, Icons.Outlined.Rule),
    TabSpec("History", Icons.Filled.History, Icons.Outlined.History),
    TabSpec("Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
)

@Composable
fun RoamShieldRoot(
    vm: AppViewModel,
    tab: Int,
    onTab: (Int) -> Unit,
    lookupRequest: String?,
    onLookupHandled: () -> Unit,
    actions: RootActions,
) {
    val onboardingDone by vm.onboardingDone.collectAsStateWithLifecycle()
    when (onboardingDone) {
        null -> return
        false -> {
            OnboardingScreen(vm, actions)
            return
        }
        true -> Unit
    }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (tab == MainActivity.TAB_HOME) "RoamShield" else tabs[tab].title,
                        fontWeight = if (tab == MainActivity.TAB_HOME) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
                scrollBehavior = scroll,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
            )
        },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, spec ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { onTab(i) },
                        icon = { Icon(if (tab == i) spec.selected else spec.unselected, contentDescription = null) },
                        label = { Text(spec.title) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.surface,
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (tab) {
            MainActivity.TAB_HOME -> HomeScreen(vm, actions, onTab, modifier)
            MainActivity.TAB_LOOKUP -> LookupScreen(vm, lookupRequest, onLookupHandled, modifier)
            MainActivity.TAB_RULES -> RulesScreen(vm, modifier)
            MainActivity.TAB_HISTORY -> HistoryScreen(vm, actions, modifier)
            else -> SettingsScreen(vm, actions, modifier)
        }
    }
}
