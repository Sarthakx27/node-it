package com.nodeit.app.couple

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nodeit.app.NodeItApp
import com.nodeit.app.history.Delivery
import com.nodeit.app.history.HistoryStore
import com.nodeit.app.history.SavedText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

private const val MAX_TRIES = 10

// After a reinstall the whole history arrives again, and that is not news.
private val NEWS_AGE = Duration.ofDays(1)

/** Something new from the partner: either a text, or a note with its picture. */
class Arrival(val id: String, val partnerName: String, val text: String? = null, val picture: ByteArray? = null, val isVideo: Boolean = false)

/** Sends waiting notes and fetches new ones. Safe to stop and repeat at any point. */
class NoteSync(
    private val history: HistoryStore,
    private val service: CoupleService,
    /** Returns the id of the note now on the home screen, if there is one. */
    private val showOnWidget: () -> String?,
    private val pushToken: () -> String?,
    private val announce: (Arrival) -> Unit,
    private val pageSize: Int = 200,
) {
    private val lock = Mutex()
    private var registeredUser: String? = null

    suspend fun run() = withContext(Dispatchers.IO) {
        lock.withLock {
            val me = service.userId() ?: return@withLock
            val couple = service.couple() ?: return@withLock
            sendWaiting(couple.id)
            val newest = fetch(couple, me)
            val shownId = showOnWidget()
            newest.firstOrNull { it.id == shownId && !it.onWidget }?.let { service.markOnWidget(it.id) }
            register(me)
            // Last, so that a problem with texts never holds up the notes.
            sendWaitingTexts(couple.id)
            fetchTexts(couple, me)
        }
    }

    private suspend fun register(me: String) {
        if (registeredUser == me) return
        try {
            service.registerDevice(pushToken() ?: return)
            registeredUser = me
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Phones without working Google services still get notes from the regular check.
            Log.w("NoteSync", "Could not register for instant delivery", e)
        }
    }

    private suspend fun sendWaiting(coupleId: String) {
        history.waiting(coupleId).forEach {
            service.send(it, coupleId)
            history.setDelivery(it.id, Delivery.SENT)
        }
    }

    private suspend fun sendWaitingTexts(coupleId: String) {
        history.waitingTexts(coupleId).forEach {
            service.sendText(it.id, coupleId, it.body)
            history.markTextSent(it.id)
        }
    }

    private suspend fun fetchTexts(couple: Couple, me: String) {
        val missing = mutableListOf<RemoteText>()
        var offset = 0
        do {
            val page = service.texts(couple.id, offset, pageSize)
            val known = history.knownTexts(page.map { it.id })
            missing += page.filter { it.id !in known }
            offset += page.size
        } while (page.size == pageSize && page.any { it.id !in known })

        // Oldest first, for the same reason as with notes.
        missing.asReversed().forEach {
            val fromPartner = it.senderId != me
            history.addText(SavedText(it.id, it.createdAt, fromPartner, it.body, sent = true), couple.id)
            if (fromPartner && isNews(it.createdAt)) announce(Arrival(it.id, couple.partnerName, text = it.body))
        }
    }

    private fun isNews(createdAt: Instant) = createdAt > Instant.now() - NEWS_AGE

    /** Returns the newest notes. */
    private suspend fun fetch(couple: Couple, me: String): List<RemoteNote> {
        val missing = mutableListOf<RemoteNote>()
        var newest = emptyList<RemoteNote>()
        var offset = 0
        do {
            val page = service.notes(couple.id, offset, pageSize)
            val known = history.deliveries(page.map { it.id })
            page.forEach { remote ->
                val delivery = known[remote.id]
                if (delivery == null) missing += remote else updateDelivery(remote, delivery, me)
            }
            if (offset == 0) newest = page
            offset += page.size
        } while (page.size == pageSize && page.any { it.id !in known })

        // Oldest first: if this stops halfway, the gap is at the new end, where the next run looks first.
        missing.asReversed().forEach {
            val picture = service.download(it.id, couple.id)
            val replay = if (it.hasReplay) service.downloadReplay(it.id, couple.id) else null
            val video = if (it.hasVideo) service.downloadVideo(it.id, couple.id) else null
            val fromPartner = it.senderId != me
            history.receive(it.id, it.createdAt, couple.id, fromPartner, it.delivery(), picture, replay, video)
            if (fromPartner && !it.opened && isNews(it.createdAt)) {
                announce(Arrival(it.id, couple.partnerName, picture = picture, isVideo = video != null))
            }
        }
        return newest
    }

    private suspend fun updateDelivery(remote: RemoteNote, delivery: Delivery, me: String) {
        if (remote.senderId == me) {
            if (remote.delivery() != delivery) history.setDelivery(remote.id, remote.delivery())
        } else if (delivery == Delivery.OPENED && !remote.opened) {
            service.markOpened(remote.id)
        }
    }

    private fun RemoteNote.delivery() = when {
        opened -> Delivery.OPENED
        onWidget -> Delivery.ON_WIDGET
        else -> Delivery.SENT
    }
}

class SyncWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result = try {
        (applicationContext as NodeItApp).sync.run()
        Result.success()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("SyncWorker", "Sync failed, try ${runAttemptCount + 1}", e)
        if (runAttemptCount + 1 < MAX_TRIES) Result.retry() else Result.failure()
    }

    companion object {
        fun start(context: Context) {
            val whenOnline = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(whenOnline)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
                .build()
            // Replacing starts right away, even if an earlier run is waiting for its next try.
            WorkManager.getInstance(context).enqueueUniqueWork("sync", ExistingWorkPolicy.REPLACE, request)

            // Catches notes whose push message never arrived.
            val regular = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).setConstraints(whenOnline).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("regular-sync", ExistingPeriodicWorkPolicy.KEEP, regular)
        }
    }
}
