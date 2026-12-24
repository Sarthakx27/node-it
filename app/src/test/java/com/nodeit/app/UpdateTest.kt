package com.nodeit.app

import androidx.test.core.app.ApplicationProvider
import com.nodeit.app.update.Release
import com.nodeit.app.update.Updates
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = TestNodeItApp::class)
class UpdateTest {
    private val app = ApplicationProvider.getApplicationContext<TestNodeItApp>()
    private val files = mutableMapOf<String, ByteArray>()
    private val server = HttpServer.create(InetSocketAddress("localhost", 0), 0).apply {
        createContext("/") { exchange ->
            val file = files[exchange.requestURI.path.removePrefix("/")]
            exchange.sendResponseHeaders(if (file == null) 404 else 200, file?.size?.toLong() ?: -1)
            file?.let { exchange.responseBody.write(it) }
            exchange.close()
        }
        start()
    }
    private val updates = Updates(app, "http://localhost:${server.address.port}")

    @After
    fun stop() = server.stop(0)

    @Test
    fun readsTheReleaseAndDownloadsIt() {
        files["update.json"] = """{"versionCode": 7, "versionName": "0.7.0", "notes": "New colours"}""".toByteArray()
        files["node-it.apk"] = ByteArray(300_000) { it.toByte() }
        assertEquals(Release(7, "0.7.0", "New colours"), updates.latest())

        val progress = mutableListOf<Float>()
        updates.download { progress += it }
        assertEquals(1f, progress.last())
        assertEquals(progress.sorted(), progress)
        assertArrayEquals(files["node-it.apk"], File(app.cacheDir, "update/node-it.apk").readBytes())
    }

    @Test
    fun missingReleaseIsAnError() {
        assertThrows(IOException::class.java) { updates.latest() }
    }
}
