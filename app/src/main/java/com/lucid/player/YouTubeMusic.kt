package com.lucid.player

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class YouTubePlaylist(
    val id: String,
    val title: String,
    val itemCount: Int
)

data class YouTubeTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val playlistId: String
)

data class YouTubePlaylistSnapshot(
    val playlist: YouTubePlaylist,
    val tracks: List<YouTubeTrack>
)

class YouTubeMusicStore(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences("youtube_music", Context.MODE_PRIVATE)

    fun playlists(): List<YouTubePlaylist> {
        val data = preferences.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        val array = JSONArray(data)
        return (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { obj ->
                YouTubePlaylist(
                    id = obj.optString("id"),
                    title = obj.optString("title"),
                    itemCount = obj.optInt("itemCount")
                )
            }
        }
    }

    fun tracks(playlistId: String): List<YouTubeTrack> {
        val data = preferences.getString(trackKey(playlistId), null) ?: return emptyList()
        val array = JSONArray(data)
        return (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { obj ->
                YouTubeTrack(
                    videoId = obj.optString("videoId"),
                    title = obj.optString("title"),
                    artist = obj.optString("artist"),
                    playlistId = playlistId
                )
            }
        }
    }

    fun save(snapshots: List<YouTubePlaylistSnapshot>) {
        val editor = preferences.edit()
        val playlistJson = JSONArray()
        snapshots.forEach { snapshot ->
            playlistJson.put(
                JSONObject()
                    .put("id", snapshot.playlist.id)
                    .put("title", snapshot.playlist.title)
                    .put("itemCount", snapshot.tracks.size)
            )
            val tracksJson = JSONArray()
            snapshot.tracks.forEach { track ->
                tracksJson.put(
                    JSONObject()
                        .put("videoId", track.videoId)
                        .put("title", track.title)
                        .put("artist", track.artist)
                )
            }
            editor.putString(trackKey(snapshot.playlist.id), tracksJson.toString())
        }
        val activeIds = snapshots.mapTo(HashSet()) { it.playlist.id }
        playlists().filterNot { it.id in activeIds }.forEach {
            editor.remove(trackKey(it.id))
        }
        editor.putString(KEY_PLAYLISTS, playlistJson.toString()).apply()
    }

    private fun trackKey(playlistId: String) = "tracks_$playlistId"

    companion object {
        private const val KEY_PLAYLISTS = "playlists"
    }
}

class YouTubeMusicRepository {
    fun syncPlaylists(accessToken: String): List<YouTubePlaylistSnapshot> {
        val playlists = ArrayList<YouTubePlaylist>()
        var pageToken: String? = null
        do {
            val params = linkedMapOf(
                "part" to "snippet,contentDetails",
                "mine" to "true",
                "maxResults" to "50"
            )
            if (pageToken != null) params["pageToken"] = pageToken
            val response = getJson("playlists", accessToken, params)
            val items = response.optJSONArray("items") ?: JSONArray()
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val snippet = item.optJSONObject("snippet") ?: continue
                val id = item.optString("id")
                if (id.isBlank()) continue
                playlists.add(
                    YouTubePlaylist(
                        id = id,
                        title = snippet.optString("title"),
                        itemCount = item.optJSONObject("contentDetails")?.optInt("itemCount") ?: 0
                    )
                )
            }
            pageToken = response.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while (pageToken != null)

        return playlists.map { playlist ->
            val tracks = getPlaylistTracks(accessToken, playlist.id)
            YouTubePlaylistSnapshot(playlist.copy(itemCount = tracks.size), tracks)
        }
    }

    private fun getPlaylistTracks(accessToken: String, playlistId: String): List<YouTubeTrack> {
        val tracks = ArrayList<YouTubeTrack>()
        var pageToken: String? = null
        do {
            val params = linkedMapOf(
                "part" to "snippet,contentDetails",
                "playlistId" to playlistId,
                "maxResults" to "50"
            )
            if (pageToken != null) params["pageToken"] = pageToken
            val response = getJson("playlistItems", accessToken, params)
            val items = response.optJSONArray("items") ?: JSONArray()
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val snippet = item.optJSONObject("snippet") ?: continue
                val resource = snippet.optJSONObject("resourceId") ?: continue
                val videoId = resource.optString("videoId")
                val title = snippet.optString("title")
                if (videoId.isBlank() || title.isBlank() || title == "Deleted video" || title == "Private video") {
                    continue
                }
                tracks.add(
                    YouTubeTrack(
                        videoId = videoId,
                        title = title,
                        artist = snippet.optString("videoOwnerChannelTitle")
                            .ifBlank { snippet.optString("channelTitle") },
                        playlistId = playlistId
                    )
                )
            }
            pageToken = response.optString("nextPageToken").takeIf { it.isNotBlank() }
        } while (pageToken != null)
        return tracks
    }

    private fun getJson(
        endpoint: String,
        accessToken: String,
        params: Map<String, String>
    ): JSONObject {
        val query = params.entries.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        val connection = URL("$YOUTUBE_API/$endpoint?$query").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            connection.setRequestProperty("Accept", "application/json")
            val status = connection.responseCode
            val body = (if (status in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (status !in 200..299) {
                val error = runCatching {
                    JSONObject(body).optJSONObject("error")
                }.getOrNull()
                val message = error?.optString("message").orEmpty()
                val reason = error?.optJSONArray("errors")
                    ?.optJSONObject(0)
                    ?.optString("reason")
                    .orEmpty()
                throw YouTubeApiException(status, reason, message)
            }
            return JSONObject(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    companion object {
        const val YOUTUBE_READONLY_SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
        private const val YOUTUBE_API = "https://www.googleapis.com/youtube/v3"
        private const val TIMEOUT_MS = 15_000
    }
}

class YouTubeApiException(
    val httpStatus: Int,
    val reason: String,
    val detail: String
) : IOException(detail.ifBlank { "YouTube Data API request failed" })
