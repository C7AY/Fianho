package com.fianho.sync.network

import com.fianho.sync.data.DiscoveredServer
import com.fianho.sync.data.TrackManifestItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

class FianhoApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun handshake(server: DiscoveredServer, pin: String): String = withContext(Dispatchers.IO) {
        val url = baseUrlBuilder(server)
            .addPathSegment("handshake")
            .build()

        val bodyJson = JSONObject().apply {
            put("pin", pin)
        }.toString()

        val request = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val errMsg = try {
                    JSONObject(raw).optString("error", "HTTP ${response.code}")
                } catch (_: Exception) {
                    "HTTP ${response.code}"
                }
                throw IOException("Ошибка handshake: $errMsg")
            }

            val token = JSONObject(raw).optString("token")
            if (token.isBlank()) {
                throw IOException("Сервер не вернул токен авторизации")
            }
            token
        }
    }

    suspend fun fetchManifest(server: DiscoveredServer, token: String): List<TrackManifestItem> =
        withContext(Dispatchers.IO) {
            val url = baseUrlBuilder(server)
                .addPathSegment("manifest")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("Ошибка получения манифеста: HTTP ${response.code}")
                }

                val array = JSONArray(raw)
                val list = ArrayList<TrackManifestItem>(array.length())
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val relPath = obj.optString("relative_path")
                    if (relPath.isNotBlank()) {
                        list.add(
                            TrackManifestItem(
                                relativePath = relPath,
                                size = obj.optLong("size", -1L),
                                modTime = obj.optLong("mod_time", 0L)
                            )
                        )
                    }
                }
                list
            }
        }

    suspend fun downloadFile(
        server: DiscoveredServer,
        token: String,
        relativePath: String,
        tmpFile: File
    ) = withContext(Dispatchers.IO) {
        val url = baseUrlBuilder(server)
            .addPathSegment("file")
            .addQueryParameter("path", relativePath)
            .build()

        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} при скачивании $relativePath")
            }
            val body = response.body ?: throw IOException("Пустой ответ сервера для $relativePath")

            body.byteStream().use { input ->
                FileOutputStream(tmpFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
        }
    }

    private fun baseUrlBuilder(server: DiscoveredServer): HttpUrl.Builder {
        return HttpUrl.Builder()
            .scheme("http")
            .host(server.host)
            .port(server.port)
    }
}