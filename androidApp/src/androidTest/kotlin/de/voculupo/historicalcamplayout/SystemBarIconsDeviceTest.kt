package de.voculupo.historicalcamplayout

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.view.WindowCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.voculupo.historicalcamplayout.app.App
import de.voculupo.historicalcamplayout.features.planner.state.PlannerViewModel
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale

/**
 * Clock and battery must be readable on every page, whatever theme the system has.
 * Run with: ./gradlew :androidApp:connectedDebugAndroidTest (a phone in English or German).
 * The pictures land in androidApp/build/outputs/connected_android_test_additional_output.
 */
@RunWith(AndroidJUnit4::class)
class SystemBarIconsDeviceTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private lateinit var vm: PlannerViewModel

    private val german = Locale.getDefault().language == "de"

    @Before
    fun setUp() {
        vm = PlannerViewModel(MemoryStorage())
        rule.runOnUiThread {
            vm.finishIntro()
            rule.activity.setContent { App(viewModel = vm) }
        }
        rule.waitForIdle()
    }

    private fun picture(name: String) {
        rule.waitForIdle()
        // The bars change their colour with a short fade.
        Thread.sleep(FADE_MS)
        val dir = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        val screen = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        File(dir, "$name.png").outputStream().use { screen.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun checkIcons(
        name: String,
        darkStatusBar: Boolean,
        darkNavigationBar: Boolean,
    ) {
        picture(name)
        rule.runOnUiThread {
            val window = rule.activity.window
            val bars = WindowCompat.getInsetsController(window, window.decorView)
            assertEquals("$name: status bar", darkStatusBar, bars.isAppearanceLightStatusBars)
            assertEquals("$name: navigation bar", darkNavigationBar, bars.isAppearanceLightNavigationBars)
        }
    }

    private fun walkThrough(dark: Boolean) {
        val theme = if (dark) "dark" else "light"
        rule.runOnUiThread {
            vm.setDarkTheme(dark)
            vm.placePresetAt("round_4", Vec2(6f, 6f))
            vm.setSelection(emptySet())
        }
        checkIcons("$theme-plan", darkStatusBar = true, darkNavigationBar = !dark)

        rule.onNodeWithText(if (german) "Mehr" else "More").performClick()
        checkIcons("$theme-more", darkStatusBar = false, darkNavigationBar = !dark)
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        checkIcons("$theme-plan-again", darkStatusBar = true, darkNavigationBar = !dark)

        // Dialogs have a window of their own, so only the pictures show them.
        rule.onNodeWithText(if (german) "Aufbau" else "Auto setup").performClick()
        picture("$theme-auto-setup")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        rule.waitForIdle()

        rule.runOnUiThread { vm.camps.showOverview() }
        checkIcons("$theme-overview", darkStatusBar = !dark, darkNavigationBar = !dark)
        rule.onNodeWithText(if (german) "Über Lagerplaner" else "About Lagerplaner").performClick()
        picture("$theme-info")
    }

    @Test
    fun darkTheme_barsAreReadableOnEveryPage() = walkThrough(dark = true)

    @Test
    fun lightTheme_barsAreReadableOnEveryPage() = walkThrough(dark = false)

    private companion object {
        const val FADE_MS = 600L
    }
}
