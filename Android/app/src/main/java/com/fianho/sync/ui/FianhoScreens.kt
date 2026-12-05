package com.fianho.sync.ui

import android.os.Environment
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fianho.sync.R
import com.fianho.sync.data.SettingsRepository
import com.fianho.sync.data.SyncStatus
import java.io.File

private const val FIANHO_SUBTITLE =
    "Fish & Hook — локальная LAN-синхронизация музыки (Windows → Android)"

@Composable
fun FianhoRoot(
    state: MainUiState,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onSaveSettings: (String, String, Boolean) -> Unit,
    onStartSync: () -> Unit,
    onStopSync: () -> Unit
) {
    if (state.showSettings) {
        SettingsScreen(
            state = state,
            onRequestPermission = onRequestPermission,
            onBack = if (state.settings.isConfigured) onCloseSettings else null,
            onSave = onSaveSettings
        )
    } else {
        MainSyncScreen(
            state = state,
            onRequestPermission = onRequestPermission,
            onOpenSettings = onOpenSettings,
            onStartSync = onStartSync,
            onStopSync = onStopSync
        )
    }
}

@Composable
fun MainSyncScreen(
    state: MainUiState,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onStartSync: () -> Unit,
    onStopSync: () -> Unit
) {
    val isBusy = state.status == SyncStatus.DISCOVERING ||
        state.status == SyncStatus.HANDSHAKING ||
        state.status == SyncStatus.SYNCING

    val logListState = rememberLazyListState()
    LaunchedEffect(state.logs.size) {
        if (state.logs.isNotEmpty()) {
            logListState.animateScrollToItem(state.logs.size - 1)
        }
    }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Шапка с логотипом и полным описанием
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_fianho_logo),
                        contentDescription = "FIANHO",
                        modifier = Modifier.size(44.dp)
                    )
                    Column {
                        Text(
                            text = "FIANHO",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = FIANHO_SUBTITLE,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Настройки",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            if (!state.hasStoragePermission) {
                PermissionWarningCard(onRequestPermission = onRequestPermission)
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = state.statusText,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    Text(
                        text = "Папка: ${state.settings.targetDirPath}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (state.serverAddress != null) {
                        Text(
                            text = "ПК-сервер: ${state.serverAddress}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (isBusy) {
                        if (state.progressTotal > 0) {
                            LinearProgressIndicator(
                                progress = { state.progressCurrent.toFloat() / state.progressTotal.toFloat() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatBadge("Найдено", state.summary.foundOnServer)
                        StatBadge("Есть", state.summary.alreadySynced)
                        StatBadge("Скачано", state.summary.downloaded, highlight = true)
                        StatBadge("Ошибки", state.summary.failed)
                    }
                }
            }

            if (isBusy) {
                Button(
                    onClick = onStopSync,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Остановить")
                }
            } else {
                Button(
                    onClick = onStartSync,
                    enabled = state.hasStoragePermission,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Синхронизировать сейчас", fontWeight = FontWeight.Bold)
                }
            }

            Text(
                text = "Журнал синхронизации",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                if (state.logs.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Нажмите «Синхронизировать сейчас» для поиска ПК в Wi-Fi",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        state = logListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(state.logs) { logLine ->
                            Text(
                                text = logLine,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatBadge(label: String, value: Int, highlight: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PermissionWarningCard(onRequestPermission: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Требуется разрешение на доступ к файлам",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                "Необходимо для записи аудиофайлов в общую папку Music.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Button(onClick = onRequestPermission) {
                Text("Выдать разрешение")
            }
        }
    }
}

@Composable
fun SettingsScreen(
    state: MainUiState,
    onRequestPermission: () -> Unit,
    onBack: (() -> Unit)?,
    onSave: (String, String, Boolean) -> Unit
) {
    var targetDir by remember(state.settings.targetDirPath) {
        mutableStateOf(state.settings.targetDirPath)
    }
    var pin by remember(state.settings.pin) {
        mutableStateOf(state.settings.pin)
    }
    var bgSync by remember(state.settings.backgroundSyncEnabled) {
        mutableStateOf(state.settings.backgroundSyncEnabled)
    }
    var pinVisible by remember { mutableStateOf(false) }
    var showFolderPicker by remember { mutableStateOf(false) }

    Scaffold { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Назад",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.ic_fianho_logo),
                        contentDescription = "FIANHO",
                        modifier = Modifier.size(40.dp)
                    )
                }
                Column {
                    Text(
                        text = "Настройки FIANHO",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = FIANHO_SUBTITLE,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (!state.hasStoragePermission) {
                PermissionWarningCard(onRequestPermission = onRequestPermission)
            }

            OutlinedTextField(
                value = targetDir,
                onValueChange = { targetDir = it },
                label = { Text("Целевая папка для музыки") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showFolderPicker = true },
                    enabled = state.hasStoragePermission,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Folder, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Выбрать папку")
                }

                OutlinedButton(
                    onClick = { targetDir = SettingsRepository.getDefaultMusicDirPath() },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Music по умолч.")
                }
            }

            OutlinedTextField(
                value = pin,
                onValueChange = { pin = it },
                label = { Text("PIN-код с ПК-сервера") },
                singleLine = true,
                visualTransformation = if (pinVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                trailingIcon = {
                    IconButton(onClick = { pinVisible = !pinVisible }) {
                        Icon(
                            if (pinVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Показать/скрыть PIN"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Фоновая автосинхронизация", fontWeight = FontWeight.Medium)
                    Text(
                        "Проверка новых треков по Wi-Fi (WorkManager)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = bgSync,
                    onCheckedChange = { bgSync = it }
                )
            }

            Spacer(Modifier.weight(1f))

            Button(
                onClick = { onSave(targetDir, pin, bgSync) },
                enabled = targetDir.isNotBlank() && pin.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Сохранить настройки", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showFolderPicker) {
        DirectoryBrowserDialog(
            initialPath = targetDir,
            onDismiss = { showFolderPicker = false },
            onSelect = { chosen ->
                targetDir = chosen
                showFolderPicker = false
            }
        )
    }
}

@Composable
private fun DirectoryBrowserDialog(
    initialPath: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val rootDir = remember { Environment.getExternalStorageDirectory() }
    var currentDir by remember {
        mutableStateOf(
            File(initialPath).takeIf { it.exists() && it.isDirectory } ?: rootDir
        )
    }
    val subDirs = remember(currentDir) {
        currentDir.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Выбор папки", style = MaterialTheme.typography.titleMedium)
                Text(
                    currentDir.absolutePath,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            LazyColumn(modifier = Modifier.height(280.dp)) {
                if (currentDir.absolutePath != rootDir.absolutePath && currentDir.parentFile != null) {
                    item {
                        Text(
                            text = ".. (Наверх)",
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { currentDir = currentDir.parentFile!! }
                                .padding(vertical = 10.dp),
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        HorizontalDivider()
                    }
                }
                items(subDirs) { dir ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { currentDir = dir }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(dir.name)
                    }
                    HorizontalDivider()
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSelect(currentDir.absolutePath) }) {
                Text("Выбрать эту")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Отмена")
            }
        }
    )
}