package com.lucid.player

class ArtistGroup(val name: String, val songs: List<Song>, val albumCount: Int)

class AlbumGroup(val albumId: Long, val name: String, val artist: String, val songs: List<Song>)

class FolderGroup(val path: String, val name: String, val songs: List<Song>)

/** Gom danh sách bài hát theo nghệ sĩ / album / thư mục. */
object Library {

    fun artists(songs: List<Song>): List<ArtistGroup> {
        val out = ArrayList<ArtistGroup>()
        for ((name, list) in songs.groupBy { it.artist }) {
            out.add(ArtistGroup(name, list, list.map { it.albumId }.distinct().size))
        }
        return out.sortedBy { it.name.lowercase() }
    }

    fun albums(songs: List<Song>): List<AlbumGroup> {
        val out = ArrayList<AlbumGroup>()
        for ((id, list) in songs.groupBy { it.albumId }) {
            out.add(AlbumGroup(id, list[0].album, list[0].artist, list))
        }
        return out.sortedBy { it.name.lowercase() }
    }

    fun folders(songs: List<Song>): List<FolderGroup> {
        val out = ArrayList<FolderGroup>()
        for ((path, list) in songs.groupBy { it.folder }) {
            out.add(FolderGroup(path, list[0].folderName, list))
        }
        return out.sortedBy { it.name.lowercase() }
    }
}
