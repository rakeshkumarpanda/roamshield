package com.roamshield.ui

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun OnboardingScreen(vm: AppViewModel, actions: RootActions) {
    val roleHeld by vm.roleHeld.collectAsStateWithLifecycle()
    val notificationsAllowed by vm.notificationsAllowed.collectAsStateWithLifecycle()

    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Welcome to RoamShield", style = MaterialTheme.typography.headlineMedium)
            Text(
                "RoamShield rejects unwanted calls before your phone rings. You can block a whole number series, " +
                    "a country code or a single number, and use stricter rules while you are roaming.",
            )
            Text(
                "Every decision is made on this phone. RoamShield works with no internet connection and never reads " +
                    "or uploads your contacts or call log. Calls from saved contacts always ring.",
            )

            SectionCard("Step 1. Allow call screening") {
                Text("Android asks you to choose RoamShield as your \"Caller ID and spam\" app. This lets it screen calls from numbers that are not in your contacts.")
                if (roleHeld) {
                    Text("Done", color = MaterialTheme.colorScheme.primary)
                } else {
                    Button(onClick = actions.requestRole, modifier = Modifier.fillMaxWidth()) { Text("Choose RoamShield") }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                SectionCard("Step 2. Allow notifications") {
                    Text("RoamShield shows a short label for each blocked or suspicious call, such as \"Blocked: telemarketing series\". You can turn these off later.")
                    if (notificationsAllowed) {
                        Text("Done", color = MaterialTheme.colorScheme.primary)
                    } else {
                        OutlinedButton(onClick = actions.requestNotifications, modifier = Modifier.fillMaxWidth()) { Text("Allow notifications") }
                    }
                }
            }

            Button(onClick = { vm.finishOnboarding() }, modifier = Modifier.fillMaxWidth()) {
                Text(if (roleHeld) "Start" else "Skip for now")
            }
        }
    }
}
