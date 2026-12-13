package com.lucid.player

import android.content.ContentResolver
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class LyricLine(val timeMs: Long, val text: String)

data class LyricsDocument(
    val lines: List<LyricLine>,
    val isSynced: Boolean
) {
    fun lineAt(positionMs: Int): Int {
        if (!isSynced || lines.isEmpty()) return -1
        var low = 0
        var high = lines.lastIndex
        var result = -1
        while (low <= high) {
            val middle = (low + high) ushr 1
            if (lines[middle].timeMs <= positionMs.toLong()) {
                result = middle
                low = middle + 1
            } else {
                high = middle - 1
            }
        }
        return result
    }

    companion object {
        fun parse(text: String): LyricsDocument {
            val offset = Regex("""\[offset:([+-]?\d+)]""", RegexOption.IGNORE_CASE)
                .find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val timestamp = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
            val parsed = ArrayList<LyricLine>()

            for (rawLine in text.lineSequence()) {
                val matches = timestamp.findAll(rawLine).toList()
                if (matches.isEmpty()) continue
                val lyric = rawLine.substring(matches.last().range.last + 1).trim()
                if (lyric.isEmpty()) continue
                for (match in matches) {
                    val minutes = match.groupValues[1].toLongOrNull() ?: continue
                    val seconds = match.groupValues[2].toLongOrNull() ?: continue
                    val fraction = match.groupValues[3]
                    val fractionMs = when (fraction.length) {
                        1 -> fraction.toLong() * 100
                        2 -> fraction.toLong() * 10
                        3 -> fraction.toLong()
                        else -> 0L
                    }
                    val time = (minutes * 60_000L + seconds * 1_000L + fractionMs + offset)
                        .coerceAtLeast(0L)
                    parsed.add(LyricLine(time, lyric))
                }
            }

            if (parsed.isNotEmpty()) {
                return LyricsDocument(parsed.sortedBy { it.timeMs }, true)
            }

            val plain = text.trim()
            return LyricsDocument(
                if (plain.isEmpty()) emptyList()
                else plain.lineSequence().map { LyricLine(0L, it) }.toList(),
                false
            )
        }
    }
}

class LyricsRepository(private val resolver: ContentResolver, filesDir: File) {
    private val directory = File(filesDir, "lyrics").apply { mkdirs() }

    fun read(songId: Long): LyricsDocument? =
        readFile(file(songId, "manual.lrc"))
            ?: readFile(file(songId, "manual.txt"))
            ?: readFile(file(songId, "cache.lrc"))
            ?: readFile(file(songId, "cache.txt"))

    fun importFile(songId: Long, uri: Uri): LyricsDocument {
        val text = resolver.openInputStream(uri)?.use { input ->
            val output = StringBuilder()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                total += count
                if (total > MAX_FILE_BYTES) throw IOException("Lyrics file exceeds 1 MB")
                output.append(String(buffer, 0, count, Charsets.UTF_8))
            }
            output.toString()
        } ?: throw IOException("Unable to open the selected lyrics file")

        val document = LyricsDocument.parse(text)
        if (document.lines.isEmpty()) throw IOException("No lyrics found in the selected file")
        val extension = if (document.isSynced) "lrc" else "txt"
        file(songId, "manual.$extension").writeText(text, Charsets.UTF_8)
        file(songId, "manual.${if (extension == "lrc") "txt" else "lrc"}").delete()
        return document
    }

    fun fetchOnline(song: Song): LyricsDocument? {
        val query = listOf(
            "artist_name" to song.artist,
            "track_name" to song.title,
            "album_name" to song.album,
            "duration" to (song.durationMs / 1_000L).coerceAtLeast(1L).toString()
        ).joinToString("&") { (key, value) ->
            "$key=${URLEncoder.encode(value, Charsets.UTF_8.name())}"
        }
        val connection = URL("https://lrclib.net/api/get?$query").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = READ_TIMEOUT_MS
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "LucidPlayer/2.0 (Android)")

            if (connection.responseCode == HttpURLConnection.HTTP_NOT_FOUND) return null
            if (connection.responseCode !in 200..299) {
                throw IOException("Lyrics service returned HTTP ${connection.responseCode}")
            }

            fun searchOnline(query: String): LyricsDocument? {
                val url = URL("https://lrclib.net/api/search?q=${URLEncoder.encode(query, Charsets.UTF_8.name())}")
                val connection = url.openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "GET"
                    connection.connectTimeout = CONNECT_TIMEOUT_MS
                    connection.readTimeout = READ_TIMEOUT_MS
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("User-Agent", "LucidPlayer/2.0 (Android)")
                    if (connection.responseCode !in 200..299) {
                        throw IOException("Lyrics service returned HTTP ${connection.responseCode}")
                    }
                    val array = JSONArray(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                    for (index in 0 until array.length()) {
                        val item = array.optJSONObject(index) ?: continue
                        val lyrics = item.optString("syncedLyrics")
                            .takeUnless { it.isBlank() || it == "null" }
                            ?: item.optString("plainLyrics").takeUnless { it.isBlank() || it == "null" }
                            ?: continue
                        val document = LyricsDocument.parse(lyrics)
                        if (document.lines.isNotEmpty()) return document
                    }
                    return null
                } finally {
                    connection.disconnect()
                }
            }

            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val response = JSONObject(json)
            val lyrics = response.optString("syncedLyrics").takeUnless { it.isBlank() || it == "null" }
                ?: response.optString("plainLyrics").takeUnless { it.isBlank() || it == "null" }
                ?: return null
            return LyricsDocument.parse(lyrics).takeIf { it.lines.isNotEmpty() }
        } finally {
            connection.disconnect()
        }
    }

    fun cache(songId: Long, document: LyricsDocument) {
        val ext = if (document.isSynced) "lrc" else "txt"
        val text = if (document.isSynced) document.lines.asLrc()
        else document.lines.joinToString("\n") { it.text }
        file(songId, "cache.$ext").writeText(text, Charsets.UTF_8)
        file(songId, "cache.${if (ext == "lrc") "txt" else "lrc"}").delete()
    }

    private fun readFile(file: File): LyricsDocument? {
        if (!file.isFile) return null
        val document = LyricsDocument.parse(file.readText(Charsets.UTF_8))
        return document.takeIf { it.lines.isNotEmpty() }
    }

    private fun file(songId: Long, suffix: String) = File(directory, "$songId.$suffix")

    private fun List<LyricLine>.asLrc(): String = joinToString("\n") { line ->
        val minutes = line.timeMs / 60_000L
        val seconds = (line.timeMs / 1_000L) % 60L
        val centiseconds = (line.timeMs % 1_000L) / 10L
        "[%02d:%02d.%02d]%s".format(minutes, seconds, centiseconds, line.text)
    }

    companion object {
        private const val MAX_FILE_BYTES = 1_048_576
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val READ_TIMEOUT_MS = 8_000
    }
}
