package com.lucid.player

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.net.Uri
import android.provider.OpenableColumns
import com.caverock.androidsvg.SVG
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import kotlin.math.min

enum class AppearanceImageSlot(val preferenceKey: String, val filePrefix: String) {
    BACKGROUND("background_file", "background"),
    LOGO("logo_file", "logo")
}

class AppearanceStore(context: Context) {
    private val directory = File(context.filesDir, "appearance").apply { mkdirs() }
    private val preferences =
        context.applicationContext.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    val accentColor: Int?
        get() = if (preferences.contains(KEY_ACCENT)) preferences.getInt(KEY_ACCENT, 0) else null

    fun setAccentColor(color: Int?) {
        preferences.edit().apply {
            if (color == null) remove(KEY_ACCENT) else putInt(KEY_ACCENT, color)
        }.apply()
    }

    fun imageFile(slot: AppearanceImageSlot): File? =
        preferences.getString(slot.preferenceKey, null)
            ?.let { File(directory, it) }
            ?.takeIf { it.isFile && it.parentFile == directory }

    fun importImage(
        resolver: ContentResolver,
        uri: Uri,
        slot: AppearanceImageSlot
    ): File {
        val mimeType = resolver.getType(uri)?.lowercase()
        val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        val extension = when {
            mimeType == "image/svg+xml" || displayName?.endsWith(".svg", ignoreCase = true) == true -> "svg"
            mimeType == "image/png" || displayName?.endsWith(".png", ignoreCase = true) == true -> "png"
            mimeType == "image/jpeg" || mimeType == "image/jpg" ||
                displayName?.endsWith(".jpg", ignoreCase = true) == true ||
                displayName?.endsWith(".jpeg", ignoreCase = true) == true -> "jpg"
            else -> throw IOException("Choose a JPG, PNG, or SVG image")
        }

        val temporary = File(directory, "${slot.filePrefix}.tmp.$extension")
        val destination = File(directory, "${slot.filePrefix}.$extension")
        try {
            val input = resolver.openInputStream(uri)
                ?: throw IOException("Unable to open the selected image")
            input.use { source ->
                temporary.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = source.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_IMAGE_BYTES) throw IOException("Image exceeds 10 MB")
                        output.write(buffer, 0, count)
                    }
                }
            }
            AppearanceImage.decode(temporary, MAX_RENDER_DIMENSION)
                ?.recycle()
                ?: throw IOException("The selected image could not be decoded")
            directory.listFiles()
                ?.filter { it.name.startsWith("${slot.filePrefix}.") && it != temporary }
                ?.forEach(File::delete)
            if (!temporary.renameTo(destination)) {
                throw IOException("Unable to save the selected image")
            }
            preferences.edit().putString(slot.preferenceKey, destination.name).apply()
            return destination
        } finally {
            temporary.delete()
        }
    }

    fun reset() {
        preferences.edit().clear().apply()
        directory.listFiles()?.forEach(File::delete)
    }

    companion object {
        private const val KEY_ACCENT = "accent_color"
        private const val MAX_IMAGE_BYTES = 10 * 1024 * 1024
        private const val MAX_RENDER_DIMENSION = 2048
    }
}

object AppearanceImage {
    fun decode(file: File, maxDimension: Int): Bitmap? {
        if (file.extension.equals("svg", ignoreCase = true)) {
            FileInputStream(file).use { input ->
                val svg = SVG.getFromInputStream(input)
                val sourceWidth = svg.documentWidth.takeIf { it.isFinite() && it > 0f } ?: 512f
                val sourceHeight = svg.documentHeight.takeIf { it.isFinite() && it > 0f } ?: 512f
                val scale = min(1f, maxDimension / maxOf(sourceWidth, sourceHeight))
                val width = (sourceWidth * scale).toInt().coerceAtLeast(1)
                val height = (sourceHeight * scale).toInt().coerceAtLeast(1)
                return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
                    svg.renderToCanvas(
                        Canvas(bitmap),
                        RectF(0f, 0f, width.toFloat(), height.toFloat())
                    )
                }
            }
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxDimension) {
            sampleSize *= 2
        }
        return BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        )
    }
}
