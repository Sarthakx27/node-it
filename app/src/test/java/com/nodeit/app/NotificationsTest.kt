package com.nodeit.app

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.nodeit.app.couple.Couple
import com.nodeit.app.couple.RemoteText
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestNodeItApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class NotificationsTest {
    private val app = ApplicationProvider.getApplicationContext<TestNodeItApp>()
    private val shown = shadowOf(app.getSystemService(NotificationManager::class.java))
    private val picture = ByteArrayOutputStream().also {
        Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.WEBP, 90, it)
    }.toByteArray()

    @Before
    fun pair() {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.service.signedIn = true
        app.service.pairedWith = Couple("couple", "Asha")
    }

    @Test
    fun drawingAndTextEachGetOneThatOpensTheRightPlace() {
        app.service.partnerSends("n1", picture, Instant.now())
        app.service.texts += RemoteText("t1", "partner", Instant.now(), "I miss you!")
        runBlocking { app.sync.run() }
        val byText = shown.allNotifications.associateBy { it.extras.getCharSequence(Notification.EXTRA_TEXT).toString() }
        assertEquals(setOf("Sent you a drawing", "I miss you!"), byText.keys)
        assertTrue(byText.values.all { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() == "Asha" })
        val drawing = shadowOf(byText.getValue("Sent you a drawing").contentIntent).savedIntent
        assertEquals("n1", drawing.getStringExtra(MainActivity.OPEN_NOTE))
        val text = shadowOf(byText.getValue("I miss you!").contentIntent).savedIntent
        assertTrue(text.getBooleanExtra(MainActivity.OPEN_FEED, false))
    }

    @Test
    fun nothingIsShownWhileTheAppIsOpen() {
        app.onScreen = true
        app.service.partnerSends("n1", picture, Instant.now())
        runBlocking { app.sync.run() }
        assertEquals(1, app.history.list().size)
        assertEquals(0, shown.size())
    }
}
