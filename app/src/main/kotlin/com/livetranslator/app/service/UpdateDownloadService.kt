package com.livetranslator.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.livetranslator.app.MainActivity
import com.livetranslator.app.R
import com.livetranslator.app.update.UpdateClient
import com.livetranslator.app.update.UpdateDownloadSnapshot
import com.livetranslator.app.update.UpdateDownloadStore
import com.livetranslator.app.update.UpdateDownloads
import com.livetranslator.app.update.UpdateMessages
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class UpdateDownloadService : Service() {
    private val worker = Executors.newSingleThreadExecutor()
    private val running = AtomicBoolean(false)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground(UpdateMessages.downloadingLabel(0L, 0L))
        if (running.compareAndSet(false, true)) {
            worker.execute { runDownload() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    private fun runDownload() {
        val store = UpdateDownloadStore(this)
        val release = store.snapshot().release
        if (release == null) {
            store.markFailed(UpdateMessages.GENERIC)
            UpdateDownloads.publish(store.snapshot())
            stopSelf()
            return
        }
        val destination = store.destinationFile(release.apkName)
        try {
            UpdateClient.download(
                release,
                destination,
                onProgress = { copied, total ->
                    val label = UpdateMessages.downloadingLabel(copied, total)
                    store.saveProgress(UpdateDownloadSnapshot.PHASE_DOWNLOADING, copied, total, label, -1L)
                    UpdateDownloads.publish(store.snapshot())
                    notifyProgress(label, copied, total)
                },
                cancelled = { UpdateDownloads.isCancelled(this) },
            )
            store.saveProgress(
                UpdateDownloadSnapshot.PHASE_VERIFYING,
                destination.length(),
                release.apkSize,
                UpdateMessages.CHECKING,
                -1L,
            )
            UpdateDownloads.publish(store.snapshot())
            notifyProgress(UpdateMessages.CHECKING, destination.length(), release.apkSize)
            UpdateClient.verify(release, destination)
            store.markReady(destination.absolutePath)
            UpdateDownloads.publish(store.snapshot())
            notifyProgress(UpdateMessages.READY, destination.length(), release.apkSize)
        } catch (_: com.livetranslator.app.update.UpdateCancelledException) {
            store.markIdle()
            UpdateDownloads.publish(store.snapshot())
        } catch (error: Exception) {
            if (UpdateDownloads.isCancelled(this)) {
                store.markIdle()
                UpdateDownloads.publish(store.snapshot())
            } else {
                store.markFailed(UpdateMessages.friendly(error))
                UpdateDownloads.publish(store.snapshot())
                notifyProgress(store.snapshot().message ?: UpdateMessages.GENERIC, 0L, 0L)
            }
        } finally {
            running.set(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startInForeground(status: String) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(status, 0, 0),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private fun notifyProgress(status: String, copied: Long, total: Long) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(status, copied, total))
    }

    private fun buildNotification(status: String, copied: Long, total: Long): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_translate)
            .setContentTitle("Downloading Live Translator update")
            .setContentText(status)
            .setContentIntent(open)
            .setOngoing(status != UpdateMessages.READY && !UpdateMessages.isKnown(status))
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        if (total > 0L) {
            builder.setProgress(100, UpdateMessages.percent(copied, total), false)
        } else if (status.startsWith("Downloading")) {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "App updates",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Shows progress while a Live Translator update downloads"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "live_translator_updates"
        private const val NOTIFICATION_ID = 18

        fun start(context: Context) {
            context.startForegroundService(Intent(context, UpdateDownloadService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, UpdateDownloadService::class.java))
        }
    }
}
