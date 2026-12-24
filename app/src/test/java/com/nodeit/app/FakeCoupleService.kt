package com.nodeit.app

import android.app.Activity
import com.nodeit.app.couple.Couple
import com.nodeit.app.couple.CoupleService
import com.nodeit.app.couple.NoteVideo
import com.nodeit.app.couple.PairingException
import com.nodeit.app.couple.PairingProblem
import com.nodeit.app.couple.RemoteNote
import com.nodeit.app.couple.RemoteText
import com.nodeit.app.history.SavedNote
import com.nodeit.app.update.Updates
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

class FakeCoupleService : CoupleService {
    var signedIn = false
    var pairedWith: Couple? = null
    var failingDownload: String? = null
    var failAfterSend = false
    val stored = mutableListOf<RemoteNote>()
    val pictures = mutableMapOf<String, ByteArray>()
    val replays = mutableMapOf<String, ByteArray>()
    val downloads = mutableListOf<String>()

    fun partnerSends(id: String, picture: ByteArray, createdAt: Instant, replay: ByteArray? = null) {
        stored += RemoteNote(id, "partner", createdAt, onWidget = false, opened = false, hasReplay = replay != null)
        replay?.let { replays[id] = it }
        pictures[id] = picture
    }

    fun change(id: String, change: (RemoteNote) -> RemoteNote) = stored.replaceAll { if (it.id == id) change(it) else it }

    override suspend fun userId() = if (signedIn) "me" else null
    override suspend fun signIn(activity: Activity): Boolean {
        signedIn = true
        return true
    }
    override suspend fun signOut() {
        signedIn = false
    }
    override suspend fun couple() = pairedWith
    override suspend fun createInvite() = "AB12CD34"
    override suspend fun join(code: String) {
        if (code != "GOODCODE") throw PairingException(PairingProblem.INVALID_CODE)
        pairedWith = Couple("couple", "Asha")
    }
    override suspend fun unpair() {
        pairedWith = null
    }
    override suspend fun setName(name: String) {
        pairedWith = pairedWith?.copy(myName = name)
    }
    override suspend fun setPartnerLabel(label: String?) {
        pairedWith = pairedWith?.copy(partnerLabel = label)
    }
    override suspend fun setSince(since: LocalDate?) {
        pairedWith = pairedWith?.copy(since = since)
    }
    override suspend fun setAvatar(picture: ByteArray) = Unit
    override suspend fun avatar(path: String): ByteArray = throw IOException("No picture")
    override suspend fun notes(coupleId: String, offset: Int, count: Int) =
        stored.sortedByDescending { it.createdAt }.drop(offset).take(count)

    val videos = mutableMapOf<String, NoteVideo>()
    override suspend fun downloadVideo(noteId: String, coupleId: String) = videos[noteId]
    override suspend fun send(note: SavedNote, coupleId: String) {
        val noteId = note.id
        if (stored.none { it.id == noteId }) {
            pictures[noteId] = note.picture.readBytes()
            note.replay?.let { replays[noteId] = it.readBytes() }
            note.video?.let { videos[noteId] = NoteVideo(it.readBytes(), note.overlay!!.readBytes()) }
            stored += RemoteNote(noteId, "me", Instant.now(), onWidget = false, opened = false, note.replay != null, note.video != null)
        }
        if (failAfterSend) throw IOException("Connection lost")
    }
    override suspend fun download(noteId: String, coupleId: String): ByteArray {
        if (noteId == failingDownload) throw IOException("Connection lost")
        downloads += noteId
        return pictures.getValue(noteId)
    }
    override suspend fun downloadReplay(noteId: String, coupleId: String) = replays[noteId]
    val texts = mutableListOf<RemoteText>()
    override suspend fun texts(coupleId: String, offset: Int, count: Int) =
        texts.sortedByDescending { it.createdAt }.drop(offset).take(count)
    override suspend fun sendText(id: String, coupleId: String, body: String) {
        if (texts.none { it.id == id }) texts += RemoteText(id, "me", Instant.now(), body)
        if (failAfterSend) throw IOException("Connection lost")
    }
    val registered = mutableListOf<String>()
    override suspend fun registerDevice(pushToken: String) {
        registered += pushToken
    }
    override suspend fun markOnWidget(noteId: String) = change(noteId) { it.copy(onWidget = true) }
    override suspend fun markOpened(noteId: String) = change(noteId) { it.copy(opened = true) }
}

class TestNodeItApp : NodeItApp() {
    override val service = FakeCoupleService()
    override val updates by lazy { Updates(this, releasesUrl) }
    override fun requestSync() = Unit
    override fun pushToken() = "push-token"

    companion object {
        var releasesUrl = "http://localhost:1"
    }
}
