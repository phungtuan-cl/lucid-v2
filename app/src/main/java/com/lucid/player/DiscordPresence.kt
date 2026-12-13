package com.lucid.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

data class DiscordSettings(
    val enabled: Boolean = false,
    val host: String = "",
    val token: String = "",
    val statusLine: String = "artist",
    val showProgress: Boolean = true,
    val showArtwork: Boolean = false,
    val showArtistBadge: Boolean = false,
    val showWhenPaused: Boolean = true
)

class DiscordSettingsStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences("discord_rpc", Context.MODE_PRIVATE)

    fun read(): DiscordSettings = DiscordSettings(
        enabled = preferences.getBoolean("enabled", false),
        host = preferences.getString("host", "").orEmpty(),
        token = preferences.getString("token", "").orEmpty(),
        statusLine = preferences.getString("status_line", "artist").orEmpty(),
        showProgress = preferences.getBoolean("show_progress", true),
        showArtwork = preferences.getBoolean("show_artwork", false),
        showArtistBadge = preferences.getBoolean("show_artist_badge", false),
        showWhenPaused = preferences.getBoolean("show_when_paused", true)
    )

    fun save(settings: DiscordSettings) {
        preferences.edit()
            .putBoolean("enabled", settings.enabled)
            .putString("host", settings.host)
            .putString("token", settings.token)
            .putString("status_line", settings.statusLine)
            .putBoolean("show_progress", settings.showProgress)
            .putBoolean("show_artwork", settings.showArtwork)
            .putBoolean("show_artist_badge", settings.showArtistBadge)
            .putBoolean("show_when_paused", settings.showWhenPaused)
            .apply()
    }
}

object DiscordPresenceClient {
    private const val TAG = "DiscordPresence"
    private const val PORT = 46_321
    private const val TIMEOUT_MS = 2_500
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var lastSignature = ""

    fun publish(
        settings: DiscordSettings,
        song: Song?,
        isActive: Boolean,
        isPlaying: Boolean,
        positionMs: Int,
        durationMs: Int
    ) {
        if (settings.host.isBlank() || settings.token.isBlank()) return
        if (!isValidHost(settings.host)) {
            Log.w(TAG, "Discord companion host must be a private IPv4 address")
            return
        }

        val event = when {
            !settings.enabled || !isActive || song == null -> "stopped"
            isPlaying -> "playing"
            else -> "paused"
        }
        val safePosition = positionMs.coerceAtLeast(0)
        val signature = listOf(
            settings.host, settings.token.hashCode(), event,
            song?.id, settings.statusLine, settings.showProgress,
            settings.showArtwork, settings.showArtistBadge, settings.showWhenPaused,
            safePosition / 3_000
        ).joinToString("|")
        synchronized(this) {
            if (signature == lastSignature) return
            lastSignature = signature
        }

        val payload = JSONObject()
            .put("event", event)
            .put("enabled", settings.enabled)
            .put("title", song?.title.orEmpty())
            .put("artist", song?.artist.orEmpty())
            .put("album", song?.album.orEmpty())
            .put("position_ms", safePosition)
            .put("duration_ms", durationMs.coerceAtLeast(0))
            .put("status_line", settings.statusLine)
            .put("show_progress", settings.showProgress)
            .put("show_artwork", settings.showArtwork)
            .put("show_artist_badge", settings.showArtistBadge)
            .put("show_when_paused", settings.showWhenPaused)

        worker.execute {
            try {
                val response = request(settings, "POST", "/activity", payload.toString())
                if (response.first !in 200..299) {
                    Log.w(TAG, "Discord companion returned HTTP ${response.first}")
                    clearFailedSignature(signature)
                }
            } catch (error: IOException) {
                Log.w(TAG, "Unable to reach Discord companion", error)
                clearFailedSignature(signature)
            }
        }
    }

    fun testConnection(settings: DiscordSettings, callback: (Boolean, String) -> Unit) {
        worker.execute {
            val result = try {
                if (!isValidHost(settings.host)) {
                    false to "Enter the companion's private IPv4 address"
                } else {
                    val (status, body) = request(settings, "GET", "/health")
                    if (status !in 200..299) {
                        false to JSONObject(body).optString("error", "HTTP $status")
                    } else {
                        val json = JSONObject(body)
                        if (json.optBoolean("discord_connected")) {
                            true to "Connected to Discord"
                        } else {
                            false to "Companion is running, but Discord desktop is not connected"
                        }
                    }
                }
            } catch (error: Exception) {
                false to (error.message ?: "Connection failed")
            }
            main.post { callback(result.first, result.second) }
        }
    }

    private fun request(
        settings: DiscordSettings,
        method: String,
        path: String,
        body: String? = null
    ): Pair<Int, String> {
        val connection = URL("http://${settings.host}:$PORT$path")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Authorization", "Bearer ${settings.token}")
            connection.setRequestProperty("Accept", "application/json")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val response = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return status to response
        } finally {
            connection.disconnect()
        }
    }

    fun isValidHost(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        return octets[0] == 10 ||
            (octets[0] == 172 && octets[1] in 16..31) ||
            (octets[0] == 192 && octets[1] == 168)
    }

    private fun clearFailedSignature(signature: String) {
        synchronized(this) {
            if (lastSignature == signature) lastSignature = ""
        }
    }
}
