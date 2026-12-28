package app.simpletag.game

import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.view.WindowInsets
import android.widget.Switch
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.hasErrorText
import androidx.test.espresso.matcher.ViewMatchers.isChecked
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.simpletag.game.nativecheck.NativeBridge
import org.hamcrest.Matchers.not
import org.hamcrest.Matchers.anyOf
import org.hamcrest.Matchers.startsWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityTest {
    @Test
    fun coldLaunchNavigatesValidatesPersistsAndChecksJni() {
        var vibrationBefore = false
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            awaitHome(scenario)
            Log.i("SimpleTagTest", "Cold launch reached home")
            scenario.onActivity {
                assertEquals(Configuration.ORIENTATION_LANDSCAPE, it.resources.configuration.orientation)
                if (Build.VERSION.SDK_INT >= 30) {
                    val insets = it.window.decorView.rootWindowInsets
                    assertFalse(insets.isVisible(WindowInsets.Type.statusBars()))
                    assertFalse(insets.isVisible(WindowInsets.Type.navigationBars()))
                }
                assertEquals(0x4173, NativeBridge.selfCheck(0x1234))
                assertEquals(0x5347, NativeBridge.selfCheck(0))
            }
            onView(withId(R.id.host_game)).check(matches(isDisplayed()))
            onView(withId(R.id.join_game)).check(matches(isDisplayed()))
            onView(withId(R.id.settings)).check(matches(isDisplayed()))

            onView(withId(R.id.host_game)).perform(click())
            onView(withId(R.id.open_lobby)).perform(scrollTo(), click())
            onView(withId(R.id.nickname)).check(matches(hasErrorText("Enter a nickname of 1–20 characters.")))
            onView(withId(R.id.nickname)).perform(replaceText("Red Fox"), closeSoftKeyboard())
            onView(withId(R.id.open_lobby)).perform(scrollTo(), click())
            onView(withId(R.id.title)).check(matches(withText(R.string.host_lobby)))
            onView(withId(R.id.player_name)).check(matches(withText("Red Fox")))
            onView(withId(R.id.network_status)).check(matches(withText(anyOf(
                startsWith("Opening room"), startsWith("Lobby open"), startsWith("Connect to the same"),
                startsWith("Discovery unavailable"), startsWith("Network access denied"), startsWith("Room unreachable")
            ))))
            onView(withId(R.id.start_match)).check(matches(not(isEnabled())))
            pressBack()
            onView(withId(R.id.nickname)).check(matches(withText("Red Fox")))
            pressBack()

            Log.i("SimpleTagTest", "Host flow completed")
            onView(withId(R.id.join_game)).perform(click())
            onView(withId(R.id.nickname)).perform(replaceText("Blue"), closeSoftKeyboard())
            onView(withId(R.id.room_code)).perform(replaceText("A-12"), closeSoftKeyboard())
            onView(withId(R.id.open_lobby)).perform(scrollTo(), click())
            onView(withId(R.id.room_code)).check(matches(hasErrorText("Use four letters or digits, for example A2B7.")))
            onView(withId(R.id.room_code)).perform(replaceText("a2b7"), closeSoftKeyboard())
            onView(withId(R.id.open_lobby)).perform(scrollTo(), click())
            onView(withId(R.id.title)).check(matches(withText(R.string.join_lobby)))
            onView(withId(R.id.entered_code)).check(matches(withText("Entered code: A2B7")))
            pressBack()
            pressBack()

            onView(withId(R.id.settings)).perform(click())
            Log.i("SimpleTagTest", "Join flow completed")
            scenario.onActivity { vibrationBefore = it.findViewById<Switch>(R.id.haptics).isChecked }
            onView(withId(R.id.haptics)).perform(scrollTo(), click())
        }

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            awaitHome(scenario)
            onView(withId(R.id.settings)).perform(click())
            Log.i("SimpleTagTest", "Relaunch reached settings")
            val savedSetting = if (vibrationBefore) not(isChecked()) else isChecked()
            onView(withId(R.id.haptics)).check(matches(savedSetting))
            onView(withId(R.id.haptics)).perform(scrollTo(), click())
            onView(withId(R.id.back)).perform(scrollTo(), click())
            onView(withId(R.id.settings)).check(matches(isDisplayed()))
        }
    }
}

internal fun awaitHome(scenario: ActivityScenario<MainActivity>) {
    val deadline = SystemClock.uptimeMillis() + 5_000
    var ready = false
    while (!ready && SystemClock.uptimeMillis() < deadline) {
        scenario.onActivity { activity ->
            ready = activity.hasWindowFocus() && activity.findViewById<View>(R.id.host_game) != null
        }
        if (!ready) SystemClock.sleep(50)
    }
    assertTrue("The home screen should appear and gain focus after the logo", ready)
}
