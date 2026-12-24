package com.nodeit.app.push

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import com.nodeit.app.MainActivity
import com.nodeit.app.R
import com.nodeit.app.couple.Arrival

private const val CHANNEL = "partner"

/** Tells the person about a new note or message. Does nothing if they have turned notifications off. */
class Notifications(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun show(arrival: Arrival) {
        if (!manager.areNotificationsEnabled()) return
        val name = context.getString(R.string.notification_channel)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_HIGH))

        val open = Intent(context, MainActivity::class.java)
        if (arrival.text == null) open.putExtra(MainActivity.OPEN_NOTE, arrival.id) else open.putExtra(MainActivity.OPEN_FEED, true)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        val picture = arrival.picture?.let { BitmapFactory.decodeByteArray(it, 0, it.size, BitmapFactory.Options().apply { inSampleSize = 2 }) }

        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_feed)
            .setColor(context.getColor(R.color.teal))
            .setContentTitle(arrival.partnerName)
            .setContentText(arrival.text ?: context.getString(if (arrival.isVideo) R.string.notification_video else R.string.notification_note))
            .setContentIntent(PendingIntent.getActivity(context, arrival.id.hashCode(), open, flags))
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setAutoCancel(true)
        if (picture != null) {
            notification.setLargeIcon(picture).setStyle(Notification.BigPictureStyle().bigPicture(picture))
        } else {
            notification.setStyle(Notification.BigTextStyle().bigText(arrival.text))
        }
        manager.notify(arrival.id, 0, notification.build())
    }

    fun clear() = manager.cancelAll()
}
