package com.lucid.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.util.Size
import java.util.concurrent.Executors

object ArtLoader {

    /** Lấy ảnh bìa của bài hát; trả về null nếu bài không có ảnh. Gọi trên luồng nền. */
    fun load(ctx: Context, song: Song, target: Int = 640): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                return ctx.contentResolver.loadThumbnail(song.uri, Size(target, target), null)
            } catch (e: Exception) {
                // không có thumbnail, thử đọc ảnh nhúng trong file
            }
        }
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ctx, song.uri)
            val bytes = r.embeddedPicture ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= target) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (e: Exception) {
            return null
        } finally {
            try {
                r.release()
            } catch (e: Exception) {
            }
        }
    }
}

/** Ảnh thu nhỏ cho danh sách, có bộ nhớ đệm và nạp trên luồng nền. */
object Thumbs {

    private val cache = LruCache<Long, Bitmap>(120)
    private val missing = HashSet<Long>()
    private val pool = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    fun load(ctx: Context, song: Song, done: (Bitmap?) -> Unit) {
        val hit = cache.get(song.id)
        if (hit != null) {
            done(hit)
            return
        }
        if (missing.contains(song.id)) return
        val app = ctx.applicationContext
        pool.execute {
            val b = ArtLoader.load(app, song, 160)
            main.post {
                if (b != null) cache.put(song.id, b) else missing.add(song.id)
                done(b)
            }
        }
    }
}
