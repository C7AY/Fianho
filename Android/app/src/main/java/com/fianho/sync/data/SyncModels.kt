package com.fianho.sync.data

data class AppSettings(
    val targetDirPath: String,
    val pin: String,
    val backgroundSyncEnabled: Boolean,
    val isConfigured: Boolean
)

data class DiscoveredServer(
    val host: String,
    val port: Int
)

data class TrackManifestItem(
    val relativePath: String,
    val size: Long,
    val modTime: Long
)

data class SyncSummary(
    val foundOnServer: Int = 0,
    val alreadySynced: Int = 0,
    val downloaded: Int = 0,
    val failed: Int = 0
)

enum class SyncStatus {
    IDLE,
    DISCOVERING,
    HANDSHAKING,
    SYNCING,
    SUCCESS,
    ERROR
}