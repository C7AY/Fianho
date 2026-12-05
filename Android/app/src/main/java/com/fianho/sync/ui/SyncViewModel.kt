package com.fianho.sync.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fianho.sync.data.AppSettings
import com.fianho.sync.data.SettingsRepository
import com.fianho.sync.data.SyncStatus
import com.fianho.sync.data.SyncSummary
import com.fianho.sync.sync.MusicSyncEngine
import com.fianho.sync.worker.SyncWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class MainUiState(
    val settings: AppSettings,
    val showSettings: Boolean,
    val hasStoragePermission: Boolean,
    val status: SyncStatus = SyncStatus.IDLE,
    val statusText: String = "Готов к синхронизации",
    val serverAddress: String? = null,
    val progressCurrent: Int = 0,
    val progressTotal: Int = 0,
    val summary: SyncSummary = SyncSummary(),
    val logs: List<String> = emptyList()
)

class SyncViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val syncEngine = MusicSyncEngine(application, settingsRepo)
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    private var syncJob: Job? = null

    private val _uiState = MutableStateFlow(
        settingsRepo.getSettings().let { cfg ->
            MainUiState(
                settings = cfg,
                showSettings = !cfg.isConfigured,
                hasStoragePermission = MusicSyncEngine.hasStoragePermission(application)
            )
        }
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        if (_uiState.value.settings.isConfigured && _uiState.value.settings.backgroundSyncEnabled) {
            SyncWorker.schedule(getApplication())
        }
    }

    fun refreshPermission() {
        val granted = MusicSyncEngine.hasStoragePermission(getApplication())
        _uiState.update { it.copy(hasStoragePermission = granted) }
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettings = true) }
    }

    fun closeSettingsIfConfigured() {
        if (_uiState.value.settings.isConfigured) {
            _uiState.update { it.copy(showSettings = false) }
        }
    }

    fun saveSettings(targetDir: String, pin: String, backgroundSyncEnabled: Boolean) {
        val cleanDir = targetDir.trim().ifEmpty { SettingsRepository.getDefaultMusicDirPath() }
        settingsRepo.saveSettings(cleanDir, pin, backgroundSyncEnabled)
        val updated = settingsRepo.getSettings()

        if (backgroundSyncEnabled) {
            SyncWorker.schedule(getApplication())
        } else {
            SyncWorker.cancel(getApplication())
        }

        _uiState.update {
            it.copy(
                settings = updated,
                showSettings = false
            )
        }
        appendLog("Настройки сохранены. Папка: ${updated.targetDirPath}")
    }

    fun startSync() {
        if (syncJob?.isActive == true) return

        _uiState.update {
            it.copy(
                logs = emptyList(),
                progressCurrent = 0,
                progressTotal = 0,
                summary = SyncSummary(),
                serverAddress = null
            )
        }

        syncJob = viewModelScope.launch {
            try {
                val result = syncEngine.sync(
                    onStatus = { status, text ->
                        _uiState.update { it.copy(status = status, statusText = text) }
                    },
                    onProgress = { current, total ->
                        _uiState.update { it.copy(progressCurrent = current, progressTotal = total) }
                    },
                    onLog = { message ->
                        appendLog(message)
                    }
                )
                _uiState.update {
                    it.copy(
                        summary = result.summary,
                        serverAddress = result.serverAddress
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(
                        status = SyncStatus.IDLE,
                        statusText = "Синхронизация остановлена пользователем"
                    )
                }
            }
        }
    }

    fun stopSync() {
        syncJob?.cancel()
    }

    private fun appendLog(line: String) {
        val ts = timeFormat.format(Date())
        _uiState.update { state ->
            state.copy(logs = state.logs + "[$ts] $line")
        }
    }
}