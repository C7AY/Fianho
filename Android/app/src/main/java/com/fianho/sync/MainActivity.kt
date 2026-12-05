package com.fianho.sync

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fianho.sync.ui.FianhoRoot
import com.fianho.sync.ui.SyncViewModel

private val FianhoAccent = Color(0xFF6CCCE8)
private val FianhoOnAccent = Color(0xFF09222C)

private val FianhoDarkColorScheme = darkColorScheme(
    primary = FianhoAccent,
    onPrimary = FianhoOnAccent,
    primaryContainer = Color(0xFF1A3A47),
    onPrimaryContainer = Color(0xFFC8F0FC),
    secondary = FianhoAccent,
    onSecondary = FianhoOnAccent,
    background = Color(0xFF121212),
    onBackground = Color(0xFFF2F5F7),
    surface = Color(0xFF1E1E1E),
    onSurface = Color(0xFFF2F5F7),
    surfaceVariant = Color(0xFF262626),
    onSurfaceVariant = Color(0xFF9BA3A9),
    outline = Color(0xFF383838)
)

@Composable
fun FianhoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FianhoDarkColorScheme,
        content = content
    )
}

class MainActivity : ComponentActivity() {

    private val viewModel: SyncViewModel by viewModels()

    private val legacyStorageLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#121212")),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.parseColor("#121212"))
        )
        super.onCreate(savedInstanceState)

        setContent {
            FianhoTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    val state by viewModel.uiState.collectAsStateWithLifecycle()
                    val lifecycleOwner = LocalLifecycleOwner.current

                    DisposableEffect(lifecycleOwner) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_RESUME) {
                                viewModel.refreshPermission()
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                        }
                    }

                    FianhoRoot(
                        state = state,
                        onRequestPermission = { requestStorageAccess() },
                        onOpenSettings = { viewModel.openSettings() },
                        onCloseSettings = { viewModel.closeSettingsIfConfigured() },
                        onSaveSettings = { dir, pin, bgSync ->
                            viewModel.saveSettings(dir, pin, bgSync)
                        },
                        onStartSync = { viewModel.startSync() },
                        onStopSync = { viewModel.stopSync() }
                    )
                }
            }
        }
    }

    private fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                val intent = Intent(
                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            val perms = buildList {
                add(Manifest.permission.READ_EXTERNAL_STORAGE)
                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                    add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                }
            }.toTypedArray()
            legacyStorageLauncher.launch(perms)
        }
    }
}