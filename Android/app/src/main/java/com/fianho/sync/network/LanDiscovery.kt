package com.fianho.sync.network

import android.content.Context
import android.net.wifi.WifiManager
import com.fianho.sync.data.DiscoveredServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException

class LanDiscovery(private val context: Context) {

    suspend fun discoverServer(timeoutMs: Long = 12_000L): DiscoveredServer? = withContext(Dispatchers.IO) {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = wifiManager?.createMulticastLock("fianho_discovery_lock")?.apply {
            setReferenceCounted(true)
            acquire()
        }

        var socket: DatagramSocket? = null
        try {
            socket = DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 3500
                bind(InetSocketAddress(UDP_PORT))
            }

            val buffer = ByteArray(2048)
            val deadline = System.currentTimeMillis() + timeoutMs

            while (currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
                val packet = DatagramPacket(buffer, buffer.size)
                try {
                    socket.receive(packet)
                    val payload = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                    val json = JSONObject(payload)
                    if (json.optString("service") == EXPECTED_SERVICE) {
                        val port = json.optInt("http_port", 8080)
                        val host = packet.address.hostAddress?.substringBefore('%')
                        if (!host.isNullOrBlank() && port in 1..65535) {
                            return@withContext DiscoveredServer(host = host, port = port)
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    // Ждем следующий 3-секундный UDP-маяк до истечения timeoutMs
                } catch (_: Exception) {
                    // Игнорируем посторонние UDP-пакеты на порту
                }
            }
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
            try {
                if (multicastLock?.isHeld == true) {
                    multicastLock.release()
                }
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        private const val UDP_PORT = 9999
        private const val EXPECTED_SERVICE = "lan_music_sync"
    }
}