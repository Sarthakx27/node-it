package com.nodeit.app.ui

import android.app.Application
import android.database.SQLException
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nodeit.app.NodeItApp
import com.nodeit.app.couple.Couple
import com.nodeit.app.history.Delivery
import com.nodeit.app.history.HistoryStore
import com.nodeit.app.history.SavedNote
import com.nodeit.app.history.SavedText
import com.nodeit.app.history.Shared
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID

enum class FeedView(val label: String) { ALL("All"), FAVOURITES("Favourites"), CALENDAR("Calendar") }

class FeedViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as NodeItApp
    private val history = app.history

    /** Null until the first load finishes. */
    var notes by mutableStateOf<List<SavedNote>?>(null)
        private set
    var texts by mutableStateOf(emptyList<SavedText>())
        private set
    var shared by mutableStateOf(emptySet<Shared>())
        private set
    var message by mutableStateOf<String?>(null)
    var view by mutableStateOf(FeedView.ALL)
    var openNoteId by mutableStateOf<String?>(null)

    init {
        viewModelScope.launch {
            history.changes.collect { load() }
        }
    }

    /** Set when something outside the feed asks to see it. */
    var requested by mutableStateOf(false)

    fun showNewest() {
        view = FeedView.ALL
        openNoteId = null
        requested = true
    }

    fun openFromWidget(noteId: String) {
        view = FeedView.ALL
        openNoteId = noteId
    }

    fun refresh() = app.requestSync()

    fun markOpened(note: SavedNote) = change("That note couldn't be marked as opened.") {
        it.setDelivery(note.id, Delivery.OPENED)
        app.requestSync()
    }

    fun sendText(body: String, couple: Couple) = change("Your message couldn't be saved.") {
        it.addText(SavedText(UUID.randomUUID().toString(), Instant.now(), fromPartner = false, body, sent = false), couple.id)
        app.requestSync()
    }

    fun toggleFavourite(note: SavedNote) =
        change("That change couldn't be saved.") { it.setFavourite(note.id, !note.favourite) }

    fun delete(note: SavedNote) = change("That note couldn't be deleted.") {
        it.delete(note.id)
        app.showOnWidget()
    }

    private suspend fun load() {
        try {
            val (newNotes, newTexts, newShared) = withContext(Dispatchers.IO) { Triple(history.list(), history.texts(), history.shared()) }
            shared = newShared
            texts = newTexts
            notes = newNotes
        } catch (e: SQLException) {
            Log.e("FeedViewModel", "Loading failed", e)
            message = "Your notes couldn't be loaded."
        }
    }

    private fun change(failure: String, action: (HistoryStore) -> Unit) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { action(history) }
            } catch (e: Exception) {
                Log.e("FeedViewModel", failure, e)
                message = failure
            }
        }
    }
}
