package com.example

import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.services.DeviceTelemetryReader
import com.example.services.DeviceTelemetrySnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase9AssistantTest {

    @Test
    fun deviceTelemetryReader_capturesAndFormatsDailyBriefing() {
        val snap = DeviceTelemetryReader.capture(ApplicationProvider.getApplicationContext())
        assertTrue(snap.deviceLabel.isNotBlank())
        assertTrue(snap.androidVersion.startsWith("Android"))

        val fake = DeviceTelemetrySnapshot(
            batteryPct = 84,
            isCharging = true,
            networkLabel = "Wi-Fi",
            freeStorageGb = 42.5,
            totalStorageGb = 128.0,
            deviceLabel = "Pixel 9",
            androidVersion = "Android 15"
        )
        assertTrue(fake.toCompactLine().contains("84% (Charging)"))
        assertTrue(fake.toCompactLine().contains("Wi-Fi"))

        val briefing = DeviceTelemetryReader.formatDailyBriefing(
            telemetry = fake,
            agentName = "Conzyx Coder",
            providerName = "Ironman Neural Core",
            memoryCount = 6,
            cachedRunsCount = 3,
            accessibilityConnected = true
        )
        assertTrue(briefing.contains("Pixel 9"))
        assertTrue(briefing.contains("Conzyx Coder"))
        assertTrue(briefing.contains("Connected"))
        assertTrue(briefing.contains("6 memory note(s), 3 cached autonomous run(s)"))
    }

    @Test
    fun assistantLaunchIntent_detectsAssistVoiceAndQuickTileActions() {
        assertTrue(MainActivity.isAssistantLaunchIntent(Intent(Intent.ACTION_ASSIST)))
        assertTrue(MainActivity.isAssistantLaunchIntent(Intent(Intent.ACTION_VOICE_COMMAND)))
        assertTrue(MainActivity.isAssistantLaunchIntent(Intent(MainActivity.ACTION_QUICK_ASSIST)))
        assertTrue(
            MainActivity.isAssistantLaunchIntent(
                Intent(Intent.ACTION_MAIN).putExtra(MainActivity.EXTRA_START_VOICE, true)
            )
        )
        assertFalse(MainActivity.isAssistantLaunchIntent(Intent(Intent.ACTION_MAIN)))
        assertFalse(MainActivity.isAssistantLaunchIntent(null))
    }
}
