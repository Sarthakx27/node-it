package com.nodeit.app.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.nodeit.app.NodeItApp
import com.nodeit.app.couple.Couple
import com.nodeit.app.drawing.Background
import com.nodeit.app.drawing.Brush
import com.nodeit.app.drawing.DraftStore
import com.nodeit.app.drawing.NoteDocument
import com.nodeit.app.drawing.PhotoPlacement
import com.nodeit.app.drawing.Stroke
import com.nodeit.app.drawing.Tool
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

private const val SAVE_DELAY_MS = 400L

class EditorViewModel(application: Application) : AndroidViewModel(application) {
    private val drafts = DraftStore(application)
    private val app = application as NodeItApp
    private val saveLock = Mutex()
    private var saveJob: Job? = null
    private val settings = application.getSharedPreferences("editor", Context.MODE_PRIVATE)

    var ready by mutableStateOf(false)
        private set
    var savingNote by mutableStateOf(false)
        private set
    var document by mutableStateOf(NoteDocument())
        private set
    var photo by mutableStateOf<Bitmap?>(null)
        private set
    var movingPhoto by mutableStateOf(false)
    /** Counts the notes saved or sent since the app was opened. */
    var notesFinished by mutableIntStateOf(0)
        private set
    var message by mutableStateOf<String?>(null)

    var tool by mutableStateOf(Tool.PENCIL)
    var color by mutableIntStateOf(0xFF22263A.toInt())
        private set
    var pencilWidth by mutableFloatStateOf(14f)
    var eraserWidth by mutableFloatStateOf(60f)
    var opacity by mutableFloatStateOf(1f)

    /** Whether the partner sees the note being drawn, or just the finished picture. */
    var withReplay by mutableStateOf(settings.getBoolean("replay", true))
        private set

    val brush get() = Brush(tool, color, if (tool == Tool.ERASER) eraserWidth else pencilWidth, opacity)

    val canSaveNote get() = ready && !savingNote && (document.hasInk || photo != null)

    init {
        viewModelScope.launch {
            val draft = withContext(Dispatchers.IO) { drafts.load() }
            document = draft.document
            photo = draft.photo
            ready = true
        }
    }

    fun addStroke(stroke: Stroke) = change(document.add(stroke))
    fun undo() = change(document.undo())
    fun redo() = change(document.redo())
    fun clearInk() = change(document.clearInk())

    fun pickColor(newColor: Int) {
        color = newColor
        tool = Tool.PENCIL
    }

    fun changeReplay(on: Boolean) {
        withReplay = on
        settings.edit { putBoolean("replay", on) }
    }

    fun setBackgroundColor(newColor: Int) = changeBackground(document.background.copy(color = newColor))
    fun movePhoto(placement: PhotoPlacement) = changeBackground(document.background.copy(placement = placement))

    fun setPhoto(uri: Uri) {
        viewModelScope.launch {
            try {
                val (name, bitmap) = withContext(Dispatchers.IO) { drafts.importPhoto(uri) }
                replacePhoto(name, bitmap)
                movingPhoto = true
            } catch (e: Exception) {
                Log.e("EditorViewModel", "Photo import failed", e)
                message = "That photo couldn't be opened. Try another one."
            }
        }
    }

    /** Starts a new drawing on top of a received note. */
    fun drawOn(picture: File) {
        viewModelScope.launch {
            try {
                val (name, bitmap) = withContext(Dispatchers.IO) { drafts.importNote(picture) }
                document = document.copy(strokes = emptyList(), undone = emptyList())
                replacePhoto(name, bitmap)
            } catch (e: Exception) {
                Log.e("EditorViewModel", "Drawing back failed", e)
                message = "That note couldn't be opened for drawing."
            }
        }
    }

    fun removePhoto() {
        movingPhoto = false
        replacePhoto(null, null)
    }

    /** Moves the finished note into the history, sends it if there is a partner, and starts a fresh page. */
    fun saveNote(couple: Couple?) {
        if (!canSaveNote) return
        savingNote = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    app.history.add(document, photo, document.background.photoFile?.let(drafts::photoFile), couple?.id, withReplay)
                }
                document = document.copy(strokes = emptyList(), undone = emptyList(), background = document.background.copy(color = Background().color))
                replacePhoto(null, null)
                notesFinished++
                if (couple != null) app.requestSync()
                message = if (couple == null) "Saved to Feed" else "On its way to ${couple.partnerName}"
            } catch (e: Exception) {
                Log.e("EditorViewModel", "Saving the note failed", e)
                message = "Your note couldn't be saved. It's still here, so you can try again."
            } finally {
                savingNote = false
            }
        }
    }

    private fun replacePhoto(name: String?, bitmap: Bitmap?) {
        val oldName = document.background.photoFile
        photo = bitmap
        document = document.copy(background = document.background.copy(photoFile = name, placement = PhotoPlacement()))
        viewModelScope.launch {
            // The old file goes only after a draft that no longer needs it is safely on disk.
            if (save() && oldName != null) withContext(Dispatchers.IO) { drafts.deletePhoto(oldName) }
        }
    }

    private fun changeBackground(background: Background) = change(document.copy(background = background))

    private fun change(newDocument: NoteDocument) {
        document = newDocument
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MS)
            save()
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        viewModelScope.launch { save() }
    }

    private suspend fun save(): Boolean {
        if (!ready) return false
        return withContext(NonCancellable + Dispatchers.IO) {
            saveLock.withLock {
                try {
                    drafts.save(document)
                    true
                } catch (e: Exception) {
                    Log.e("EditorViewModel", "Draft save failed", e)
                    message = "Your drawing couldn't be saved. Check that your phone has free space."
                    false
                }
            }
        }
    }
}
