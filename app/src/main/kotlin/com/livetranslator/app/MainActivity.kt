package com.livetranslator.app

import android.Manifest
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.livetranslator.app.service.TranslatorForegroundService
import com.livetranslator.app.ui.TranslatorScreen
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

                    TranslatorScreen(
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
                        onCycleMode = viewModel::cycleMode,
                        onTestVoice = { scope.launch { viewModel.testVoice() } },
                        onFixVoice = {
                            runCatching { startActivity(viewModel.voiceInstallIntent()) }
                        },
                        onTranslateText = viewModel::translateTyped,
                        onCamera = {
                            if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                                photoLauncher.launch(null)
                            } else {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        onReplay = viewModel::replay,
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshDevices()
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requiredPermissions(): Array<String> {
        val permissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
        permissions += Manifest.permission.BLUETOOTH_CONNECT
        if (Build.VERSION.SDK_INT >= 33) {
            permissions += Manifest.permission.POST_NOTIFICATIONS
        }
        return permissions.toTypedArray()
    }
}
