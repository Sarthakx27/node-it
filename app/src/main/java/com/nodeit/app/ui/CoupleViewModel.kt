package com.nodeit.app.ui

import android.app.Activity
import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nodeit.app.NodeItApp
import com.nodeit.app.couple.Couple
import com.nodeit.app.couple.PairingException
import com.nodeit.app.couple.PairingProblem
import io.github.jan.supabase.exceptions.RestException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.min

private const val AVATAR_SIZE = 384

enum class Account { LOADING, SIGNED_OUT, SIGNED_IN }

class CoupleViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NodeItApp
    // Remembered so that sending also works without a connection.
    private val saved = application.getSharedPreferences("couple", Context.MODE_PRIVATE)

    var account by mutableStateOf(Account.LOADING)
        private set
    var couple by mutableStateOf(savedCouple())
        private set
    var myPicture by mutableStateOf(couple?.myAvatar?.let(::avatarFile)?.takeIf { it.exists() })
        private set
    var partnerPicture by mutableStateOf(couple?.partnerAvatar?.let(::avatarFile)?.takeIf { it.exists() })
        private set
    var inviteCode by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            try {
                load()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CoupleViewModel", "Could not refresh", e)
            }
        }
    }

    fun signIn(activity: Activity) = run("Sign-in didn't work. Check that this phone has a Google account and a connection, then try again.") {
        if (app.service.signIn(activity)) load()
    }

    fun signOut() = run("Sign-out didn't work. Check your connection and try again.") {
        app.service.signOut()
        load()
    }

    fun createInvite() = run("A code couldn't be created. Check your connection and try again.") {
        inviteCode = app.service.createInvite()
    }

    fun join(code: String) = run("Pairing didn't work. Check your connection and try again.") {
        app.service.join(code)
        load()
    }

    fun unpair() = run("Unpairing didn't work. Check your connection and try again.") {
        app.service.unpair()
        load()
    }

    fun saveName(name: String) = run("Your name couldn't be saved. Check your connection and try again.") {
        app.service.setName(name)
        load()
    }

    fun saveDetails(label: String, since: LocalDate?) = run("That couldn't be saved. Check your connection and try again.") {
        app.service.setPartnerLabel(label.ifEmpty { null })
        app.service.setSince(since)
        load()
    }

    fun setPicture(uri: Uri) = run("That picture couldn't be used. Check your connection and try again.") {
        app.service.setAvatar(withContext(Dispatchers.IO) { squarePicture(uri) })
        load()
    }

    private fun squarePicture(uri: Uri): ByteArray {
        val source = ImageDecoder.createSource(app.contentResolver, uri)
        val picture = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = AVATAR_SIZE.toFloat() / min(info.size.width, info.size.height)
            val width = ceil(info.size.width * scale).toInt()
            val height = ceil(info.size.height * scale).toInt()
            decoder.setTargetSize(width, height)
            val left = (width - AVATAR_SIZE) / 2
            val top = (height - AVATAR_SIZE) / 2
            decoder.crop = Rect(left, top, left + AVATAR_SIZE, top + AVATAR_SIZE)
        }
        val bytes = ByteArrayOutputStream()
        picture.compress(Bitmap.CompressFormat.WEBP, 85, bytes)
        return bytes.toByteArray()
    }

    private fun avatarFile(path: String) = File(app.filesDir, "avatars/${path.replace('/', '_')}")

    private suspend fun downloadPicture(path: String?): File? {
        val file = avatarFile(path ?: return null)
        if (file.exists()) return file
        return try {
            val bytes = app.service.avatar(path)
            withContext(Dispatchers.IO) {
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
            }
            file
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("CoupleViewModel", "Could not load a profile picture", e)
            null
        }
    }

    private suspend fun load() {
        val signedIn = app.service.userId() != null
        account = if (signedIn) Account.SIGNED_IN else Account.SIGNED_OUT
        val current = if (signedIn) app.service.couple() else null
        val justPaired = current != null && couple == null
        remember(current)
        if (current != null || !signedIn) inviteCode = null
        if (justPaired) app.requestSync()
        myPicture = downloadPicture(current?.myAvatar)
        partnerPicture = downloadPicture(current?.partnerAvatar)
    }

    private fun run(failure: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: PairingException) {
                message = when (e.problem) {
                    PairingProblem.INVALID_CODE -> "That code is wrong or has expired. Ask your partner for a new one."
                    PairingProblem.OWN_CODE -> "That's your own code. Send it to your partner to enter on their phone."
                    PairingProblem.ALREADY_PAIRED -> "One of you is already paired with someone."
                }
            } catch (e: RestException) {
                Log.e("CoupleViewModel", failure, e)
                message = "The server couldn't do that. Your connection is fine, so please try again later."
            } catch (e: Exception) {
                Log.e("CoupleViewModel", failure, e)
                message = failure
            } finally {
                busy = false
            }
        }
    }

    private fun savedCouple(): Couple? {
        val id = saved.getString("id", null) ?: return null
        return Couple(
            id = id,
            partnerName = saved.getString("partner", null).orEmpty(),
            partnerLabel = saved.getString("label", null),
            since = saved.getString("since", null)?.let(LocalDate::parse),
            myAvatar = saved.getString("myAvatar", null),
            partnerAvatar = saved.getString("partnerAvatar", null),
            myName = saved.getString("myName", null) ?: "You",
        )
    }

    private fun remember(current: Couple?) {
        couple = current
        saved.edit {
            putString("id", current?.id)
            putString("partner", current?.partnerName)
            putString("label", current?.partnerLabel)
            putString("since", current?.since?.toString())
            putString("myAvatar", current?.myAvatar)
            putString("partnerAvatar", current?.partnerAvatar)
            putString("myName", current?.myName)
        }
    }
}
