package com.ronaldcolocho.taskly.data.receiver

import android.app.DownloadManager
import android.content.Context
import android.content.ContextWrapper
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.StrictMode
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ronaldcolocho.taskly.domain.model.DownloadedSong
import com.ronaldcolocho.taskly.domain.repository.IDownloadHistoryRepository
import com.ronaldcolocho.taskly.util.DownloadTracker
import com.ronaldcolocho.taskly.util.PendingDownloadMetadata
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Local HTTP fixture and isolated files/preferences; no account or cloud writes. */
@RunWith(AndroidJUnit4::class)
class DownloadReceiverDeviceTest {
    @Test fun downloadCompletionDoesNoDiskWorkOnMainThread() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val app = instrumentation.targetContext
        val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.query(DownloadManager.Query().setFilterByStatus(
            DownloadManager.STATUS_PENDING or DownloadManager.STATUS_RUNNING or DownloadManager.STATUS_PAUSED
        )).use { assertEquals("Run this fixture when no personal download is active", 0, it.count) }
        val component = ComponentName(app, DownloadCompleteReceiver::class.java)
        val componentState = app.packageManager.getComponentEnabledSetting(component)
        val run = "audit-download-${System.nanoTime()}"
        val root = File(app.cacheDir, run).apply { mkdirs() }
        val fileAccessOnMain = AtomicBoolean(false)
        val context = object : ContextWrapper(app) {
            override fun getFilesDir(): File {
                if (Looper.myLooper() == Looper.getMainLooper()) fileAccessOnMain.set(true)
                return root
            }
            override fun getSharedPreferences(name: String, mode: Int) =
                super.getSharedPreferences("$run-$name", mode)
        }
        val fixture = File(app.getExternalFilesDir(null), "$run.wav")
        val data = ByteArray(1_048_576)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + data.size).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(44_100).putInt(88_200)
            .putShort(2).putShort(16).put("data".toByteArray()).putInt(data.size).array()
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        val serverThread = Thread {
            runCatching {
                server.accept().use { socket ->
                    val input = socket.getInputStream().bufferedReader()
                    while (!input.readLine().isNullOrEmpty()) { }
                    socket.getOutputStream().use { output ->
                        output.write("HTTP/1.1 200 OK\r\nContent-Length: ${header.size + data.size}\r\nContent-Type: audio/wav\r\nConnection: close\r\n\r\n".toByteArray())
                        output.write(header)
                        for (offset in data.indices step 16_384) {
                            output.write(data, offset, minOf(16_384, data.size - offset))
                            output.flush()
                            Thread.sleep(100)
                        }
                    }
                }
            }
        }.apply { isDaemon = true; start() }
        var downloadId = -1L
        try {
            // The fixture drives its own receiver; prevent the manifest receiver from consuming it too.
            app.packageManager.setComponentEnabledSetting(component,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
            downloadId = dm.enqueue(DownloadManager.Request(Uri.parse("http://127.0.0.1:${server.localPort}/fixture.wav"))
                .setDestinationUri(Uri.fromFile(fixture)).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE))
            val deadline = System.nanoTime() + 20_000_000_000L
            var ready = false
            while (!ready && System.nanoTime() < deadline) {
                dm.query(DownloadManager.Query().setFilterById(downloadId)).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        assertNotEquals("Fixture download failed", DownloadManager.STATUS_FAILED, status)
                        ready = status == DownloadManager.STATUS_SUCCESSFUL
                    }
                }
                if (!ready) Thread.sleep(50)
            }
            assertTrue("Fixture download timed out", ready)
            val saved = CountDownLatch(1)
            var recorded: DownloadedSong? = null
            val history = object : IDownloadHistoryRepository {
                override fun getDownloadedSongs() = flowOf(emptyList<DownloadedSong>())
                override suspend fun addDownloadedSong(song: DownloadedSong) { recorded = song; saved.countDown() }
                override suspend fun removeDownloadedSong(id: String) = Unit
                override suspend fun updateSavedToMessages(id: String, isSaved: Boolean, messageId: String?) = Unit
                override suspend fun clearHistory() = Unit
            }
            DownloadTracker.registerPending(context, downloadId,
                PendingDownloadMetadata("Audit fixture", targetPath = fixture.absolutePath, mimeType = "audio/wav"))
            val receiver = DownloadCompleteReceiver().apply { downloadHistoryRepository = history }
            // Prevent Hilt from replacing the in-memory history with the account's real repository.
            receiver.javaClass.superclass!!.getDeclaredField("injected").apply { isAccessible = true }.set(receiver, true)
            val violations = Collections.synchronizedList(mutableListOf<String>())
            instrumentation.runOnMainSync {
                val previous = StrictMode.getThreadPolicy()
                try {
                    StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder()
                        .detectDiskReads().detectDiskWrites().penaltyListener({ it.run() }) {
                            violations += it.javaClass.simpleName
                        }.build())
                    receiver.onReceive(context, Intent(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
                        .putExtra(DownloadManager.EXTRA_DOWNLOAD_ID, downloadId))
                } finally { StrictMode.setThreadPolicy(previous) }
            }
            assertTrue("Download history was not recorded", saved.await(10, TimeUnit.SECONDS))
            assertEquals(fixture.length(), File(recorded!!.localPath).length())
            assertFalse("Download file-copy path ran on the main thread", fileAccessOnMain.get())
            assertTrue("Main-thread disk violations: $violations", violations.isEmpty())
        } finally {
            try {
                server.close()
                serverThread.join(500)
                if (downloadId != -1L) dm.remove(downloadId)
                fixture.delete()
                root.deleteRecursively()
                app.deleteSharedPreferences("$run-taskly_pending_downloads")
            } finally {
                app.packageManager.setComponentEnabledSetting(component, componentState, PackageManager.DONT_KILL_APP)
            }
        }
    }
}
