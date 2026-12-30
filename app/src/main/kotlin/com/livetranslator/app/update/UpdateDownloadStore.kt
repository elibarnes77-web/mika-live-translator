package com.livetranslator.app.update

import android.content.Context
import java.io.File

data class UpdateDownloadSnapshot(
    val phase: String = PHASE_IDLE,
    val tag: String = "",
    val notes: String = "",
    val apkName: String = "",
    val apkUrl: String = "",
    val shaUrl: String = "",
    val apkSize: Long = 0L,
    val downloadId: Long = -1L,
    val copied: Long = 0L,
    val total: Long = 0L,
    val message: String? = null,
    val readyPath: String? = null,
    val usedFallback: Boolean = false,
) {
    val release: ReleaseUpdate?
        get() = if (tag.isBlank() || apkUrl.isBlank()) null
        else ReleaseUpdate(tag, notes, apkName, apkUrl, shaUrl, apkSize)

    companion object {
        const val PHASE_IDLE = "idle"
        const val PHASE_DOWNLOADING = "downloading"
        const val PHASE_VERIFYING = "verifying"
        const val PHASE_READY = "ready"
        const val PHASE_FAILED = "failed"
    }
}

class UpdateDownloadStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun snapshot(): UpdateDownloadSnapshot = UpdateDownloadSnapshot(
        phase = prefs.getString(KEY_PHASE, UpdateDownloadSnapshot.PHASE_IDLE) ?: UpdateDownloadSnapshot.PHASE_IDLE,
        tag = prefs.getString(KEY_TAG, "").orEmpty(),
        notes = prefs.getString(KEY_NOTES, "").orEmpty(),
        apkName = prefs.getString(KEY_APK_NAME, "").orEmpty(),
        apkUrl = prefs.getString(KEY_APK_URL, "").orEmpty(),
        shaUrl = prefs.getString(KEY_SHA_URL, "").orEmpty(),
        apkSize = prefs.getLong(KEY_APK_SIZE, 0L),
        downloadId = prefs.getLong(KEY_DOWNLOAD_ID, -1L),
        copied = prefs.getLong(KEY_COPIED, 0L),
        total = prefs.getLong(KEY_TOTAL, 0L),
        message = prefs.getString(KEY_MESSAGE, null),
        readyPath = prefs.getString(KEY_READY, null),
        usedFallback = prefs.getBoolean(KEY_FALLBACK, false),
    )

    fun saveRelease(update: ReleaseUpdate) {
        prefs.edit()
            .putString(KEY_TAG, update.tag)
            .putString(KEY_NOTES, update.notes)
            .putString(KEY_APK_NAME, update.apkName)
            .putString(KEY_APK_URL, update.apkUrl)
            .putString(KEY_SHA_URL, update.shaUrl)
            .putLong(KEY_APK_SIZE, update.apkSize)
            .apply()
    }

    fun saveProgress(phase: String, copied: Long, total: Long, message: String?, downloadId: Long = snapshot().downloadId) {
        prefs.edit()
            .putString(KEY_PHASE, phase)
            .putLong(KEY_COPIED, copied)
            .putLong(KEY_TOTAL, total)
            .putString(KEY_MESSAGE, message)
            .putLong(KEY_DOWNLOAD_ID, downloadId)
            .apply()
    }

    fun markFallback(used: Boolean) {
        prefs.edit().putBoolean(KEY_FALLBACK, used).apply()
    }

    fun markReady(path: String) {
        prefs.edit()
            .putString(KEY_PHASE, UpdateDownloadSnapshot.PHASE_READY)
            .putString(KEY_READY, path)
            .putString(KEY_MESSAGE, UpdateMessages.READY)
            .apply()
    }

    fun markFailed(message: String) {
        prefs.edit()
            .putString(KEY_PHASE, UpdateDownloadSnapshot.PHASE_FAILED)
            .putString(KEY_MESSAGE, if (UpdateMessages.isKnown(message)) message else UpdateMessages.GENERIC)
            .apply()
    }

    fun clearDownloadId() {
        prefs.edit().putLong(KEY_DOWNLOAD_ID, -1L).apply()
    }

    fun markIdle() {
        prefs.edit()
            .putString(KEY_PHASE, UpdateDownloadSnapshot.PHASE_IDLE)
            .putString(KEY_MESSAGE, null)
            .putString(KEY_READY, null)
            .putLong(KEY_DOWNLOAD_ID, -1L)
            .putBoolean(KEY_FALLBACK, false)
            .apply()
    }

    fun destinationDir(): File {
        val external = app.getExternalFilesDir(null)
        val root = external ?: app.filesDir
        return File(root, "updates").apply { mkdirs() }
    }

    fun destinationFile(apkName: String = snapshot().apkName): File =
        File(destinationDir(), apkName.ifBlank { "LiveTranslator-update.apk" })

    companion object {
        private const val PREFS = "live_translator_update"
        private const val KEY_PHASE = "phase"
        private const val KEY_TAG = "tag"
        private const val KEY_NOTES = "notes"
        private const val KEY_APK_NAME = "apk_name"
        private const val KEY_APK_URL = "apk_url"
        private const val KEY_SHA_URL = "sha_url"
        private const val KEY_APK_SIZE = "apk_size"
        private const val KEY_DOWNLOAD_ID = "download_id"
        private const val KEY_COPIED = "copied"
        private const val KEY_TOTAL = "total"
        private const val KEY_MESSAGE = "message"
        private const val KEY_READY = "ready"
        private const val KEY_FALLBACK = "fallback"
    }
}
