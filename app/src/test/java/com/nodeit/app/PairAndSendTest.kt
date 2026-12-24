package com.nodeit.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import com.nodeit.app.couple.RemoteText
import com.nodeit.app.history.Delivery
import com.nodeit.app.ui.CoupleViewModel
import com.nodeit.app.ui.EditorViewModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w384dp-h832dp-xhdpi", application = TestNodeItApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PairAndSendTest {
    @get:Rule
    val screen = createAndroidComposeRule<MainActivity>()

    private val app get() = screen.activity.application as TestNodeItApp

    @Test
    fun signInPairSendAndDrawBack() {
        tap("Us")
        takeScreenshot("5-sign-in")
        tap("Continue with Google")
        tap("Create a code")
        waitForText("AB12CD34")
        takeScreenshot("6-pairing")

        val codeField = screen.onNode(hasSetTextAction())
        codeField.performTextInput("wrong123")
        tap("Pair")
        waitForText("That code is wrong or has expired. Ask your partner for a new one.")
        codeField.performTextReplacement("goodcode")
        tap("Pair")
        waitForText("You and Asha")
        waitForNoText("That code is wrong or has expired. Ask your partner for a new one.")
        // A text field in a dialog never becomes idle under Robolectric, so this skips the dialogs.
        val couple = ViewModelProvider(screen.activity)[CoupleViewModel::class.java]
        couple.saveName("Ravi")
        screen.waitUntil(10_000) { couple.couple?.myName == "Ravi" && !couple.busy }
        couple.saveDetails("girlfriend", LocalDate.now())
        waitForText("0 days")
        waitForText("is my girlfriend since", substring = true)
        takeScreenshot("7-paired")

        tap("Draw")
        drawLine()
        tap("Send")
        waitForText("On its way to Asha")
        assertEquals(Delivery.WAITING, app.history.list().single().delivery)
        runBlocking { app.sync.run() }
        assertEquals(1, app.service.stored.size)

        val picture = app.service.pictures.values.first()
        app.service.partnerSends("old", picture, ZonedDateTime.now().minusMonths(1).toInstant())
        app.service.partnerSends("from-asha", picture, Instant.now().plusSeconds(60), app.service.replays.values.single())
        runBlocking { app.sync.run() }
        tap("Feed")
        waitForText("New")
        waitForText("Throwbacks")
        waitForText("1 day streak")
        app.service.texts += RemoteText("hello", "partner", Instant.now().plusSeconds(90), "I miss you!")
        runBlocking { app.sync.run() }
        waitForText("I miss you!")
        screen.onNode(hasSetTextAction()).performTextInput("Miss you too, call you tonight?")
        screen.onNodeWithContentDescription("Send message").performClick()
        waitForText("Miss you too, call you tonight?")
        runBlocking { app.sync.run() }
        assertEquals(listOf("I miss you!", "Miss you too, call you tonight?"), app.service.texts.map { it.body })
        takeScreenshot("8-new-note")
        screen.onAllNodesWithContentDescription("Note from", substring = true)[0].performClick()
        waitForText("From Asha")
        assertNotNull(app.history.list().first().replay)
        takeScreenshot("9-received")
        screen.waitUntil(10_000) { app.history.list().first().delivery == Delivery.OPENED }

        tap("Draw back")
        screen.waitUntil(10_000) { screen.onAllNodesWithContentDescription("Drawing page").fetchSemanticsNodes().isNotEmpty() }
        val editor = ViewModelProvider(screen.activity)[EditorViewModel::class.java]
        screen.waitUntil(10_000) { editor.photo != null }
        drawLine()
        takeScreenshot("10-draw-back")
        tap("Send")
        screen.waitUntil(10_000) { app.history.list().size == 4 }

        val notesBefore = app.history.list().size
        tap("Us")
        screen.onNode(hasText("Unpair") and hasClickAction()).performScrollTo()
        takeScreenshot("11-unpair-button")
        tap("Unpair")
        tap("Stay paired")
        assertNotNull(app.service.pairedWith)
        tap("Unpair")
        tap("Yes, unpair")
        waitForText("Pair with your partner")
        assertNull(app.service.pairedWith)
        assertEquals(notesBefore, app.history.list().size)
        tap("Feed")
        screen.onAllNodesWithContentDescription("Note from", substring = true)[0].performClick()
        screen.waitUntil(10_000) { screen.onAllNodesWithText("Earlier partner").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun tap(text: String) {
        val button = hasText(text) and hasClickAction()
        screen.waitUntil(10_000) { screen.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
        screen.onNode(button).performClick()
        screen.waitForIdle()
    }

    private fun waitForText(text: String, substring: Boolean = false) =
        screen.waitUntil(10_000) { screen.onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForNoText(text: String) =
        screen.waitUntil(10_000) { screen.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    private fun drawLine() {
        screen.waitUntil(10_000) { screen.onAllNodesWithContentDescription("Drawing page").fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithContentDescription("Drawing page").performTouchInput {
            down(center - Offset(200f, 100f))
            repeat(20) { moveBy(Offset(20f, 10f)) }
            up()
        }
        screen.waitForIdle()
    }

    private fun takeScreenshot(name: String) {
        screen.waitForIdle()
        val view = screen.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        screen.runOnUiThread { view.draw(Canvas(bitmap)) }
        File("build/screenshots").mkdirs()
        File("build/screenshots/$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
