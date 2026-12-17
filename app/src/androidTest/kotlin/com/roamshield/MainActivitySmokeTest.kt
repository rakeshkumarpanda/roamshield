package com.roamshield

import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.roamshield.ui.MainActivity
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @Test fun opensEveryTabWithoutCrashing() {
        for (tab in 0..4) {
            ActivityScenario.launch<MainActivity>(
                android.content.Intent(androidx.test.core.app.ApplicationProvider.getApplicationContext(), MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, tab),
            ).use { scenario ->
                Thread.sleep(1_500)
                assertEquals(Lifecycle.State.RESUMED, scenario.state)
            }
        }
    }
}
