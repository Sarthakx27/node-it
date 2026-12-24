package com.nodeit.app

import android.app.Application
import com.google.android.gms.tasks.Tasks
import com.google.firebase.messaging.FirebaseMessaging
import com.nodeit.app.couple.Arrival
import com.nodeit.app.couple.CoupleService
import com.nodeit.app.couple.NoteSync
import com.nodeit.app.couple.SupabaseCoupleService
import com.nodeit.app.couple.SyncWorker
import com.nodeit.app.history.HistoryStore
import com.nodeit.app.push.Notifications
import com.nodeit.app.update.Updates
import com.nodeit.app.widget.NoteWidget

private const val RELEASES_URL = "https://github.com/Sarthakx27/node-it/releases/latest/download"

open class NodeItApp : Application() {
    val history by lazy { HistoryStore(this) }
    open val service: CoupleService by lazy { SupabaseCoupleService() }
    open val updates by lazy { Updates(this, RELEASES_URL) }
    val sync by lazy { NoteSync(history, service, ::showOnWidget, pushToken = ::pushToken, announce = ::announce) }
    val notifications by lazy { Notifications(this) }

    @Volatile
    var onScreen = false

    fun showOnWidget() = NoteWidget.show(this)

    private fun announce(arrival: Arrival) {
        if (!onScreen) notifications.show(arrival)
    }

    open fun requestSync() = SyncWorker.start(this)

    /** Blocks until Firebase answers. */
    protected open fun pushToken(): String? = Tasks.await(FirebaseMessaging.getInstance().token)
}
