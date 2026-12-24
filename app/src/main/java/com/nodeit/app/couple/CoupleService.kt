package com.nodeit.app.couple

import android.app.Activity
import java.io.File
import java.time.Instant

data class Couple(val id: String, val partnerName: String)

data class RemoteNote(
    val id: String,
    val senderId: String,
    val createdAt: Instant,
    val onWidget: Boolean,
    val opened: Boolean,
)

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

    /** Newest first. */
    suspend fun notes(coupleId: String, offset: Int, count: Int): List<RemoteNote>

    /** Safe to repeat for the same note. */
    suspend fun send(noteId: String, coupleId: String, picture: File)
    suspend fun download(noteId: String, coupleId: String): ByteArray
    suspend fun markOnWidget(noteId: String)
    suspend fun markOpened(noteId: String)

    /** Lets the partner's notes wake up this phone. */
    suspend fun registerDevice(pushToken: String)
}
