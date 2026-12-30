package com.livetranslator.app.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import com.livetranslator.app.service.UpdateDownloadService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

object UpdateDownloads {
    private val _state = MutableStateFlow(UpdateDownloadSnapshot())
    val state: StateFlow<UpdateDownloadSnapshot> = _state
    private val worker = Executors.newSingleThreadExecutor()
    private val verifying = AtomicBoolean(false)

    fun restore(context: Context) {
        val store = UpdateDownloadStore(context)
        _state.value = store.snapshot()
        refresh(context)
    }

    fun start(context: Context, update: ReleaseUpdate, retry: Boolean = false) {
        val app = context.applicationContext
        val store = UpdateDownloadStore(app)
        val current = store.snapshot()
        if (current.phase == UpdateDownloadSnapshot.PHASE_DOWNLOADING ||
            current.phase == UpdateDownloadSnapshot.PHASE_VERIFYING
        ) {
            _state.value = current
            return
        }
        store.saveRelease(update)
        store.markFallback(false)
        val destination = store.destinationFile(update.apkName)
        if (destination.isFile && update.apkSize > 0L && destination.length() == update.apkSize) {
            verifyReady(app, update, destination)
            return
        }
        val partial = File(destination.parentFile, destination.name + ".part")
        val canResume = retry && ((partial.exists() && partial.length() > 0L) ||
            (destination.exists() && destination.length() > 0L && destination.length() != update.apkSize))
        if (canResume || !enqueueDownloadManager(app, store, update, destination)) {
            startFallback(app, store, update)
        }
    }

    fun refresh(context: Context) {
        val app = context.applicationContext
        val store = UpdateDownloadStore(app)
        val snap = store.snapshot()
        when (snap.phase) {
            UpdateDownloadSnapshot.PHASE_DOWNLOADING -> {
                if (snap.downloadId >= 0L && !snap.usedFallback) pollDownloadManager(app, store, snap)
                else _state.value = store.snapshot()
            }
            UpdateDownloadSnapshot.PHASE_VERIFYING -> {
                val release = snap.release
                val file = store.destinationFile()
                if (release != null) verifyReady(app, release, file)
            }
            else -> _state.value = snap
        }
    }

    fun onDownloadManagerComplete(context: Context, downloadId: Long) {
        val app = context.applicationContext
        worker.execute {
            val store = UpdateDownloadStore(app)
            val snap = store.snapshot()
            if (snap.downloadId != downloadId) return@execute
            pollDownloadManager(app, store, snap)
        }
    }

    fun publish(snapshot: UpdateDownloadSnapshot) {
        _state.value = snapshot
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        val store = UpdateDownloadStore(app)
        val snap = store.snapshot()
        if (snap.downloadId >= 0L) {
            app.getSystemService(DownloadManager::class.java)?.remove(snap.downloadId)
        }
        store.markIdle()
        _state.value = store.snapshot()
        UpdateDownloadService.stop(app)
    }

    fun isCancelled(context: Context): Boolean =
        UpdateDownloadStore(context).snapshot().phase == UpdateDownloadSnapshot.PHASE_IDLE

    private fun enqueueDownloadManager(
        context: Context,
        store: UpdateDownloadStore,
        update: ReleaseUpdate,
        destination: File,
    ): Boolean {
        return try {
            val manager = context.getSystemService(DownloadManager::class.java) ?: return false
            if (destination.exists()) destination.delete()
            File(destination.parentFile, destination.name + ".part").delete()
            val relative = "updates/${update.apkName}"
            val request = DownloadManager.Request(Uri.parse(update.apkUrl)).apply {
                setTitle("Live Translator update")
                setDescription("Downloading ${update.apkName}")
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
                setMimeType("application/vnd.android.package-archive")
                addRequestHeader("User-Agent", UpdateClient.USER_AGENT)
                addRequestHeader("Accept", "application/octet-stream, */*")
                if (context.getExternalFilesDir(null) != null) {
                    setDestinationInExternalFilesDir(context, null, relative)
                } else {
                    setDestinationUri(Uri.fromFile(destination))
                }
            }
            val id = manager.enqueue(request)
            store.saveProgress(
                UpdateDownloadSnapshot.PHASE_DOWNLOADING,
                0L,
                update.apkSize,
                UpdateMessages.downloadingLabel(0L, update.apkSize),
                id,
            )
            _state.value = store.snapshot()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun pollDownloadManager(context: Context, store: UpdateDownloadStore, snap: UpdateDownloadSnapshot) {
        val manager = context.getSystemService(DownloadManager::class.java)
        if (manager == null) {
            startFallback(context, store, snap.release ?: return)
            return
        }
        if (store.snapshot().phase == UpdateDownloadSnapshot.PHASE_IDLE) return
        val cursor = manager.query(DownloadManager.Query().setFilterById(snap.downloadId))
        cursor.use { rows ->
            if (store.snapshot().phase == UpdateDownloadSnapshot.PHASE_IDLE) return
            if (rows == null || !rows.moveToFirst()) {
                if (!snap.usedFallback) startFallback(context, store, snap.release ?: return)
                return
            }
            val status = rows.getInt(rows.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val copied = rows.getLong(rows.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = rows.getLong(rows.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)).let {
                if (it > 0L) it else snap.apkSize
            }
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    store.saveProgress(
                        UpdateDownloadSnapshot.PHASE_VERIFYING,
                        copied,
                        total,
                        UpdateMessages.CHECKING,
                        snap.downloadId,
                    )
                    _state.value = store.snapshot()
                    val release = snap.release ?: return
                    verifyReady(context, release, store.destinationFile())
                }
                DownloadManager.STATUS_FAILED -> {
                    manager.remove(snap.downloadId)
                    store.clearDownloadId()
                    val release = snap.release
                    if (release != null && !snap.usedFallback) startFallback(context, store, release)
                    else store.markFailed(UpdateMessages.INTERRUPTED).also { _state.value = store.snapshot() }
                }
                DownloadManager.STATUS_PAUSED,
                DownloadManager.STATUS_PENDING,
                DownloadManager.STATUS_RUNNING,
                -> {
                    val label = if (status == DownloadManager.STATUS_PAUSED) {
                        "Download paused. It will continue when the connection returns."
                    } else {
                        UpdateMessages.downloadingLabel(copied, total)
                    }
                    store.saveProgress(UpdateDownloadSnapshot.PHASE_DOWNLOADING, copied, total, label, snap.downloadId)
                    _state.value = store.snapshot()
                }
            }
        }
    }

    private fun startFallback(context: Context, store: UpdateDownloadStore, update: ReleaseUpdate) {
        store.markFallback(true)
        store.clearDownloadId()
        store.saveRelease(update)
        val partial = UpdateClient.preparePartial(store.destinationFile(update.apkName), update.apkSize)
        store.saveProgress(
            UpdateDownloadSnapshot.PHASE_DOWNLOADING,
            partial.length(),
            update.apkSize,
            UpdateMessages.downloadingLabel(partial.length(), update.apkSize),
            -1L,
        )
        _state.value = store.snapshot()
        try {
            UpdateDownloadService.start(context)
        } catch (_: Exception) {
            store.markFailed(UpdateMessages.INTERRUPTED)
            _state.value = store.snapshot()
        }
    }

    private fun verifyReady(context: Context, update: ReleaseUpdate, file: File) {
        val app = context.applicationContext
        if (!verifying.compareAndSet(false, true)) return
        worker.execute {
            val store = UpdateDownloadStore(app)
            store.saveProgress(
                UpdateDownloadSnapshot.PHASE_VERIFYING,
                file.length(),
                update.apkSize,
                UpdateMessages.CHECKING,
            )
            _state.value = store.snapshot()
            try {
                if (store.snapshot().phase == UpdateDownloadSnapshot.PHASE_IDLE) return@execute
                UpdateClient.verify(update, file)
                if (store.snapshot().phase == UpdateDownloadSnapshot.PHASE_IDLE) return@execute
                store.markReady(file.absolutePath)
            } catch (error: Exception) {
                if (store.snapshot().phase != UpdateDownloadSnapshot.PHASE_IDLE) {
                    store.markFailed(UpdateMessages.friendly(error))
                }
            }
            _state.value = store.snapshot()
            verifying.set(false)
        }
    }
}
