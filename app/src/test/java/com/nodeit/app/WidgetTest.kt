package com.nodeit.app

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.nodeit.app.history.Delivery
import com.nodeit.app.widget.NoteWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class WidgetTest {
    private val app = ApplicationProvider.getApplicationContext<TestNodeItApp>()
    private val widgets = shadowOf(AppWidgetManager.getInstance(app))
    private val picture = ByteArrayOutputStream().also {
        Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.WEBP, 90, it)
    }.toByteArray()

    @Test
    fun showsThePartnersNewestNote() {
        receive("old", 1, fromPartner = true)
        receive("new", 2, fromPartner = true)
        receive("mine", 3, fromPartner = false)
        assertNull("Nothing is on the home screen without a widget", app.showOnWidget())

        val widget = widgets.createWidget(NoteWidget::class.java, R.layout.widget_note)
        // Adding the widget also starts its own update, which must not overlap with the checks below.
        Thread.getAllStackTraces().keys.filter { it.name == "widget update" }.forEach { it.join() }
        assertEquals("new", app.showOnWidget())
        assertEquals(View.VISIBLE, widgets.getViewFor(widget).findViewById<View>(R.id.widget_picture).visibility)
        assertEquals(View.GONE, widgets.getViewFor(widget).findViewById<View>(R.id.widget_empty).visibility)

        app.history.delete("new")
        assertEquals("old", app.showOnWidget())
        app.history.delete("old")
        assertNull(app.showOnWidget())
        assertEquals(View.VISIBLE, widgets.getViewFor(widget).findViewById<View>(R.id.widget_empty).visibility)
    }

    private fun receive(id: String, second: Long, fromPartner: Boolean) =
        app.history.receive(id, Instant.ofEpochSecond(second), "couple", fromPartner, Delivery.SENT, picture)
}
