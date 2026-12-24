package com.nodeit.app.couple

import android.app.Activity
import com.nodeit.app.history.SavedNote
import java.time.Instant
import java.time.LocalDate

data class Couple(
    val id: String,
    val partnerName: String,
    /** What this person calls their partner, such as "girlfriend". */
    val partnerLabel: String? = null,
    val since: LocalDate? = null,
    val myAvatar: String? = null,
    val partnerAvatar: String? = null,
    val myName: String = "You",
)

data class RemoteNote(
    val id: String,
    val senderId: String,
    val createdAt: Instant,
    val onWidget: Boolean,
    val opened: Boolean,
    val hasReplay: Boolean = false,
    val hasVideo: Boolean = false,
)

/** The overlay is what was drawn on the video. */
class NoteVideo(val video: ByteArray, val overlay: ByteArray)

data class RemoteText(val id: String, val senderId: String, val createdAt: Instant, val body: String)

const val MAX_NAME_LENGTH = 40
const val MAX_TEXT_LENGTH = 500

enum class PairingProblem { INVALID_CODE, OWN_CODE, ALREADY_PAIRED }

class PairingException(val problem: PairingProblem) : Exception(problem.name)

/** The online side of the app. Every call can fail when there is no connection. */
interface CoupleService {
    suspend fun userId(): String?

    /** Returns false when the person closes the Google window. */
    suspend fun signIn(activity: Activity): Boolean
    suspend fun signOut()
    suspend fun couple(): Couple?
    suspend fun createInvite(): String
    suspend fun join(code: String)

    /** Ends the pairing for both people. */
    suspend fun unpair()
    suspend fun setName(name: String)
    suspend fun setPartnerLabel(label: String?)
    suspend fun setSince(since: LocalDate?)
    suspend fun setAvatar(picture: ByteArray)
    suspend fun avatar(path: String): ByteArray

    /** Newest first. */
    suspend fun notes(coupleId: String, offset: Int, count: Int): List<RemoteNote>

    /** Safe to repeat for the same note. */
    suspend fun send(note: SavedNote, coupleId: String)
    suspend fun download(noteId: String, coupleId: String): ByteArray
    suspend fun downloadReplay(noteId: String, coupleId: String): ByteArray?
    suspend fun downloadVideo(noteId: String, coupleId: String): NoteVideo?

    /** Newest first. */
    suspend fun texts(coupleId: String, offset: Int, count: Int): List<RemoteText>

    /** Safe to repeat for the same text. */
    suspend fun sendText(id: String, coupleId: String, body: String)
    suspend fun markOnWidget(noteId: String)
    suspend fun markOpened(noteId: String)

    /** Lets the partner's notes wake up this phone. */
    suspend fun registerDevice(pushToken: String)
}
