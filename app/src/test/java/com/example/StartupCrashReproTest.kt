package com.example

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 34, 36], qualifiers = "w412dp-h915dp-xxxhdpi")
class StartupCrashReproTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app launches cleanly without manual firebase init and keeps drawables nodpi`() {
        composeTestRule.waitForIdle()

        val ctx = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(
            "VibeApplication should initialize FirebaseApp automatically",
            FirebaseApp.getApps(ctx).isNotEmpty()
        )

        val bm = BitmapFactory.decodeResource(ctx.resources, R.drawable.ic_vibe_icon_fg)
        assertNotNull("ic_vibe_icon_fg should decode", bm)
        assertTrue(
            "Expected nodpi bitmap <= 1024px on xxxhdpi (was ${bm.width}x${bm.height})",
            bm.width <= 1024 && bm.height <= 1024
        )

        composeTestRule.onNodeWithText("Welcome to VIBE").assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_login_button").assertIsDisplayed()
    }
}
