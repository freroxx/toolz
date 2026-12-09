/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * Custom photo icon: picks an image from the device, center-crops to a
 * square, downscales to 512px (EXIF orientation honored, location stripped
 * by re-encoding), and stores it as PNG in app files. Used by ToolzMark,
 * widgets and the pinned Home-screen shortcut. The manifest launcher tile
 * cannot use it (activity-alias entries are fixed at build time), so
 * LauncherIconManager keeps the nearest built-in alias enabled instead.
 */

package com.frerox.toolz.data.skin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

@Singleton
class CustomIconManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        const val FILE_NAME = "custom_icon.png"
        private const val TMP_NAME = "custom_icon.png.tmp"
        const val SIZE_PX = 512

        fun fileFor(context: Context): File =
            File(File(context.filesDir, "custom_icons"), FILE_NAME)

        fun tmpFileFor(context: Context): File =
            File(File(context.filesDir, "custom_icons"), TMP_NAME)

        /**
         * True only when a decodable image is actually on disk. A zero-length
         * or corrupt file (interrupted write from an older build) must count
         * as missing so callers fall back instead of rendering nothing.
         */
        fun exists(context: Context): Boolean {
            val f = fileFor(context)
            return try {
                if (!f.exists() || f.length() == 0L) {
                    false
                } else {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.absolutePath, bounds)
                    bounds.outWidth > 0 && bounds.outHeight > 0
                }
            } catch (_: Exception) { false }
        }
    }

    fun file(): File = fileFor(context)

    fun exists(): Boolean = exists(context)

    fun loadBitmap(): Bitmap? {
        val f = file()
        if (!f.exists()) return null
        return try {
            BitmapFactory.decodeFile(f.absolutePath)
        } catch (_: Exception) { null }
    }

    /**
     * Copies [uri] into the cropped 512px PNG. Returns the absolute path on
     * success, null on failure. The new image is written to a temp file and
     * renamed over the old one, so a failed or interrupted replace keeps the
     * previous photo instead of truncating it in place.
     */
    suspend fun saveFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        val bitmaps = mutableListOf<Bitmap>()
        try {
            val sampled = decodeSampled(uri, 1024) ?: return@withContext null
            bitmaps += sampled
            val oriented = applyExifOrientation(uri, sampled)
            if (oriented !== sampled) bitmaps += oriented
            val side = min(oriented.width, oriented.height)
            val cropped = Bitmap.createBitmap(
                oriented,
                (oriented.width - side) / 2,
                (oriented.height - side) / 2,
                side,
                side,
            )
            if (cropped !== oriented) bitmaps += cropped
            val scaled = Bitmap.createScaledBitmap(cropped, SIZE_PX, SIZE_PX, true)
            if (scaled !== cropped) bitmaps += scaled

            val dir = File(context.filesDir, "custom_icons")
            if (!dir.exists()) dir.mkdirs()
            val tmp = File(dir, TMP_NAME)
            val dest = File(dir, FILE_NAME)
            val encoded = FileOutputStream(tmp).use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out) && run {
                    out.flush()
                    true
                }
            }
            if (!encoded || tmp.length() == 0L) {
                try { tmp.delete() } catch (_: Exception) { }
                return@withContext null
            }
            val moved = try { tmp.renameTo(dest) } catch (_: Exception) { false }
            if (!moved) {
                // renameTo can refuse over an existing destination on some
                // filesystems; fall back to a copy, still leaving the old
                // photo in place until the copy has succeeded.
                val copied = try {
                    tmp.inputStream().use { input ->
                        FileOutputStream(dest).use { output -> input.copyTo(output) }
                    }
                    true
                } catch (_: Exception) { false }
                try { tmp.delete() } catch (_: Exception) { }
                if (!copied || dest.length() == 0L) return@withContext null
            }
            dest.absolutePath
        } catch (_: Exception) {
            null
        } finally {
            // Distinct instances only: create* may return its source bitmap.
            for (bitmap in bitmaps.distinctBy { System.identityHashCode(it) }) {
                try { bitmap.recycle() } catch (_: Exception) { }
            }
        }
    }

    fun clear() {
        try { file().delete() } catch (_: Exception) { }
        try { tmpFileFor(context).delete() } catch (_: Exception) { }
    }

    private fun decodeSampled(uri: Uri, maxSide: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / sample > maxSide) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (_: Exception) { null }
    }

    private fun applyExifOrientation(uri: Uri, bitmap: Bitmap): Bitmap {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
                ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) { ExifInterface.ORIENTATION_NORMAL }
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            // TRANSPOSE / TRANSVERSE are the rotate+flip pairings front-camera
            // photos commonly carry; leaving them unhandled mirrored them.
            // post* concatenates so the flip applies after the rotation.
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) { bitmap }
    }
}
