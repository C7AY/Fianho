package com.fianho.sync.sync

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat
import com.fianho.sync.data.SettingsRepository
import com.fianho.sync.data.SyncStatus
import com.fianho.sync.data.SyncSummary
import com.fianho.sync.network.FianhoApiClient
import com.fianho.sync.network.LanDiscovery
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

class MusicSyncEngine(
    private val context: Context,
    private val settingsRepository: SettingsRepository = SettingsRepository(context),
    private val lanDiscovery: LanDiscovery = LanDiscovery(context),
    private val apiClient: FianhoApiClient = FianhoApiClient()
) {

    data class SyncResult(
        val success: Boolean,
        val summary: SyncSummary,
        val serverAddress: String? = null,
        val errorMessage: String? = null
    )

    suspend fun sync(
        onStatus: (SyncStatus, String) -> Unit = { _, _ -> },
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
        onLog: (String) -> Unit = {}
    ): SyncResult {
        if (!hasStoragePermission(context)) {
            val msg = "Нет разрешения на запись в память устройства."
            onLog(msg)
            onStatus(SyncStatus.ERROR, msg)
            return SyncResult(success = false, summary = SyncSummary(), errorMessage = msg)
        }

        val settings = settingsRepository.getSettings()
        if (settings.pin.isBlank()) {
            val msg = "Не задан PIN-код в настройках."
            onLog(msg)
            onStatus(SyncStatus.ERROR, msg)
            return SyncResult(success = false, summary = SyncSummary(), errorMessage = msg)
        }

        val targetRoot = File(settings.targetDirPath)
        if (!targetRoot.exists() && !targetRoot.mkdirs()) {
            val msg = "Не удалось создать целевую папку: ${targetRoot.absolutePath}"
            onLog(msg)
            onStatus(SyncStatus.ERROR, msg)
            return SyncResult(success = false, summary = SyncSummary(), errorMessage = msg)
        }

        // 1. Поиск сервера по UDP 9999
        onStatus(SyncStatus.DISCOVERING, "Поиск ПК в Wi-Fi сети (UDP :9999)...")
        onLog("Слушаем UDP-порт 9999 для поиска сервера FIANHO...")

        val server = lanDiscovery.discoverServer()
        if (server == null) {
            val msg = "ПК-сервер не найден в локальной сети. Проверьте Wi-Fi и запуск fianho.exe."
            onLog(msg)
            onStatus(SyncStatus.ERROR, msg)
            return SyncResult(success = false, summary = SyncSummary(), errorMessage = msg)
        }

        val serverAddr = "${server.host}:${server.port}"
        onLog("Найден сервер: $serverAddr")

        // 2. Handshake по PIN
        onStatus(SyncStatus.HANDSHAKING, "Подключение к $serverAddr...")
        val token = try {
            apiClient.handshake(server, settings.pin)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message ?: "Ошибка авторизации"
            onLog(msg)
            onStatus(SyncStatus.ERROR, msg)
            return SyncResult(success = false, summary = SyncSummary(), serverAddress = serverAddr, errorMessage = msg)
        }
        onLog("Handshake успешен.")

        // 3. Получение манифеста
        onStatus(SyncStatus.SYNCING, "Получение списка треков...")
        val manifest = try {
            apiClient.fetchManifest(server, token)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.message ?: "Ошибка чтения манифеста"
            onLog(msg)
            onStatus(SyncStatus.ERROR, msg)
            return SyncResult(success = false, summary = SyncSummary(), serverAddress = serverAddr, errorMessage = msg)
        }

        onLog("Найдено аудиофайлов на ПК: ${manifest.size}")

        val rootCanonical = withContext(Dispatchers.IO) { targetRoot.canonicalFile }
        val rootPrefix = rootCanonical.path.let {
            if (it.endsWith(File.separator)) it else it + File.separator
        }

        var alreadySynced = 0
        var downloaded = 0
        var failed = 0
        val downloadedPaths = mutableListOf<String>()
        val total = manifest.size

        for ((index, item) in manifest.withIndex()) {
            currentCoroutineContext().ensureActive()
            onProgress(index + 1, total)

            val safeRelative = item.relativePath.replace('/', File.separatorChar)
            val destFile = withContext(Dispatchers.IO) { File(rootCanonical, safeRelative).canonicalFile }

            if (!destFile.path.startsWith(rootPrefix)) {
                failed++
                onLog("Пропущен небезопасный путь: ${item.relativePath}")
                continue
            }

            if (destFile.exists() && destFile.length() == item.size) {
                alreadySynced++
                continue
            }

            val parentDir = destFile.parentFile
            if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
                failed++
                onLog("Ошибка создания папки для: ${item.relativePath}")
                continue
            }

            val tmpFile = File(parentDir, "${destFile.name}.tmp")
            if (tmpFile.exists()) {
                tmpFile.delete()
            }

            onStatus(SyncStatus.SYNCING, "Загрузка (${index + 1}/$total): ${destFile.name}")
            onLog("Скачивание: ${item.relativePath} (${formatBytes(item.size)})")

            try {
                apiClient.downloadFile(server, token, item.relativePath, tmpFile)

                if (tmpFile.length() != item.size) {
                    throw IOException(
                        "Несовпадение размера: ожидалось ${item.size}, получено ${tmpFile.length()}"
                    )
                }

                if (destFile.exists() && !destFile.delete()) {
                    throw IOException("Не удалось заменить существующий файл ${destFile.name}")
                }
                if (!tmpFile.renameTo(destFile)) {
                    throw IOException("Не удалось переименовать .tmp в ${destFile.name}")
                }

                downloaded++
                downloadedPaths.add(destFile.absolutePath)
            } catch (e: CancellationException) {
                if (tmpFile.exists()) tmpFile.delete()
                onLog("Синхронизация прервана, временный файл удален: ${tmpFile.name}")
                throw e
            } catch (e: Exception) {
                if (tmpFile.exists()) tmpFile.delete()
                failed++
                onLog("Ошибка [${item.relativePath}]: ${e.message}")
            }
        }

        // 4. Индексация новых файлов в MediaStore
        if (downloadedPaths.isNotEmpty()) {
            onLog("Обновление медиатеки Android (${downloadedPaths.size} файлов)...")
            MediaScannerConnection.scanFile(
                context.applicationContext,
                downloadedPaths.toTypedArray(),
                null,
                null
            )
        }

        val summary = SyncSummary(
            foundOnServer = total,
            alreadySynced = alreadySynced,
            downloaded = downloaded,
            failed = failed
        )

        val doneMsg = "Готово. Найдено: $total, уже было: $alreadySynced, скачано: $downloaded, ошибок: $failed"
        onLog(doneMsg)
        onStatus(if (failed == 0) SyncStatus.SUCCESS else SyncStatus.ERROR, doneMsg)

        return SyncResult(
            success = failed == 0,
            summary = summary,
            serverAddress = serverAddr
        )
    }

    companion object {
        fun hasStoragePermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                val read = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ) == PackageManager.PERMISSION_GRANTED
                val write = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE
                    ) == PackageManager.PERMISSION_GRANTED
                } else true
                read && write
            }
        }

        private fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes Б"
            val kb = bytes / 1024.0
            if (kb < 1024) return "%.1f КБ".format(kb)
            val mb = kb / 1024.0
            return "%.2f МБ".format(mb)
        }
    }
}