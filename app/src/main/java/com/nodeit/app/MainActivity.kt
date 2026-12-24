package com.nodeit.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.nodeit.app.ui.CoupleViewModel
import com.nodeit.app.ui.EditorViewModel
import com.nodeit.app.ui.FeedViewModel
import com.nodeit.app.ui.MainScreen
import com.nodeit.app.ui.NodeItTheme
import com.nodeit.app.ui.UpdateViewModel

class MainActivity : ComponentActivity() {
    private val editor: EditorViewModel by viewModels()
    private val feed: FeedViewModel by viewModels()
    private val couple: CoupleViewModel by viewModels()
    private val update: UpdateViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(bars, bars)
        // After a rotation or restart the same intent comes again, and must not reopen the note.
        if (savedInstanceState == null) openNoteFrom(intent)
        setContent {
            NodeItTheme {
                MainScreen(editor, feed, couple, update)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openNoteFrom(intent)
    }

    private fun openNoteFrom(intent: Intent) {
        intent.getStringExtra(OPEN_NOTE)?.let(feed::openFromWidget)
        if (intent.getBooleanExtra(OPEN_FEED, false)) feed.showNewest()
    }

    override fun onStart() {
        super.onStart()
        val app = application as NodeItApp
        app.onScreen = true
        app.notifications.clear()
        app.requestSync()
        update.check()
    }

    override fun onStop() {
        super.onStop()
        (application as NodeItApp).onScreen = false
        editor.saveNow()
    }

    companion object {
        const val OPEN_NOTE = "open_note"
        const val OPEN_FEED = "open_feed"
    }
}
