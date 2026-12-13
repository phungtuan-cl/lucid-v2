package com.lucid.player

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/** Android-only media, permission, and background-playback bridge for the Rust UI. */
object PlatformBridge {
    private const val VIDEO_ID_OFFSET = 1L shl 62
    private const val PREFS_PLAYBACK = "player"

    @JvmStatic
    fun scanAudio(context: Context): String {
        if (!hasMediaPermission(context)) {
            throw SecurityException("Cấp quyền truy cập âm thanh và video để quét thư viện")
        }

        val songs = MusicRepository.load(context).toMutableList()
        if (hasVideoPermission(context)) {
            songs += scanMp4Audio(context)
        }
        return JSONArray().apply {
            songs.forEach { song ->
                put(
                    JSONObject()
                        .put("id", song.id)
                        .put("title", song.title)
                        .put("artist", song.artist)
                        .put("album", song.album)
                        .put("album_id", song.albumId)
                        .put("folder", song.folder)
                        .put("date_added", song.dateAdded)
                        .put("duration_ms", song.durationMs)
                        .put("media_uri", song.mediaUri)
                )
            }
        }.toString()
    }

    @JvmStatic
    fun hasMediaPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            context.checkSelfPermission(android.Manifest.permission.READ_MEDIA_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    private fun hasVideoPermission(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 33) {
            context.checkSelfPermission(android.Manifest.permission.READ_MEDIA_VIDEO) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }

    @JvmStatic
    fun requestMediaPermission(activity: Activity) {
        val permissions = if (Build.VERSION.SDK_INT >= 33) {
            arrayOf(
                android.Manifest.permission.READ_MEDIA_AUDIO,
                android.Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            arrayOf(android.Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        activity.requestPermissions(permissions, 4102)
    }

    @JvmStatic
    fun play(context: Context, queueJson: String, index: Int) {
        val intent = Intent(context, PlayerService::class.java)
            .setAction(PlayerService.ACTION_PLAY_QUEUE)
            .putExtra(PlayerService.EXTRA_QUEUE_JSON, queueJson)
            .putExtra(PlayerService.EXTRA_QUEUE_INDEX, index)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    @JvmStatic
    fun playbackAction(context: Context, action: String, positionMs: Long) {
        val serviceAction = when (action) {
            "toggle" -> PlayerService.ACTION_TOGGLE
            "previous" -> PlayerService.ACTION_PREV
            "next" -> PlayerService.ACTION_NEXT
            "seek" -> PlayerService.ACTION_SEEK
            else -> throw IllegalArgumentException("Unknown playback action: $action")
        }
        val intent = Intent(context, PlayerService::class.java).setAction(serviceAction)
            .putExtra(PlayerService.EXTRA_SEEK_POSITION, positionMs.toInt())
        context.startService(intent)
    }

    @JvmStatic
    fun playbackSnapshot(context: Context): String =
        context.getSharedPreferences(PREFS_PLAYBACK, Context.MODE_PRIVATE)
            .getString("snapshot", "{}") ?: "{}"

    private fun scanMp4Audio(context: Context): List<Song> {
        val songs = ArrayList<Song>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.TITLE,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.DATE_ADDED,
            MediaStore.Video.Media.DURATION
        )
        val minDuration = if (LibraryStore(context).filterShort) 60_000L else 0L
        val selection =
            "${MediaStore.Video.Media.MIME_TYPE} IN (?, ?) AND ${MediaStore.Video.Media.DURATION} >= ?"
        val args = arrayOf("video/mp4", "video/x-m4v", minDuration.toString())
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            args,
            "${MediaStore.Video.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.TITLE)
            val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
            val addedColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val excluded = LibraryStore(context).excludedFolders

            while (cursor.moveToNext()) {
                val videoId = cursor.getLong(idColumn)
                val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, videoId)
                if (!hasAudioTrack(context, uri)) continue
                val path = cursor.getString(pathColumn).orEmpty()
                val folder = path.substringBeforeLast('/', "")
                if (excluded.contains(folder)) continue
                val fallbackTitle = path.substringAfterLast('/').substringBeforeLast('.')
                    .ifBlank { "Không rõ tên" }
                songs.add(
                    Song(
                        id = VIDEO_ID_OFFSET + videoId,
                        title = cursor.getString(titleColumn).orEmpty().ifBlank { fallbackTitle },
                        artist = "Không rõ nghệ sĩ",
                        album = "Không rõ album",
                        albumId = 0L,
                        folder = folder,
                        dateAdded = cursor.getLong(addedColumn),
                        durationMs = cursor.getLong(durationColumn),
                        mediaUri = uri.toString()
                    )
                )
            }
        }
        return songs
    }

    private fun hasAudioTrack(context: Context, uri: Uri): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            (0 until extractor.trackCount).any { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
                    ?.startsWith("audio/") == true
            }
        } catch (_: IOException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        } catch (_: IllegalStateException) {
            false
        } finally {
            extractor.release()
        }
    }
}
