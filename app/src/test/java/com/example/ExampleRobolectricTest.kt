package com.example

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CameraAngle
import com.example.data.model.DefaultTeamsAndVenues
import com.example.data.model.DifficultyLevel
import com.example.data.model.GraphicsQuality
import com.example.data.model.MatchFormat
import com.example.data.model.WeatherCondition
import com.example.engine.CricketMatchEngine
import com.example.ui.render3d.Cricket3DViewport
import com.example.ui.theme.ApexCricketTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `app resources and firestore database id are configured`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        val dbId = context.getString(R.string.firestore_database_id)
        assertEquals("Apex Cricket", appName)
        assertTrue("Expected non-blank firestore_database_id", dbId.isNotBlank())
    }

    @Test
    fun `3D stadium viewport renders without crashing`() {
        val teams = DefaultTeamsAndVenues.builtInTeams
        val match = CricketMatchEngine.createNewMatch(
            matchId = "robo_m1",
            format = MatchFormat.T20,
            oversLimit = 20,
            userTeam = teams[0],
            opponentTeam = teams[1],
            venue = DefaultTeamsAndVenues.stadiums[0],
            weather = WeatherCondition.NIGHT_LIGHTS,
            difficulty = DifficultyLevel.PRO,
            cameraAngle = CameraAngle.BROADCAST
        )
        composeTestRule.setContent {
            ApexCricketTheme {
                Cricket3DViewport(
                    matchState = match,
                    quality = GraphicsQuality.ULTRA,
                    targetFps = 60,
                    weatherTick = 1.5f
                )
            }
        }
        composeTestRule.waitForIdle()
    }
}
