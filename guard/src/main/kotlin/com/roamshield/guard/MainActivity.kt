package com.roamshield.guard

import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    private var serviceOn by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GuardTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    GuardScreen(
                        serviceOn = serviceOn,
                        openAccessibility = ::openAccessibilitySettings,
                        openAppInfo = ::openAppInfo,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        serviceOn = LockGuardService.isServiceOn(this)
    }

    /** Opens this service's page in Accessibility settings, or the Accessibility list. */
    private fun openAccessibilitySettings() {
        val me = ComponentName(this, LockGuardService::class.java)
        val details = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
            .putExtra(Intent.EXTRA_COMPONENT_NAME, me.flattenToString())
        runCatching { startActivity(details) }
            .onFailure { runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
    }

    /** App info, where "Allow restricted settings" lives in the three-dot menu. */
    private fun openAppInfo() {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null)))
    }
}

@Composable
private fun GuardTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme(primary = Color(0xFF4CDADA))
        else -> lightColorScheme(primary = Color(0xFF006A6A))
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

@Composable
private fun GuardScreen(serviceOn: Boolean, openAccessibility: () -> Unit, openAppInfo: () -> Unit) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("RoamShield Guard", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "While your phone is locked, Quick Settings and the power menu close as soon as they open. " +
                "Nobody can turn on airplane mode or switch the phone off without your PIN.",
            style = MaterialTheme.typography.bodyLarge,
        )

        Card(
            colors = CardDefaults.cardColors(
                containerColor = if (serviceOn) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer,
            ),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (serviceOn) "Guard is on" else "Guard is off",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    if (serviceOn) {
                        "Lock the phone and pull down from the top, or hold the power button, to see it work. " +
                            "To turn it off, use the button below and switch RoamShield Guard off."
                    } else {
                        "Tap Turn on, then switch on RoamShield Guard in Accessibility settings."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = openAccessibility, modifier = Modifier.fillMaxWidth()) {
                    Text(if (serviceOn) "Accessibility settings" else "Turn on")
                }
            }
        }

        if (!serviceOn) {
            Text("If Android says the setting is restricted", style = MaterialTheme.typography.titleMedium)
            Text(
                "Open App info, tap the three-dot menu at the top, choose Allow restricted settings, then tap Turn on again.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = openAppInfo) { Text("Open App info") }
        }

        Text("What it can't do", style = MaterialTheme.typography.titleMedium)
        Text(
            "No app can block a forced restart with the hardware buttons or a restart into safe mode. " +
                "The guard keeps working after a normal restart, before the phone is first unlocked. " +
                "It does nothing while the phone is unlocked, reads only System UI on the lock screen, and has no internet access.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
