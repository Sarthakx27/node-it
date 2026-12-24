package com.nodeit.app.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

private const val TIMEOUT_MS = 15_000

data class Release(val versionCode: Int, val versionName: String, val notes: String)

/** Finds and downloads newer versions published by release.ps1. All calls block. */
class Updates(private val context: Context, private val url: String) {
    private val folder = File(context.cacheDir, "update")

    fun latest(): Release {
        val connection = connect("update.json")
        val json = try {
            JSONObject(connection.inputStream.bufferedReader().readText())
        } finally {
            connection.disconnect()
        }
        return Release(json.getInt("versionCode"), json.getString("versionName"), json.getString("notes"))
    }

    /** Does nothing if this release was already downloaded, for example before leaving the app.
     *  One at a time, because a download keeps running after the screen that started it is closed. */
    @Synchronized
    fun download(release: Release, onProgress: (Float) -> Unit) {
        val finished = apk(release)
        if (finished.exists()) return
        folder.deleteRecursively()
        folder.mkdirs()
        val partial = File(folder, "partial")
        val connection = connect("node-it.apk")
        try {
            val size = connection.contentLengthLong
            var done = 0L
            connection.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        if (size > 0) onProgress(done.toFloat() / size)
                    }
                }
            }
            if (size > 0 && done != size) throw IOException("Got $done of $size bytes")
            if (!partial.renameTo(finished)) throw IOException("Could not keep $finished")
        } finally {
            connection.disconnect()
        }
    }

    /** Android shows its own install screen, and refuses files that aren't signed with this app's key. */
    fun installIntent(release: Release): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk(release))
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun apk(release: Release) = File(folder, "node-it-${release.versionCode}.apk")

    private fun connect(name: String): HttpURLConnection {
        val connection = URL("$url/$name").openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        if (connection.responseCode != 200) throw IOException("$name answered ${connection.responseCode}")
        return connection
    }
}
