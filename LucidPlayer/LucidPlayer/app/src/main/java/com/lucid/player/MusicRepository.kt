package com.lucid.player

import android.content.Context
import android.provider.MediaStore

object MusicRepository {

    @Suppress("DEPRECATION")
    fun load(ctx: Context): List<Song> {
        val result = ArrayList<Song>()
        val store = LibraryStore(ctx)
        val minMs = if (store.filterShort) 60000 else 0
        val excluded = store.excludedFolders
        val unknownTitle = ctx.getString(R.string.unknown_title)
        val unknownArtist = ctx.getString(R.string.unknown_artist)
        val unknownAlbum = ctx.getString(R.string.unknown_album)

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DURATION
        )
        val selection =
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= $minMs"
        val sort = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        try {
            ctx.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, projection, selection, null, sort
            )?.use { c ->
                val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val iTitle = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val iArtist = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val iAlbum = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val iAlbumId = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val iData = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val iAdded = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val iDur = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                while (c.moveToNext()) {
                    val path: String = c.getString(iData) ?: ""
                    val folder = path.substringBeforeLast('/', "")
                    if (excluded.contains(folder)) continue
                    val title: String? = c.getString(iTitle)
                    val artist: String? = c.getString(iArtist)
                    val album: String? = c.getString(iAlbum)
                    result.add(
                        Song(
                            id = c.getLong(iId),
                            title = if (title.isNullOrBlank()) unknownTitle else title,
                            artist = if (artist.isNullOrBlank() || artist == MediaStore.UNKNOWN_STRING) unknownArtist else artist,
                            album = if (album.isNullOrBlank() || album == MediaStore.UNKNOWN_STRING) unknownAlbum else album,
                            albumId = c.getLong(iAlbumId),
                            folder = folder,
                            dateAdded = c.getLong(iAdded),
                            durationMs = c.getLong(iDur)
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            // chưa có quyền đọc nhạc
        }
        return result
    }
}
