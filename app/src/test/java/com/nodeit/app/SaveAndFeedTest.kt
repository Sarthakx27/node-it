package com.nodeit.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private const val WAIT_MS = 10_000L

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w384dp-h832dp-xhdpi", application = TestNodeItApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SaveAndFeedTest {
    @get:Rule
    val screen = createAndroidComposeRule<MainActivity>()

    private val history get() = (screen.activity.application as NodeItApp).history

    @Test
    fun savedNoteMovesToFeedAndLeavesAFreshPage() {
        waitForButton("Save").assertIsNotEnabled()
        drawLine()
        takeScreenshot("1-draw")
        button("Save").assertIsEnabled().performClick()
        waitUntil { history.list().size == 1 }
        waitUntil { screen.onAllNodesWithText("Saved to Feed").fetchSemanticsNodes().isNotEmpty() }
        button("Save").assertIsNotEnabled()
        screen.onNodeWithContentDescription("Undo").assertIsNotEnabled()

        val note = history.list().single()
        assertTrue(File(note.picture.parentFile, "note.json").exists())
        val picture = BitmapFactory.decodeFile(note.picture.path)
        assertEquals(1080, picture.width)
        assertEquals(Color.WHITE, picture.getPixel(540, 100))
        assertNotEquals(Color.WHITE, picture.getPixel(540, 540))

        screen.onNode(hasText("Feed") and hasClickAction()).performClick()
        waitForTile()
        takeScreenshot("2-feed")
        button("Calendar").performClick()
        waitForTile()
        takeScreenshot("3-calendar")

        button("Favourites").performClick()
        screen.onNodeWithText("Tap the heart on a note to keep it here.").assertExists()
        button("All").performClick()
        openTile()
        screen.onNodeWithContentDescription("Add to favourites").performClick()
        waitUntil { history.list().single().favourite }
        waitUntil { screen.onAllNodesWithContentDescription("Remove from favourites").fetchSemanticsNodes().isNotEmpty() }
        takeScreenshot("4-note")

        screen.onNodeWithContentDescription("Delete note").performClick()
        screen.onNodeWithText("Keep").performClick()
        assertEquals(1, history.list().size)
        screen.onNodeWithContentDescription("Delete note").performClick()
        screen.onNodeWithText("Delete").performClick()
        waitUntil { history.list().isEmpty() }
        waitUntil { screen.onAllNodesWithText("Your notes will show up here.").fetchSemanticsNodes().isNotEmpty() }
        // Robolectric's decodeFile leaves pictures open, which stops Windows from deleting them, so check the drawing data.
        assertFalse(File(note.picture.parentFile, "note.json").exists())
    }

    @Test
    fun switchingTabsKeepsTheUnfinishedDrawing() {
        waitForButton("Save")
        drawLine()
        screen.onNode(hasText("Feed") and hasClickAction()).performClick()
        screen.onNodeWithText("Draw").performClick()
        button("Save").assertIsEnabled()
        screen.onNodeWithContentDescription("Undo").assertIsEnabled()
    }

    private fun drawLine() {
        screen.onNodeWithContentDescription("Drawing page").performTouchInput {
            down(center - Offset(200f, 0f))
            repeat(20) { moveBy(Offset(20f, 0f)) }
            up()
        }
        screen.waitForIdle()
    }

    private fun button(text: String) = screen.onNode(hasText(text) and hasClickAction())

    private fun waitForButton(text: String): SemanticsNodeInteraction {
        waitUntil { screen.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        waitUntil { screen.onAllNodesWithContentDescription("Drawing page").fetchSemanticsNodes().isNotEmpty() }
        return button(text)
    }

    private fun tiles() = screen.onAllNodesWithContentDescription("Note from", substring = true)

    private fun waitForTile() = waitUntil { tiles().fetchSemanticsNodes().isNotEmpty() }

    private fun openTile() {
        waitForTile()
        tiles()[0].performClick()
        waitUntil { screen.onAllNodesWithContentDescription("Close").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun waitUntil(condition: () -> Boolean) = screen.waitUntil(WAIT_MS, condition)

    private fun takeScreenshot(name: String) {
        screen.waitForIdle()
        val view = screen.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        screen.runOnUiThread { view.draw(Canvas(bitmap)) }
        val folder = File("build/screenshots").apply { mkdirs() }
        assertTrue(File(folder, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) })
    }
}
