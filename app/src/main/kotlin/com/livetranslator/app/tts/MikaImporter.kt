package com.livetranslator.app.tts

import android.content.Context
import android.content.pm.PackageManager
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipFile

data class MikaImportResult(
    val ready: Boolean,
    val message: String,
    val voiceDir: File? = null,
    val nativeLib: File? = null,
)

class MikaImporter(context: Context) {
    private val appContext = context.applicationContext
    private val root = File(appContext.filesDir, "mika-voice")

    fun importFromPocketDungeons(): MikaImportResult {
        val apks = pocketApks()
            ?: return MikaImportResult(false, "Pocket Dungeons is not installed. Using the phone voice.")
        return try {
            root.mkdirs()
            val found = mutableSetOf<String>()
            var native: File? = null
            for (apk in apks) {
                ZipFile(apk).use { zip ->
                    val entries = zip.entries()
                    while (entries.hasMoreElements()) {
                        val entry = entries.nextElement()
                        if (entry.isDirectory) continue
                        val name = entry.name
                        if (name.contains("..")) continue
                        when {
                            name.startsWith("assets/") && wantedAsset(name.removePrefix("assets/")) -> {
                                val relative = name.removePrefix("assets/")
                                extract(zip, entry, File(root, relative))
                                found += relative
                            }
                            name == "lib/arm64-v8a/libluma.so" || name.endsWith("/libluma.so") -> {
                                val dest = File(root, "libluma.so")
                                extract(zip, entry, dest)
                                native = dest
                            }
                            name == "lib/arm64-v8a/libc++_shared.so" -> {
                                extract(zip, entry, File(root, "libc++_shared.so"))
                            }
                        }
                    }
                }
            }
            val missing = REQUIRED.filter { it !in found || !File(root, it).isFile || File(root, it).length() == 0L }
            val lib = native
            if (missing.isNotEmpty() || lib == null || !lib.isFile) {
                return MikaImportResult(
                    false,
                    "Could not import Mika's voice from Pocket Dungeons. Using the phone voice.",
                )
            }
            MikaImportResult(true, "Mika's voice is ready.", root, lib)
        } catch (error: Exception) {
            MikaImportResult(false, error.message ?: "Could not import Mika's voice. Using the phone voice.")
        }
    }

    fun existing(): MikaImportResult {
        val lib = File(root, "libluma.so")
        val missing = REQUIRED.any { !File(root, it).isFile || File(root, it).length() == 0L }
        return if (!missing && lib.isFile) {
            MikaImportResult(true, "Mika's voice is ready.", root, lib)
        } else {
            importFromPocketDungeons()
        }
    }

    private fun pocketApks(): List<File>? {
        return try {
            val info = appContext.packageManager.getApplicationInfo(POCKET_DUNGEONS, 0)
            val paths = buildList {
                add(info.sourceDir)
                info.splitSourceDirs?.let { addAll(it) }
            }
            paths.map(::File).filter { it.isFile }.ifEmpty { null }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun wantedAsset(relative: String): Boolean {
        if (relative in REQUIRED) return true
        return relative.startsWith("espeak-ng-data/")
    }

    private fun extract(zip: ZipFile, entry: java.util.zip.ZipEntry, dest: File) {
        val parent = dest.parentFile
        if (parent != null && !parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            error("Unable to prepare Mika's voice folder.")
        }
        val temp = File(dest.parentFile, dest.name + ".part")
        zip.getInputStream(entry).use { input ->
            FileOutputStream(temp).use { output -> input.copyTo(output) }
        }
        if (dest.exists()) dest.delete()
        if (!temp.renameTo(dest)) {
            temp.copyTo(dest, overwrite = true)
            temp.delete()
        }
        dest.setReadable(true, true)
        if (dest.name.endsWith(".so")) dest.setExecutable(true, true)
    }

    companion object {
        const val POCKET_DUNGEONS = "com.realmforge.eli"
        val REQUIRED = listOf(
            "kokoro-v1.0.int8.onnx",
            "luma.bin",
            "jasmine.bin",
            "espeak-ng-data/phontab",
            "espeak-ng-data/phonindex",
            "espeak-ng-data/phondata",
            "espeak-ng-data/intonations",
            "espeak-ng-data/en_dict",
            "espeak-ng-data/lang/gmw/en-US",
            "espeak-ng-data/lang/gmw/en",
        )
    }
}
