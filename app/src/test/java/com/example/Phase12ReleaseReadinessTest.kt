package com.example

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AgentEntity
import com.example.data.ChatMessageEntity
import com.example.data.IronmanDatabase
import com.example.data.MemoryCategory
import com.example.data.MemoryEntity
import com.example.ide.ConzyxBudgetStore
import com.example.security.SecureKeyVault
import com.example.services.DeviceTelemetryReader
import com.example.services.ReleaseDiagnosticsHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Phase12ReleaseReadinessTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivityNavigatesViaSideThreeDotMenuToAgentsAndSetup() {
        composeTestRule.waitForIdle()

        // Core home screen & side 3-dot button render cleanly
        composeTestRule.onNodeWithTag("side_three_dot_menu_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("side_three_dot_menu_button").performClick()
        composeTestRule.waitForIdle()

        // Side menu exposes Agents & Cloud Sync shortcuts
        composeTestRule.onNodeWithTag("menu_tab_agents").assertIsDisplayed()
        composeTestRule.onNodeWithTag("menu_cloud_sync").assertIsDisplayed()

        // Navigate to Agents tab
        composeTestRule.onNodeWithTag("menu_tab_agents").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Multi-Agent Command").assertIsDisplayed()

        // Open side menu again and jump to Cloud Sync / Setup tab
        composeTestRule.onNodeWithTag("side_three_dot_menu_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("menu_cloud_sync").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("AI Providers").assertIsDisplayed()
    }

    @Test
    fun releaseDiagnosticsAndPlayCompliancePass() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val report = ReleaseDiagnosticsHelper.runAudit(context)

        assertTrue("app_name must satisfy Play 30-char limit", report.appNameLengthOk)
        assertTrue("Must not declare broad external storage permissions", report.storagePermissionFree)
        assertTrue("Accessibility service must be declared", report.accessibilityDeclared)
        assertTrue("Quick Settings Tile service must be declared", report.quickTileDeclared)
        assertTrue("Provisioned Firestore DB ID must be present", report.firestoreConfigPresent)
        assertTrue("All release diagnostics should pass", report.allPassed)
        assertTrue("Semantic release version must be 1.0.0", report.versionLabel.startsWith("v1.0.0"))
        assertEquals("Ironman Neural Core", com.example.data.IronmanDefaults.defaultProviders.first().name)
    }

    @Test
    fun intentDispatchRecognizesAssistAndVoiceCommandActions() {
        assertTrue(MainActivity.isAssistantLaunchIntent(Intent(Intent.ACTION_ASSIST)))
        assertTrue(MainActivity.isAssistantLaunchIntent(Intent(Intent.ACTION_VOICE_COMMAND)))
        assertTrue(MainActivity.isAssistantLaunchIntent(Intent(MainActivity.ACTION_QUICK_ASSIST)))
        assertFalse(MainActivity.isAssistantLaunchIntent(Intent(Intent.ACTION_MAIN)))
    }

    @Test
    fun roomDatabaseAndKeyVaultAndBudgetStoreRoundTripCleanly() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IronmanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.chatMessageDao().insert(
                ChatMessageEntity(role = "user", content = "System check", agentName = "Orchestrator")
            )
            db.memoryDao().insert(
                MemoryEntity(
                    title = "Release Signoff",
                    content = "All verification suites green",
                    category = MemoryCategory.PROJECT.name,
                    importance = 5
                )
            )
            db.agentDao().upsert(
                AgentEntity(
                    id = "custom_qa",
                    name = "QA Guardian",
                    role = "Release Tester",
                    description = "Validates Android releases",
                    systemPrompt = "Check every assertion carefully.",
                    iconKey = "verified",
                    isCustom = true
                )
            )

            assertEquals(1, db.chatMessageDao().observeMessages().first().size)
            assertEquals(1, db.memoryDao().observeAll().first().size)
            assertEquals("QA Guardian", db.agentDao().observeAll().first().first().name)
        } finally {
            db.close()
        }

        // SecureKeyVault safe handling when hardware Keystore is absent in JVM
        assertFalse(SecureKeyVault.hasSecret(context, "missing_release_alias"))
        assertEquals("Not set", SecureKeyVault.maskedPreview(context, "missing_release_alias"))
        assertTrue(SecureKeyVault.countStoredSecrets(context) >= 0)

        // PreferencesRepository sync device ID generation
        val prefsRepo = com.example.data.PreferencesRepository(context)
        val deviceId = prefsRepo.getOrCreateSyncDeviceId()
        assertTrue(deviceId.startsWith("android_"))
        assertEquals(deviceId, prefsRepo.getOrCreateSyncDeviceId())

        // Device telemetry and Conzyx budget store checks
        val telemetry = DeviceTelemetryReader.capture(context)
        assertTrue(telemetry.deviceLabel.isNotBlank())
        assertTrue(telemetry.androidVersion.startsWith("Android"))

        val budget = ConzyxBudgetStore(context)
        val snap = budget.load()
        assertTrue(snap.monthlyCapUsd > 0.0)
    }
}
