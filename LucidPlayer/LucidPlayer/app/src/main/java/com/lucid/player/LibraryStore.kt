package com.lucid.player

import android.content.Context

class Playlist(val id: Long, val name: String)

/** Lưu yêu thích, đã phát gần đây, danh sách phát và cài đặt quét nhạc. */
class LibraryStore(ctx: Context) {

    private val p = ctx.applicationContext.getSharedPreferences("library", Context.MODE_PRIVATE)

    var filterShort: Boolean
        get() = p.getBoolean("filterShort", true)
        set(v) {
            p.edit().putBoolean("filterShort", v).apply()
        }

    var excludedFolders: Set<String>
        get() = HashSet<String>(p.getStringSet("excluded", emptySet<String>()) ?: emptySet<String>())
        set(v) {
            p.edit().putStringSet("excluded", HashSet(v)).apply()
        }

    private fun readIds(key: String): MutableList<Long> {
        val s = p.getString(key, "") ?: ""
        val out = ArrayList<Long>()
        if (s.isNotEmpty()) {
            for (part in s.split(',')) {
                val v = part.toLongOrNull()
                if (v != null) out.add(v)
            }
        }
        return out
    }

    private fun writeIds(key: String, ids: List<Long>) {
        p.edit().putString(key, ids.joinToString(",")).apply()
    }

    // ---- Yêu thích ----
    fun favorites(): List<Long> = readIds("fav")

    fun isFavorite(id: Long): Boolean = readIds("fav").contains(id)

    /** Trả về true nếu bài đang ở trạng thái yêu thích sau khi đổi. */
    fun toggleFavorite(id: Long): Boolean {
        val l = readIds("fav")
        val now: Boolean
        if (l.contains(id)) {
            l.remove(id)
            now = false
        } else {
            l.add(0, id)
            now = true
        }
        writeIds("fav", l)
        return now
    }

    // ---- Đã phát gần đây ----
    fun recent(): List<Long> = readIds("recent")

    fun pushRecent(id: Long) {
        val l = readIds("recent")
        l.remove(id)
        l.add(0, id)
        while (l.size > 50) l.removeAt(l.size - 1)
        writeIds("recent", l)
    }

    // ---- Danh sách phát ----
    fun playlists(): List<Playlist> {
        val out = ArrayList<Playlist>()
        for (id in readIds("pl_ids")) {
            out.add(Playlist(id, p.getString("pl_name_$id", "") ?: ""))
        }
        return out
    }

    fun createPlaylist(name: String): Long {
        val ids = readIds("pl_ids")
        val id = (ids.maxOrNull() ?: 0L) + 1L
        ids.add(id)
        writeIds("pl_ids", ids)
        p.edit().putString("pl_name_$id", name).apply()
        return id
    }

    fun playlistSongs(id: Long): List<Long> = readIds("pl_songs_$id")

    fun addToPlaylist(id: Long, songId: Long) {
        val l = readIds("pl_songs_$id")
        if (!l.contains(songId)) {
            l.add(songId)
            writeIds("pl_songs_$id", l)
        }
    }

    fun deletePlaylist(id: Long) {
        val ids = readIds("pl_ids")
        ids.remove(id)
        writeIds("pl_ids", ids)
        p.edit().remove("pl_name_$id").remove("pl_songs_$id").apply()
    }
}
