package com.nodeit.app.push

import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.nodeit.app.NodeItApp
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

// Android gives a push message about 20 seconds.
private const val SYNC_LIMIT_MS = 15_000L

/** Wakes up when the partner sends a note, so that it reaches the widget right away. */
class PushService : FirebaseMessagingService() {
    private val app get() = application as NodeItApp

    override fun onMessageReceived(message: RemoteMessage) {
        try {
            runBlocking { withTimeout(SYNC_LIMIT_MS) { app.sync.run() } }
        } catch (e: Exception) {
            Log.w("PushService", "Sync after a push failed, trying again later", e)
            app.requestSync()
        }
    }

    override fun onNewToken(token: String) = app.requestSync()
}
