package com.nodeit.app

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.nodeit.app.couple.Couple
import com.nodeit.app.couple.NoteSync
import com.nodeit.app.couple.RemoteNote
import com.nodeit.app.couple.RemoteText
import com.nodeit.app.drawing.NoteDocument
import com.nodeit.app.drawing.Stroke
import com.nodeit.app.drawing.StrokePoint
import com.nodeit.app.drawing.Tool
import com.nodeit.app.history.Delivery
import com.nodeit.app.history.HistoryStore
import com.nodeit.app.history.SavedText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestNodeItApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NoteSyncTest {
    private val app = ApplicationProvider.getApplicationContext<TestNodeItApp>()
    private val history = app.history
    private val server = app.service
    private val sync = NoteSync(history, server, showOnWidget = { shownOnWidget }, pushToken = { "push-token" }, announce = { announced += it.text ?: it.id }, pageSize = 2)
    private val announced = mutableListOf<String>()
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
    fun videoTravelsWithWhatWasDrawnOnIt() {
        val video = File(app.cacheDir, "clip.mp4").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        history.add(NoteDocument(), null, null, "couple", video = video)
        run()
        val id = history.list().single().id
        assertTrue(server.stored.single().hasVideo)
        server.stored += RemoteNote("n1", "partner", Instant.now(), onWidget = false, opened = false, hasVideo = true)
        server.pictures["n1"] = picture
        server.videos["n1"] = server.videos.getValue(id)
        run()
        val arrived = history.list().single { it.fromPartner }
        assertArrayEquals(byteArrayOf(1, 2, 3), arrived.video!!.readBytes())
        assertTrue(arrived.overlay!!.length() > 0)
    }

    @Test
    fun noteArrivesEvenIfItsReplayIsMissing() {
        server.partnerSends("n1", picture, Instant.ofEpochSecond(1), replay = byteArrayOf(1))
        server.replays.clear()
        run()
        assertNull(history.list().single().replay)
    }

    @Test
    fun textIsSentOnceEvenAfterALostReply() {
        history.addText(SavedText("t1", Instant.now(), fromPartner = false, "hi", sent = false), "couple")
        server.failAfterSend = true
        runFailing()
        assertFalse(history.texts().single().sent)
        server.failAfterSend = false
        run()
        assertEquals(listOf("hi"), server.texts.map { it.body })
        assertTrue(history.texts().single().sent)
    }

    @Test
    fun allMissedTextsArriveOnce() {
        for (i in 1..5) server.texts += RemoteText("t$i", "partner", Instant.ofEpochSecond(i.toLong()), "text $i")
        history.addText(SavedText("mine", Instant.ofEpochSecond(9), fromPartner = false, "mine", sent = false), "couple")
        run()
        run()
        assertEquals(listOf("mine") + (5 downTo 1).map { "text $it" }, history.texts().map { it.body })
        assertEquals(5, history.texts().count { it.fromPartner })
    }

    @Test
    fun notesFromTheOlderAppSurviveTheUpdate() {
        app.deleteDatabase("history.db")
        val old = app.openOrCreateDatabase("history.db", Context.MODE_PRIVATE, null)
        old.execSQL(
            "CREATE TABLE notes (id TEXT PRIMARY KEY, created_at INTEGER NOT NULL, favourite INTEGER NOT NULL, " +
                "couple_id TEXT, from_partner INTEGER NOT NULL, delivery TEXT NOT NULL, deleted INTEGER NOT NULL DEFAULT 0)",
        )
        old.execSQL("INSERT INTO notes VALUES ('n1', 1, 1, 'couple', 1, 'OPENED', 0)")
        old.version = 1
        old.close()
        val updated = HistoryStore(app)
        assertEquals(listOf("n1"), updated.list().map { it.id })
        assertTrue(updated.texts().isEmpty())
    }

    @Test
    fun onlyFreshNewsFromThePartnerIsAnnouncedOnce() {
        val now = Instant.now()
        server.partnerSends("old", picture, now.minusSeconds(200_000))
        server.partnerSends("seen", picture, now.minusSeconds(9))
        server.change("seen") { it.copy(opened = true) }
        server.partnerSends("new", picture, now)
        server.texts += RemoteText("t1", "partner", now.minusSeconds(200_000), "old text")
        server.texts += RemoteText("t2", "me", now, "my text")
        server.texts += RemoteText("t3", "partner", now, "hi")
        run()
        run()
        assertEquals(listOf("new", "hi"), announced)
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
