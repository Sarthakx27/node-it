package com.nodeit.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.nodeit.app.MainActivity
import com.nodeit.app.NodeItApp
import com.nodeit.app.R
import java.io.File
import kotlin.concurrent.thread

// Android rejects widgets whose pictures take more memory than about one screen.
private const val PICTURE_SIZE = 720
private const val CORNER_RADIUS = PICTURE_SIZE * 0.09f

/** Shows the partner's newest note on the home screen. */
class NoteWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        val pending = goAsync()
        thread(name = "widget update") {
            try {
                show(context)
                (context.applicationContext as NodeItApp).requestSync()
            } catch (e: Exception) {
                Log.e("NoteWidget", "Update failed", e)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** Returns the id of the note now on the home screen. Blocks, so call it on a background thread. */
        fun show(context: Context): String? {
            val manager = AppWidgetManager.getInstance(context)
            val widgetIds = manager.getAppWidgetIds(ComponentName(context, NoteWidget::class.java))
            if (widgetIds.isEmpty()) return null

            val note = (context.applicationContext as NodeItApp).history.newestFromPartner()
            val picture = note?.let { roundedPicture(it.picture) }
            val views = RemoteViews(context.packageName, R.layout.widget_note)
            views.setViewVisibility(R.id.widget_empty, if (picture == null) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.widget_picture, if (picture == null) View.GONE else View.VISIBLE)
            if (picture != null) views.setImageViewBitmap(R.id.widget_picture, picture)

            val open = Intent(context, MainActivity::class.java).putExtra(MainActivity.OPEN_NOTE, note?.id)
            val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            views.setOnClickPendingIntent(R.id.widget, PendingIntent.getActivity(context, 0, open, flags))
            manager.updateAppWidget(widgetIds, views)
            return if (picture == null) null else note.id
        }

        private fun roundedPicture(file: File): Bitmap? {
            val picture = BitmapFactory.decodeFile(file.path)?.scale(PICTURE_SIZE, PICTURE_SIZE) ?: return null
            val rounded = createBitmap(PICTURE_SIZE, PICTURE_SIZE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(picture, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            val size = PICTURE_SIZE.toFloat()
            Canvas(rounded).drawRoundRect(0f, 0f, size, size, CORNER_RADIUS, CORNER_RADIUS, paint)
            return rounded
        }
    }
}
