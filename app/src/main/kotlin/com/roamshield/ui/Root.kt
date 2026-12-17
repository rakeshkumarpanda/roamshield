@file:OptIn(ExperimentalMaterial3Api::class)

package com.roamshield.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private data class TabSpec(val title: String, val icon: ImageVector)

private val tabs = listOf(
    TabSpec("Home", Icons.Filled.Home),
    TabSpec("Rules", Icons.AutoMirrored.Filled.List),
    TabSpec("History", Icons.Filled.Call),
    TabSpec("Settings", Icons.Filled.Settings),
)

@Composable
fun RoamShieldRoot(vm: AppViewModel, tab: Int, onTab: (Int) -> Unit, actions: RootActions) {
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

    Scaffold(
        topBar = { TopAppBar(title = { Text(if (tab == MainActivity.TAB_HOME) "RoamShield" else tabs[tab].title) }) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, spec ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { onTab(i) },
                        icon = { Icon(spec.icon, contentDescription = null) },
                        label = { Text(spec.title) },
                    )
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (tab) {
            MainActivity.TAB_HOME -> HomeScreen(vm, actions, onOpenRules = { onTab(MainActivity.TAB_RULES) }, modifier = modifier)
            MainActivity.TAB_RULES -> RulesScreen(vm, modifier)
            MainActivity.TAB_HISTORY -> HistoryScreen(vm, modifier)
            else -> SettingsScreen(vm, actions, modifier)
        }
    }
}
