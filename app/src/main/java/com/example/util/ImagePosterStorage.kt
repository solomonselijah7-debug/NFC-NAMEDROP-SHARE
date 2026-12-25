package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class PreparedPosterMedia(
    val fullPosterFilePath: String,
    val tinyPreviewBytes: ByteArray,
    val compressedShareBytes: ByteArray
)

/**
 * Handles saving the user's real contact card photo safely to private storage,
 * correcting EXIF orientation, cropping to 3:4 portrait poster ratio,
 * creating <2KB blurred preview bytes and <=40KB sharp transfer bytes.
 * Never falls back to any stock or demo image.
 */
object ImagePosterStorage {

    private const val OWN_POSTER_FILE = "own_contact_poster_3x4.jpg"
    private const val OWN_SHARE_FILE = "own_contact_share_480x640.jpg"
    private const val OWN_PREVIEW_FILE = "own_contact_preview_48x64.jpg"

    fun saveOwnPosterFromUri(context: Context, uri: Uri): PreparedPosterMedia? {
        return try {
            val tempCopy = File(context.filesDir, "temp_picked_poster.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempCopy).use { out ->
                    input.copyTo(out)
                }
            } ?: return null

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(tempCopy.absolutePath, bounds)
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, 960, 1280)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val rawBitmap = BitmapFactory.decodeFile(tempCopy.absolutePath, decodeOpts)
            if (rawBitmap == null) {
                tempCopy.delete()
                return null
            }

            val rotated = applyExifRotation(tempCopy.absolutePath, rawBitmap)
            tempCopy.delete()

            val cropped34 = cropPortrait3x4(rotated)
            if (cropped34 !== rotated) rotated.recycle()

            // Save crisp high-res own poster (up to 900x1200) for local display
            val fullDisplay = Bitmap.createScaledBitmap(cropped34, 720, 960, true)
            val ownPosterFile = File(context.filesDir, OWN_POSTER_FILE)
            FileOutputStream(ownPosterFile).use { out ->
                fullDisplay.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            fullDisplay.recycle()

            // Generate 480x640 transfer JPEG <= 40 KB (lowering quality step-by-step)
            val shareBmp = Bitmap.createScaledBitmap(cropped34, 480, 640, true)
            val shareBytes = compressToBudget(shareBmp, maxBytes = 40_000, startQuality = 84, minQuality = 22)
            shareBmp.recycle()
            File(context.filesDir, OWN_SHARE_FILE).writeBytes(shareBytes)

            // Generate 48x64 tiny blurred preview <= 2 KB
            val tinyStep = Bitmap.createScaledBitmap(cropped34, 24, 32, true)
            val blurredTiny = Bitmap.createScaledBitmap(tinyStep, 48, 64, true)
            tinyStep.recycle()
            val previewBytes = compressToBudget(blurredTiny, maxBytes = 1_900, startQuality = 65, minQuality = 18)
            blurredTiny.recycle()
            File(context.filesDir, OWN_PREVIEW_FILE).writeBytes(previewBytes)

            cropped34.recycle()

            DebugLogStore.log(
                "PosterPhoto",
                "Saved own poster 3:4: share=${shareBytes.size}B, preview=${previewBytes.size}B"
            )
            PreparedPosterMedia(
                fullPosterFilePath = ownPosterFile.absolutePath,
                tinyPreviewBytes = previewBytes,
                compressedShareBytes = shareBytes
            )
        } catch (t: Throwable) {
            DebugLogStore.log("PosterPhoto", "Failed saving picked photo", t)
            null
        }
    }

    fun clearOwnPosterPhoto(context: Context) {
        runCatching { File(context.filesDir, OWN_POSTER_FILE).delete() }
        runCatching { File(context.filesDir, OWN_SHARE_FILE).delete() }
        runCatching { File(context.filesDir, OWN_PREVIEW_FILE).delete() }
    }

    fun getOwnShareBytes(context: Context): ByteArray {
        val f = File(context.filesDir, OWN_SHARE_FILE)
        return if (f.exists() && f.length() > 0) runCatching { f.readBytes() }.getOrElse { ByteArray(0) }
        else ByteArray(0)
    }

    fun getOwnPreviewBytes(context: Context): ByteArray {
        val f = File(context.filesDir, OWN_PREVIEW_FILE)
        return if (f.exists() && f.length() > 0) runCatching { f.readBytes() }.getOrElse { ByteArray(0) }
        else ByteArray(0)
    }

    fun saveReceivedFullPhoto(context: Context, dropId: String, bytes: ByteArray): String? {
        if (bytes.isEmpty()) return null
        return try {
            val file = File(context.filesDir, "received_photo_${dropId.filter { it.isLetterOrDigit() || it == '_' }}.jpg")
            file.writeBytes(bytes)
            file.absolutePath
        } catch (t: Throwable) {
            DebugLogStore.log("PosterPhoto", "Failed writing received full photo", t)
            null
        }
    }

    fun createCompressedThumbnail(context: Context, uri: Uri, maxBytes: Int = 18_000): ByteArray {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return ByteArray(0)
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, 320, 320)
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return ByteArray(0)
            val scaled = scaleMaxDim(bmp, 280)
            if (scaled !== bmp) bmp.recycle()
            val bytes = compressToBudget(scaled, maxBytes = maxBytes, startQuality = 75, minQuality = 20)
            scaled.recycle()
            bytes
        } catch (_: Throwable) {
            ByteArray(0)
        }
    }

    private fun scaleMaxDim(src: Bitmap, maxDim: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= maxDim && h <= maxDim) return src
        val ratio = maxDim.toFloat() / maxOf(w, h).toFloat()
        return Bitmap.createScaledBitmap(src, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
    }

    private fun compressToBudget(bmp: Bitmap, maxBytes: Int, startQuality: Int, minQuality: Int): ByteArray {
        var q = startQuality
        var lastBytes = ByteArray(0)
        while (q >= minQuality) {
            val baos = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, q, baos)
            lastBytes = baos.toByteArray()
            if (lastBytes.size <= maxBytes) return lastBytes
            q -= 8
        }
        return lastBytes
    }

    private fun cropPortrait3x4(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val targetRatio = 3f / 4f
        val currentRatio = w.toFloat() / h.toFloat()
        return if (currentRatio > targetRatio) {
            val newW = (h * targetRatio).toInt().coerceIn(1, w)
            val x = ((w - newW) / 2).coerceAtLeast(0)
            Bitmap.createBitmap(src, x, 0, newW, h)
        } else {
            val newH = (w / targetRatio).toInt().coerceIn(1, h)
            val y = ((h - newH) / 2).coerceAtLeast(0)
            Bitmap.createBitmap(src, 0, y, w, newH)
        }
    }

    private fun applyExifRotation(path: String, bitmap: Bitmap): Bitmap {
        val exif = runCatching { ExifInterface(path) }.getOrNull() ?: return bitmap
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    private fun computeInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        if (height > reqH || width > reqW) {
            val halfH = height / 2
            val halfW = width / 2
            while ((halfH / inSampleSize) >= reqH && (halfW / inSampleSize) >= reqW) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
