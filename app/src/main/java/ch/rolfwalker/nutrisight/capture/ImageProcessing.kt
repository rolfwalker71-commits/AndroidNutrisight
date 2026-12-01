package ch.rolfwalker.nutrisight.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Downscaling of photos for the AI analysis and for storing (ImageProcessing.swift). */
object ImageProcessing {
    /** JPEG with the long edge ≤ [maxEdge] and EXIF rotation applied. */
    fun jpeg(bitmap: Bitmap, maxEdge: Int = 1280, quality: Float = 0.72f): ByteArray {
        val scaled = scale(bitmap, maxEdge)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, (quality * 100).roundToInt(), out)
        return out.toByteArray()
    }

    /** Encoded image bytes (any format) → downscaled JPEG. */
    fun jpeg(data: ByteArray, maxEdge: Int = 1280, quality: Float = 0.72f): ByteArray? =
        decode(data, maxEdge)?.let { jpeg(it, maxEdge, quality) }

    /** Image from a content uri (photo picker) → downscaled JPEG. Call off the main thread. */
    fun jpeg(context: Context, uri: Uri, maxEdge: Int = 1280, quality: Float = 0.72f): ByteArray? = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        jpeg(bytes, maxEdge, quality)
    }.getOrNull()

    fun thumbnail(data: ByteArray, maxEdge: Int = 240): Bitmap? = decode(data, maxEdge)?.let { scale(it, maxEdge) }

    /** Decodes with a sample size close to [maxEdge] and turns the image upright. */
    fun decode(data: ByteArray, maxEdge: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        val longest = max(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null
        var sample = 1
        while (longest / (sample * 2) >= maxEdge) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val degrees = runCatching {
            when (ExifInterface(ByteArrayInputStream(data)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        }.getOrDefault(0)
        return rotate(bmp, degrees)
    }

    fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return bitmap
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true)
    }

    private fun scale(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val f = maxEdge.toFloat() / longest
        return Bitmap.createScaledBitmap(bitmap, max(1, (bitmap.width * f).roundToInt()), max(1, (bitmap.height * f).roundToInt()), true)
    }
}
