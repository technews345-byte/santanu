package com.priceraahi.app

import android.Manifest
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.priceraahi.app.overlay.FloatingAssistantService
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppSmokeTest {
    private val notifications: TestRule =
        if (Build.VERSION.SDK_INT >= 33) GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS) else TestRule { base, _ -> base }
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(notifications).around(compose)

    @Test fun dashboardLaunches() {
        compose.onNodeWithText("Shop Smart. Track Prices. Save More.").assertIsDisplayed()
        // The dashboard is a lazy list: items below the fold exist only once scrolled to.
        val list = compose.onNode(hasScrollAction())
        list.performScrollToNode(hasText("Add product link"))
        compose.onNodeWithText("Add product link").assertIsDisplayed()
        list.performScrollToNode(hasText("FLOATING ASSISTANT"))
        compose.onNodeWithText("FLOATING ASSISTANT").assertIsDisplayed()
        compose.onNodeWithText("Home").assertIsDisplayed()
        compose.onNodeWithText("Profile").assertIsDisplayed()
    }

    @Test fun floatingBubbleAppearsAfterOverlayPermission() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val ctx = instr.targetContext
        instr.uiAutomation.executeShellCommand("appops set ${ctx.packageName} SYSTEM_ALERT_WINDOW allow").close()
        val deadline0 = System.currentTimeMillis() + 5000
        while (!Settings.canDrawOverlays(ctx) && System.currentTimeMillis() < deadline0) Thread.sleep(200)
        assertTrue("overlay permission not granted", Settings.canDrawOverlays(ctx))
        FloatingAssistantService.start(ctx)
        val deadline = System.currentTimeMillis() + 8000
        while (!FloatingAssistantService.bubbleAttached && System.currentTimeMillis() < deadline) Thread.sleep(200)
        assertTrue("bubble was not added to the screen", FloatingAssistantService.bubbleAttached)
        // Position persistence: a saved drag position is what the next bubble starts from.
        val settings = ctx.container.settings
        settings.saveBubblePosition(40, 333)
        assertTrue(settings.bubblePosition(defaultY = 0) == (40 to 333))
        FloatingAssistantService.stop(ctx)
        val stopBy = System.currentTimeMillis() + 5000
        while (FloatingAssistantService.bubbleAttached && System.currentTimeMillis() < stopBy) Thread.sleep(200)
        assertTrue("bubble not removed after stop", !FloatingAssistantService.bubbleAttached)
    }
}
