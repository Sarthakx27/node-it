package com.nodeit.app.couple

import android.app.Activity
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.nodeit.app.history.SavedNote
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.functions.functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.storage.Storage
import io.github.jan.supabase.storage.storage
import io.ktor.http.ContentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.time.OffsetDateTime
import java.util.UUID

// These are public identifiers. Access is controlled by the database rules in supabase/migrations.
private const val SUPABASE_URL = "https://voeposfotwohwadveewn.supabase.co"
private const val SUPABASE_KEY = "sb_publishable_49swsO0vf9EPQGbcCfztxQ_-E8DIb8t"
private const val GOOGLE_CLIENT_ID = "736104449477-35u9nukbui939sipih7301qe84q3tp9a.apps.googleusercontent.com"


private val WEBP = ContentType("image", "webp")

class SupabaseCoupleService : CoupleService {
    private val supabase = createSupabaseClient(SUPABASE_URL, SUPABASE_KEY) {
        install(Auth)
        install(Postgrest)
        install(Storage)
        install(Functions)
    }
    private val pictures get() = supabase.storage.from("notes")

    override suspend fun userId(): String? {
        supabase.auth.awaitInitialization()
        return supabase.auth.currentUserOrNull()?.id
    }

    override suspend fun signIn(activity: Activity): Boolean {
        val rawNonce = UUID.randomUUID().toString()
        val hashedNonce = MessageDigest.getInstance("SHA-256").digest(rawNonce.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val option = GetSignInWithGoogleOption.Builder(GOOGLE_CLIENT_ID).setNonce(hashedNonce).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val result = try {
            CredentialManager.create(activity).getCredential(activity, request)
        } catch (_: GetCredentialCancellationException) {
            return false
        }
        val google = GoogleIdTokenCredential.createFrom(result.credential.data)
        supabase.auth.signInWith(IDToken) {
            idToken = google.idToken
            provider = Google
            nonce = rawNonce
        }
        val name = google.displayName.orEmpty().trim().take(MAX_NAME_LENGTH).ifEmpty { "Me" }
        // Signing in again must not replace a name the person has changed.
        supabase.from("profiles").upsert(NewProfile(requireUserId(), name)) { ignoreDuplicates = true }
        return true
    }

    override suspend fun signOut() = supabase.auth.signOut()

    override suspend fun couple(): Couple? {
        val coupleId = supabase.postgrest.rpc("my_couple_id").decodeAs<String?>() ?: return null
        val me = requireUserId()
        val profiles = supabase.from("profiles").select().decodeList<Profile>()
        val mine = profiles.firstOrNull { it.id == me }
        val partner = profiles.firstOrNull { it.id != me }
        return Couple(
            id = coupleId,
            partnerName = partner?.displayName ?: "Your partner",
            partnerLabel = mine?.partnerLabel,
            since = since(coupleId),
            myAvatar = mine?.avatar,
            partnerAvatar = partner?.avatar,
            myName = mine?.displayName ?: "You",
        )
    }

    private suspend fun since(coupleId: String): LocalDate? = try {
        supabase.from("couples").select { filter { eq("id", coupleId) } }.decodeSingle<CoupleRow>().since?.let(LocalDate::parse)
    } catch (e: RestException) {
        // Only a nice extra, so pairing and sending must keep working without it.
        Log.w("SupabaseCoupleService", "Could not read the date", e)
        null
    }

    override suspend fun setName(name: String) {
        val me = requireUserId()
        supabase.from("profiles").update({ set("display_name", name) }) { filter { eq("id", me) } }
    }

    override suspend fun setPartnerLabel(label: String?) {
        val me = requireUserId()
        supabase.from("profiles").update({ set("partner_label", label) }) { filter { eq("id", me) } }
    }

    override suspend fun setSince(since: LocalDate?) {
        supabase.postgrest.rpc("set_since", buildJsonObject { put("new_since", since?.toString()) })
    }

    override suspend fun setAvatar(picture: ByteArray) {
        val me = requireUserId()
        val path = "$me/${UUID.randomUUID()}.webp"
        supabase.storage.from("avatars").upload(path, picture) { contentType = ContentType("image", "webp") }
        supabase.from("profiles").update({ set("avatar", path) }) { filter { eq("id", me) } }
    }

    override suspend fun avatar(path: String) = supabase.storage.from("avatars").downloadAuthenticated(path)

    override suspend fun createInvite() = pairing {
        supabase.postgrest.rpc("create_invite").decodeAs<String>()
    }

    override suspend fun join(code: String) {
        pairing { supabase.postgrest.rpc("join_couple", buildJsonObject { put("invite_code", code) }) }
    }

    override suspend fun unpair() {
        supabase.postgrest.rpc("unpair")
    }

    override suspend fun notes(coupleId: String, offset: Int, count: Int) =
        supabase.from("notes").select {
            filter { eq("couple_id", coupleId) }
            order("created_at", Order.DESCENDING)
            order("id", Order.DESCENDING)
            range(offset.toLong(), offset + count - 1L)
        }.decodeList<NoteRow>().map {
            RemoteNote(
                id = it.id,
                senderId = it.senderId,
                createdAt = OffsetDateTime.parse(it.createdAt).toInstant(),
                onWidget = it.onWidgetAt != null,
                opened = it.openedAt != null,
                hasReplay = it.hasReplay,
                hasVideo = it.hasVideo,
            )
        }

    override suspend fun send(note: SavedNote, coupleId: String) {
        val noteId = note.id
        upload("notes", picturePath(noteId, coupleId), note.picture, WEBP)
        val hasReplay = note.replay != null && sendExtra {
            upload("replays", replayPath(noteId, coupleId), note.replay, ContentType("application", "zip"))
        }
        val hasVideo = note.video != null && note.overlay != null && sendExtra {
            upload("notes", overlayPath(noteId, coupleId), note.overlay, WEBP)
            upload("videos", videoPath(noteId, coupleId), note.video, ContentType("video", "mp4"))
        }
        try {
            supabase.from("notes").insert(NewNote(noteId, coupleId, requireUserId(), hasReplay, hasVideo))
        } catch (e: RestException) {
            if (!noteExists(noteId)) throw e
        }
        wakePartner()
    }

    private suspend fun wakePartner() {
        try {
            supabase.functions.invoke("notify-partner")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // It is safely sent, and the partner's phone also checks by itself.
            Log.w("SupabaseCoupleService", "Waking the partner's phone failed", e)
        }
    }

    override suspend fun texts(coupleId: String, offset: Int, count: Int) =
        supabase.from("messages").select {
            filter { eq("couple_id", coupleId) }
            order("created_at", Order.DESCENDING)
            order("id", Order.DESCENDING)
            range(offset.toLong(), offset + count - 1L)
        }.decodeList<TextRow>().map {
            RemoteText(it.id, it.senderId, OffsetDateTime.parse(it.createdAt).toInstant(), it.body)
        }

    override suspend fun sendText(id: String, coupleId: String, body: String) {
        try {
            supabase.from("messages").insert(NewText(id, coupleId, requireUserId(), body))
        } catch (e: RestException) {
            // An earlier try may have got this far before the connection dropped.
            val sent = supabase.from("messages").select { filter { eq("id", id) } }.decodeList<TextRow>().isNotEmpty()
            if (!sent) throw e
        }
        wakePartner()
    }

    private suspend fun upload(bucket: String, path: String, file: File, type: ContentType) {
        try {
            supabase.storage.from(bucket).upload(path, file.readBytes()) {
                upsert = false
                contentType = type
            }
        } catch (e: RestException) {
            // An earlier try may have got this far before the connection dropped.
            if (!supabase.storage.from(bucket).exists(path)) throw e
        }
    }

    private suspend fun sendExtra(send: suspend () -> Unit) = try {
        send()
        true
    } catch (e: RestException) {
        // The picture matters more, so the note goes out without its replay or video.
        Log.w("SupabaseCoupleService", "A replay or video was refused", e)
        false
    }

    private suspend fun noteExists(noteId: String) =
        supabase.from("notes").select { filter { eq("id", noteId) } }.decodeList<NoteRow>().isNotEmpty()

    override suspend fun download(noteId: String, coupleId: String) =
        pictures.downloadAuthenticated(picturePath(noteId, coupleId))

    override suspend fun downloadReplay(noteId: String, coupleId: String) = try {
        supabase.storage.from("replays").downloadAuthenticated(replayPath(noteId, coupleId))
    } catch (e: RestException) {
        Log.w("SupabaseCoupleService", "The replay could not be fetched", e)
        null
    }

    override suspend fun downloadVideo(noteId: String, coupleId: String) = try {
        NoteVideo(
            video = supabase.storage.from("videos").downloadAuthenticated(videoPath(noteId, coupleId)),
            overlay = supabase.storage.from("notes").downloadAuthenticated(overlayPath(noteId, coupleId)),
        )
    } catch (e: RestException) {
        Log.w("SupabaseCoupleService", "The video could not be fetched", e)
        null
    }

    override suspend fun markOnWidget(noteId: String) {
        supabase.postgrest.rpc("mark_on_widget", buildJsonObject { put("note_id", noteId) })
    }

    override suspend fun registerDevice(pushToken: String) {
        supabase.postgrest.rpc("register_device", buildJsonObject { put("token", pushToken) })
    }

    override suspend fun markOpened(noteId: String) {
        supabase.postgrest.rpc("mark_opened", buildJsonObject { put("note_id", noteId) })
    }

    private fun picturePath(noteId: String, coupleId: String) = "$coupleId/$noteId.webp"

    private fun replayPath(noteId: String, coupleId: String) = "$coupleId/$noteId.zip"

    private fun videoPath(noteId: String, coupleId: String) = "$coupleId/$noteId.mp4"

    private fun overlayPath(noteId: String, coupleId: String) = "$coupleId/$noteId-overlay.webp"

    private fun requireUserId() = checkNotNull(supabase.auth.currentUserOrNull()?.id) { "Not signed in" }

    private suspend fun <T> pairing(call: suspend () -> T): T = try {
        call()
    } catch (e: RestException) {
        val problem = PairingProblem.entries.firstOrNull { e.message.orEmpty().contains(it.name, ignoreCase = true) }
        throw if (problem == null) e else PairingException(problem)
    }

    @Serializable
    private data class NewProfile(val id: String, @SerialName("display_name") val displayName: String)

    @Serializable
    private data class Profile(
        val id: String,
        @SerialName("display_name") val displayName: String,
        val avatar: String? = null,
        @SerialName("partner_label") val partnerLabel: String? = null,
    )

    @Serializable
    private data class CoupleRow(val since: String? = null)

    @Serializable
    private data class NewNote(
        val id: String,
        @SerialName("couple_id") val coupleId: String,
        @SerialName("sender_id") val senderId: String,
        @SerialName("has_replay") val hasReplay: Boolean,
        @SerialName("has_video") val hasVideo: Boolean,
    )

    @Serializable
    private data class NewText(
        val id: String,
        @SerialName("couple_id") val coupleId: String,
        @SerialName("sender_id") val senderId: String,
        val body: String,
    )

    @Serializable
    private data class TextRow(
        val id: String,
        @SerialName("sender_id") val senderId: String,
        @SerialName("created_at") val createdAt: String,
        val body: String,
    )

    @Serializable
    private data class NoteRow(
        val id: String,
        @SerialName("couple_id") val coupleId: String,
        @SerialName("sender_id") val senderId: String,
        @SerialName("created_at") val createdAt: String,
        @SerialName("on_widget_at") val onWidgetAt: String?,
        @SerialName("opened_at") val openedAt: String?,
        @SerialName("has_replay") val hasReplay: Boolean = false,
        @SerialName("has_video") val hasVideo: Boolean = false,
    )
}
