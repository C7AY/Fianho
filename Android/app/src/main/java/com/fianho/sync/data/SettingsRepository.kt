package com.fianho.sync.data

import android.content.Context
import android.os.Environment

class SettingsRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSettings(): AppSettings {
        val defaultDir = getDefaultMusicDirPath()
        return AppSettings(
            targetDirPath = prefs.getString(KEY_TARGET_DIR, defaultDir) ?: defaultDir,
            pin = prefs.getString(KEY_PIN, "1234") ?: "1234",
            backgroundSyncEnabled = prefs.getBoolean(KEY_BG_SYNC, true),
            isConfigured = prefs.getBoolean(KEY_CONFIGURED, false)
        )
    }

    fun saveSettings(targetDirPath: String, pin: String, backgroundSyncEnabled: Boolean) {
        prefs.edit()
            .putString(KEY_TARGET_DIR, targetDirPath.trim())
            .putString(KEY_PIN, pin.trim())
            .putBoolean(KEY_BG_SYNC, backgroundSyncEnabled)
            .putBoolean(KEY_CONFIGURED, true)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "fianho_prefs"
        private const val KEY_TARGET_DIR = "target_dir_path"
        private const val KEY_PIN = "pin"
        private const val KEY_BG_SYNC = "background_sync_enabled"
        private const val KEY_CONFIGURED = "is_configured"

        fun getDefaultMusicDirPath(): String {
            return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                ?.absolutePath
                ?: "/storage/emulated/0/Music"
        }
    }
}