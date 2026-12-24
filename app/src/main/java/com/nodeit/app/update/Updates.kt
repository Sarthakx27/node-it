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
    private val file = File(context.cacheDir, "update/node-it.apk")

    fun latest(): Release {
        val connection = connect("update.json")
        val json = try {
            JSONObject(connection.inputStream.bufferedReader().readText())
        } finally {
            connection.disconnect()
        }
        return Release(json.getInt("versionCode"), json.getString("versionName"), json.getString("notes"))
    }

    fun download(onProgress: (Float) -> Unit) {
        file.parentFile?.mkdirs()
        val connection = connect("node-it.apk")
        try {
            val size = connection.contentLengthLong
            var done = 0L
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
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
        } finally {
            connection.disconnect()
        }
    }

    /** Android shows its own install screen, and refuses files that aren't signed with this app's key. */
    fun installIntent(): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun connect(name: String): HttpURLConnection {
        val connection = URL("$url/$name").openConnection() as HttpURLConnection
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        if (connection.responseCode != 200) throw IOException("$name answered ${connection.responseCode}")
        return connection
    }
}
