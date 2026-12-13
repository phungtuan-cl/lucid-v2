package com.lucid.player

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val folder: String,
    val dateAdded: Long,
    val durationMs: Long,
    val mediaUri: String? = null
) {
    val uri: Uri
        get() = mediaUri?.let(Uri::parse)
            ?: ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

    val folderName: String
        get() {
            val n = folder.substringAfterLast('/')
            return if (n.isEmpty()) folder else n
        }
}
