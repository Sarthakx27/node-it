package com.nodeit.app

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.nodeit.app.couple.Couple
import com.nodeit.app.couple.NoteSync
import com.nodeit.app.drawing.NoteDocument
import com.nodeit.app.drawing.Stroke
import com.nodeit.app.drawing.StrokePoint
import com.nodeit.app.drawing.Tool
import com.nodeit.app.history.Delivery
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestNodeItApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteSyncTest {
    private val app = ApplicationProvider.getApplicationContext<TestNodeItApp>()
    private val history = app.history
    private val server = app.service
    private val sync = NoteSync(history, server, showOnWidget = { shownOnWidget }, pushToken = { "push-token" }, pageSize = 2)
    private var shownOnWidget: String? = null
    private val picture = ByteArrayOutputStream().also {
        Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.WEBP, 90, it)
    }.toByteArray()

    @Before
    fun pair() {
        server.signedIn = true
        server.pairedWith = Couple("couple", "Asha")
    }

    @Test
    fun onlyNotesMadeForThisCoupleAreSent() {
        history.add(NoteDocument(), null, null, coupleId = null)
        history.add(NoteDocument(), null, null, coupleId = "earlier couple")
        history.add(NoteDocument(), null, null, coupleId = "couple")
        run()
        assertEquals(1, server.stored.size)
        assertEquals(setOf(Delivery.LOCAL, Delivery.WAITING, Delivery.SENT), history.list().map { it.delivery }.toSet())
    }

    @Test
    fun repeatedSendAfterALostReplyKeepsOneNote() {
        history.add(NoteDocument(), null, null, "couple")
        server.failAfterSend = true
        runFailing()
        assertEquals(Delivery.WAITING, history.list().single().delivery)
        server.failAfterSend = false
        run()
        assertEquals(1, server.stored.size)
        assertEquals(Delivery.SENT, history.list().single().delivery)
    }

    @Test
    fun senderSeesWhenTheNoteArrivesAndIsOpened() {
        history.add(NoteDocument(), null, null, "couple")
        run()
        val id = history.list().single().id
        server.change(id) { it.copy(onWidget = true) }
        run()
        assertEquals(Delivery.ON_WIDGET, history.list().single().delivery)
        server.change(id) { it.copy(opened = true) }
        run()
        assertEquals(Delivery.OPENED, history.list().single().delivery)
    }

    @Test
    fun openingANoteTellsTheSender() {
        server.partnerSends("n1", picture, Instant.ofEpochSecond(1))
        run()
        assertTrue(history.list().single().isNew)
        history.setDelivery("n1", Delivery.OPENED)
        run()
        assertTrue(server.stored.single().opened)
    }

    @Test
    fun interruptedDownloadLeavesNoGaps() {
        for (i in 1..7) server.partnerSends("n$i", picture, Instant.ofEpochSecond(i.toLong()))
        server.failingDownload = "n4"
        runFailing()
        assertEquals(listOf("n3", "n2", "n1"), history.list().map { it.id })
        server.failingDownload = null
        run()
        assertEquals((7 downTo 1).map { "n$it" }, history.list().map { it.id })
        assertEquals(7, server.downloads.size)
    }

    @Test
    fun onlyTheNoteOnTheHomeScreenIsReported() {
        server.partnerSends("n1", picture, Instant.ofEpochSecond(1))
        server.partnerSends("n2", picture, Instant.ofEpochSecond(2))
        run()
        assertTrue(server.stored.none { it.onWidget })
        shownOnWidget = "n2"
        run()
        assertEquals(listOf("n2"), server.stored.filter { it.onWidget }.map { it.id })
    }

    @Test
    fun phoneIsRegisteredForPushOnce() {
        run()
        run()
        assertEquals(listOf("push-token"), server.registered)
    }

    @Test
    fun replayIsOnlySentWhenTheSenderWantsIt() {
        val drawn = NoteDocument().add(Stroke(Tool.PENCIL, 0, 10f, 1f, listOf(StrokePoint(1f, 1f, 1f))))
        history.add(drawn, null, null, "couple", withReplay = false)
        history.add(drawn, null, null, "couple", withReplay = true)
        run()
        assertEquals(1, server.replays.size)
        assertEquals(server.replays.keys, server.stored.filter { it.hasReplay }.map { it.id }.toSet())
    }

    @Test
    fun noteArrivesEvenIfItsReplayIsMissing() {
        server.partnerSends("n1", picture, Instant.ofEpochSecond(1), replay = byteArrayOf(1))
        server.replays.clear()
        run()
        assertNull(history.list().single().replay)
    }

    @Test
    fun deletedNoteDoesNotComeBack() {
        server.partnerSends("n1", picture, Instant.ofEpochSecond(1))
        run()
        history.delete("n1")
        run()
        assertTrue(history.list().isEmpty())
        assertEquals(1, server.downloads.size)
    }

    private fun run() = runBlocking { sync.run() }

    private fun runFailing() {
        try {
            run()
        } catch (_: IOException) {
            return
        }
        throw AssertionError("The sync should have failed")
    }
}
