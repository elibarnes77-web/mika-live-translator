package com.livetranslator.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.livetranslator.app.service.TranslatorForegroundService
import com.livetranslator.app.ui.AboutScreen
import com.livetranslator.app.ui.LanguagesScreen
import com.livetranslator.app.ui.SetupScreen
import com.livetranslator.app.ui.TranslatorScreen
import com.livetranslator.app.ui.VoiceScreen
import com.livetranslator.app.ui.TranslatorViewModel
import com.livetranslator.app.ui.theme.LiveTranslatorTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val viewModel: TranslatorViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LiveTranslatorTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF070B16)) {
                    val state by viewModel.state.collectAsStateWithLifecycle()
                    val ready by viewModel.ready.collectAsStateWithLifecycle()
                    val setupMessage by viewModel.setupMessage.collectAsStateWithLifecycle()
                    val setupProgress by viewModel.setupProgress.collectAsStateWithLifecycle()
                    val setupError by viewModel.setupError.collectAsStateWithLifecycle()
                    val update by viewModel.update.collectAsStateWithLifecycle()
                    var showLanguages by remember { mutableStateOf(false) }
                    var showAbout by remember { mutableStateOf(false) }
                    var showVoice by remember { mutableStateOf(false) }
                    var voiceId by remember { mutableStateOf(viewModel.currentVoice()) }
                    var voiceChoices by remember { mutableStateOf(viewModel.voiceChoices()) }
                    var voiceMessage by remember { mutableStateOf<String?>(null) }
                    var pendingVoice by remember { mutableStateOf<com.livetranslator.app.domain.ImportedVoiceDraft?>(null) }
                    val voicePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                        if (uri == null) return@rememberLauncherForActivityResult
                        viewModel.readVoice(uri)
                            .onSuccess { draft ->
                                voiceMessage = null
                                pendingVoice = draft
                            }
                            .onFailure { error ->
                                voiceMessage = error.message ?: "That voice could not be added."
                            }
                    }
                    val scope = rememberCoroutineScope()
                    val permissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestMultiplePermissions(),
                    ) { grants ->
                        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true || hasMicPermission()
                        if (micGranted) {
                            viewModel.clearError()
                            TranslatorForegroundService.start(this)
                        } else {
                            viewModel.showError("Microphone permission is needed to hear speech.")
                        }
                    }
                    val notificationPermissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission(),
                    ) { }
                    val photoLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.TakePicturePreview(),
                    ) { bitmap ->
                        if (bitmap != null) viewModel.translatePhoto(bitmap)
                    }
                    val cameraPermissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission(),
                    ) { granted ->
                        if (granted) photoLauncher.launch(null) else viewModel.showError("Camera permission is needed to read a photo.")
                    }

                    LaunchedEffect(state.running) {
                        if (state.running) {
                            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } else {
                            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        }
                    }

                    when {
                        !ready -> SetupScreen(setupMessage, setupProgress, setupError)
                        showLanguages -> LanguagesScreen(onBack = { showLanguages = false })
                        showAbout -> AboutScreen(onBack = { showAbout = false })
                        showVoice -> VoiceScreen(
                            selectedId = voiceId,
                            voices = voiceChoices,
                            message = voiceMessage,
                            pendingName = pendingVoice?.suggestedName,
                            onPick = { id ->
                                viewModel.setVoice(id)
                                voiceId = id
                            },
                            onAdd = { voicePicker.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                            onRename = { id, name ->
                                runCatching { viewModel.renameVoice(id, name) }
                                    .onSuccess {
                                        voiceChoices = viewModel.voiceChoices()
                                        voiceMessage = null
                                    }
                                    .onFailure { voiceMessage = it.message }
                            },
                            onDelete = { id ->
                                viewModel.deleteVoice(id)
                                voiceChoices = viewModel.voiceChoices()
                                voiceId = viewModel.currentVoice()
                            },
                            onConfirmName = { name ->
                                val draft = pendingVoice
                                pendingVoice = null
                                if (draft != null) {
                                    scope.launch {
                                        voiceMessage = "Playing a short preview."
                                        runCatching { viewModel.previewAndSave(draft, name) }
                                            .onSuccess {
                                                voiceChoices = viewModel.voiceChoices()
                                                voiceId = viewModel.currentVoice()
                                                voiceMessage = "Voice saved."
                                            }
                                            .onFailure { voiceMessage = it.message ?: "That voice could not be saved." }
                                    }
                                }
                            },
                            onCancelName = { pendingVoice = null },
                            onBack = { showVoice = false },
                        )
                        else -> TranslatorScreen(
                            state = state,
                            onStartStop = {
                                if (state.running) {
                                    TranslatorForegroundService.stop(this)
                                } else if (hasMicPermission()) {
                                    viewModel.clearError()
                                    TranslatorForegroundService.start(this)
                                } else {
                                    permissionLauncher.launch(requiredPermissions())
                                }
                            },
                            onPickMine = viewModel::setMine,
                            onPickTheir = viewModel::setTheirOverride,
                            onCycleMode = viewModel::cycleMode,
                            onTestVoice = { scope.launch { viewModel.testVoice() } },
                            onFixVoice = {},
                            onTranslateText = viewModel::translateTyped,
                            onCamera = {
                                if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                    photoLauncher.launch(null)
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            onReplay = viewModel::replay,
                            onOffline = { showLanguages = true },
                            onVoice = { showVoice = true },
                            onToggleRepeatEnglish = { viewModel.setRepeatEnglish(!state.repeatEnglish) },
                            onAbout = { showAbout = true },
                            onCheckUpdates = { viewModel.checkForUpdates(manual = true) },
                            updateKind = update.kind,
                            updateTitle = update.title,
                            updateNotes = update.notes,
                            updateProgress = update.progress,
                            updateProgressFraction = update.progressFraction,
                            updateFailed = update.failed,
                            updateDownloading = update.downloading,
                            updateBrowserUrl = update.browserUrl,
                            onDownloadUpdate = {
                                if (update.readyApk != null) {
                                    viewModel.installIntent()?.let { startActivity(it) }
                                } else if (!update.downloading) {
                                    if (Build.VERSION.SDK_INT >= 33 &&
                                        ContextCompat.checkSelfPermission(
                                            this,
                                            Manifest.permission.POST_NOTIFICATIONS,
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    viewModel.downloadUpdate()
                                }
                            },
                            onDownloadInBrowser = {
                                val url = update.browserUrl ?: return@TranslatorScreen
                                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)))
                            },
                            onDismissUpdate = viewModel::dismissUpdateDialog,
                            onCancelUpdate = viewModel::cancelUpdateDownload,
                            onHideUpdate = viewModel::hideUpdateDialog,
                            onRetryUpdate = {
                                if (update.browserUrl?.endsWith(".apk") == true &&
                                    Build.VERSION.SDK_INT >= 33 &&
                                    ContextCompat.checkSelfPermission(
                                        this,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                viewModel.retryUpdate()
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDevices()
        viewModel.refreshUpdateDownload()
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requiredPermissions(): Array<String> {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 31) permissions += Manifest.permission.BLUETOOTH_CONNECT
        if (Build.VERSION.SDK_INT >= 33) permissions += Manifest.permission.POST_NOTIFICATIONS
        return permissions.toTypedArray()
    }
}
