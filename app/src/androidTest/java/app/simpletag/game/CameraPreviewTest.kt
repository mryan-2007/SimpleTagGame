package app.simpletag.game

import android.content.Intent
import app.simpletag.game.network.*
import app.simpletag.game.vision.PreviewSession
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.action.ViewActions.scrollTo
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isEnabled
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.simpletag.game.camera.AimSample
import app.simpletag.game.camera.Bounds
import app.simpletag.game.camera.CameraStatus
import app.simpletag.game.camera.FrameSource
import app.simpletag.game.camera.SampleTransform
import app.simpletag.game.hud.CameraDisplay
import org.hamcrest.Matchers.not
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CameraPreviewTest {
    private fun match() {
        val players = listOf(Player("a", "Red Fox"), Player("b", "Blue", true))
        PreviewSession.view = RoomView("", Lobby("A123", "b", players), "a",
            fight = Match(players, 0).view("a", 3000))
    }

    @Test
    fun hostPreviewRecoversCyclesScopeAndReturnsToLobby() {
        lateinit var fake: FakeFrameSource
        CameraPreviewActivity.testSourceFactory = { FakeFrameSource(it).also { source -> fake = source } }
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                awaitHome(it)
                onView(withId(R.id.host_game)).perform(click())
                onView(withId(R.id.nickname)).perform(replaceText("Red Fox"))
                onView(withId(R.id.open_lobby)).perform(scrollTo(), click())
                it.onActivity { activity ->
                    match()
                    activity.launchPreview(Intent(activity, CameraPreviewActivity::class.java))
                }
                onView(withId(R.id.preview_status)).check(matches(isDisplayed()))
                onView(withText(R.string.retry_camera)).perform(click())

                onView(withId(R.id.hud_torch)).check(matches(not(isEnabled())))
                onView(withId(R.id.hud_scope)).check(matches(withContentDescription("Scope 1×"))).perform(click())
                onView(withId(R.id.hud_scope)).check(matches(withContentDescription("Scope 2×"))).perform(click())
                assertEquals(2, fake.zoomBefore)
                onView(withId(R.id.hud_scope)).check(matches(withContentDescription("Scope 3×")))
                assertEquals(3, fake.zoom)
                assertEquals(640, fake.latestSample?.x)
                assertEquals(360, fake.latestSample?.y)
                onView(withId(R.id.hud_fire)).perform(click())
                assertEquals(1, fake.shots)
                onView(withId(R.id.hud_reload)).perform(click())
                onView(withId(R.id.hud_scope)).check(matches(withContentDescription("Scope 3×"))).perform(click())
                onView(withId(R.id.hud_scope)).check(matches(withContentDescription("Scope 1×")))

                onView(withId(R.id.hud_menu)).perform(click())
                onView(withText(R.string.hud_scoreboard)).perform(click())
                onView(withText("Alpha · Red Fox · Alive\nBravo · Blue · Alive")).check(matches(isDisplayed()))
                pressBack()
                onView(withText(R.string.settings)).perform(click())
                onView(withText(R.string.hud_controls)).perform(scrollTo(), click())
                onView(withText(R.string.hud_control_help)).check(matches(isDisplayed()))
                onView(withText(R.string.hud_done)).perform(click())
                pressBack()
                onView(withText(R.string.hud_exit)).perform(click())
                onView(withId(R.id.title)).check(matches(withText(R.string.host_lobby)))
                assertTrue(fake.stopped)

                onView(withId(R.id.back)).perform(scrollTo(), click())
                onView(withId(R.id.back)).perform(scrollTo(), click())
                onView(withId(R.id.join_game)).perform(click())
                onView(withId(R.id.nickname)).perform(replaceText("Blue"))
                onView(withId(R.id.room_code)).perform(replaceText("A2B7"))
                onView(withId(R.id.open_lobby)).perform(scrollTo(), click())
                onView(withId(R.id.start_match)).check(matches(not(isEnabled())))
            }
        } finally {
            CameraPreviewActivity.testSourceFactory = null
            PreviewSession.clear()
        }
    }

    @Test
    fun supportedTorchReflectsBothStates() {
        lateinit var fake: FakeFrameSource
        CameraPreviewActivity.testSourceFactory = {
            FakeFrameSource(it, hasTorch = true, failFirst = false).also { source -> fake = source }
        }
        try {
            match()
            ActivityScenario.launch(CameraPreviewActivity::class.java).use {
                onView(withId(R.id.hud_torch)).check(matches(isEnabled())).perform(click())
                assertTrue(fake.torchOn)
                onView(withId(R.id.hud_torch)).perform(click())
                assertEquals(false, fake.torchOn)
            }
        } finally {
            CameraPreviewActivity.testSourceFactory = null
            PreviewSession.clear()
        }
    }

    private class FakeFrameSource(
        owner: ComponentActivity,
        private val hasTorch: Boolean = false,
        private var failFirst: Boolean = true
    ) : FrameSource {
        @Volatile var shots = 0
        override fun identify(shot: Boolean): String? {
            if (shot) shots++
            return null
        }
        @Volatile var zoom = 1
        @Volatile var zoomBefore = 1
        @Volatile var stopped = false
        @Volatile var torchOn = false
        private var callback: ((CameraStatus) -> Unit)? = null
        private val paint = Paint().apply { color = Color.GREEN }
        override val view = object : View(owner) {
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(Color.DKGRAY)
                canvas.drawCircle(width / 2f, height / 2f, 25f * zoom, paint)
            }
        }
        override val latestSample: AimSample?
            get() {
                if (view.width == 0 || view.height == 0) return null
                val transform = SampleTransform.centeredFill(Bounds(0, 0, view.width, view.height),
                    Bounds(0, 0, 1280, 720), 0, zoom)
                val point = transform.pixel(view.width / 2f, view.height / 2f) ?: return null
                return AimSample(1, point.x.toInt(), point.y.toInt(), intArrayOf(144, 54, 34))
            }

        override fun start(onState: (CameraStatus) -> Unit) {
            callback = onState
            stopped = false
            onState(if (failFirst) CameraStatus.Unavailable else CameraStatus.Ready(hasTorch, torchOn))
            failFirst = false
        }

        override fun stop() {
            stopped = true
            callback = null
        }

        override fun display(zoom: Int, display: CameraDisplay) {
            zoomBefore = this.zoom
            this.zoom = zoom
            view.invalidate()
        }

        override fun torch(enabled: Boolean) {
            if (!hasTorch) return
            torchOn = enabled
            callback?.invoke(CameraStatus.Ready(true, torchOn))
        }
    }
}
