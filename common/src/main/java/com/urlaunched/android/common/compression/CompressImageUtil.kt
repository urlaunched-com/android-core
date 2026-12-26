package com.urlaunched.android.common.compression

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PorterDuff
import android.media.ExifInterface
import android.net.Uri
import androidx.core.graphics.scale
import androidx.core.net.toUri
import java.io.File
import java.util.UUID

object CompressImageUtil {
    private const val DEFAULT_TARGET_SIZE_BYTES: Long = 5 * 1000 * 1000
    private const val DEFAULT_MIN_HEIGHT = 1080
    private const val DEFAULT_MIN_WIDTH = 1920

    // Only an image that is far too big for the target size is decoded smaller, 40 megapixels and more by default
    private const val PIXELS_PER_TARGET_BYTE = 2

    fun compressImage(
        input: File,
        context: Context,
        outDir: File = context.cacheDir,
        targetSize: Long = DEFAULT_TARGET_SIZE_BYTES,
        minWidth: Int = DEFAULT_MIN_WIDTH,
        minHeight: Int = DEFAULT_MIN_HEIGHT
    ): File? = compressImage(
        input = input.toUri(),
        context = context,
        outDir = outDir,
        targetSize = targetSize,
        minWidth = minWidth,
        minHeight = minHeight
    )

    fun compressImage(
        input: Uri,
        context: Context,
        outDir: File = context.cacheDir,
        targetSize: Long = DEFAULT_TARGET_SIZE_BYTES,
        minWidth: Int = DEFAULT_MIN_WIDTH,
        minHeight: Int = DEFAULT_MIN_HEIGHT
    ): File? {
        if (!outDir.exists()) {
            outDir.mkdirs()
        }

        val compressedFile = File(outDir, "compressed_${UUID.randomUUID()}.jpg")
        val minPixels = minWidth.toLong() * minHeight
        val originalBitmap = decodeBitmap(
            input = input,
            context = context,
            targetSize = targetSize,
            minPixels = minPixels
        ) ?: return null

        val orientation = context.contentResolver.openInputStream(input)?.use { inputStream ->
            val exif = ExifInterface(inputStream)
            exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val rotatedBitmap = rotateBitmapIfNeeded(originalBitmap, orientation)

        var targetWidth = rotatedBitmap.width
        var targetHeight = rotatedBitmap.height

        var resizedBitmap = rotatedBitmap
        var isCompressed = false

        try {
            if (!resizedBitmap.compressTo(compressedFile)) return null

            while (compressedFile.length() > targetSize) {
                targetWidth = (targetWidth * 0.9).toInt()
                targetHeight = (targetHeight * 0.9).toInt()

                if (targetWidth.toLong() * targetHeight < minPixels) {
                    return null
                }

                if (resizedBitmap != rotatedBitmap) {
                    resizedBitmap.recycle()
                }
                resizedBitmap = rotatedBitmap.scale(targetWidth, targetHeight)

                if (!resizedBitmap.compressTo(compressedFile)) return null
            }
            isCompressed = true
        } finally {
            resizedBitmap.recycle()
            rotatedBitmap.recycle()
            if (!isCompressed) compressedFile.delete()
        }

        return compressedFile
    }

    /**
     * Writes straight into the file: in memory a large image needs megabytes more, and the app may not have them. False
     * means that the file has only a part of the image, for example because the storage is full.
     */
    private fun Bitmap.compressTo(file: File): Boolean =
        file.outputStream().use { outputStream -> compress(Bitmap.CompressFormat.JPEG, 100, outputStream) }

    private fun decodeBitmap(input: Uri, context: Context, targetSize: Long, minPixels: Long): Bitmap? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(input)?.use { inputStream ->
            BitmapFactory.decodeStream(inputStream, null, options)
        }

        options.inJustDecodeBounds = false
        options.inMutable = true
        options.inSampleSize = calculateSampleSize(
            width = options.outWidth,
            height = options.outHeight,
            targetSize = targetSize,
            minPixels = minPixels
        )

        val bitmap = context.contentResolver.openInputStream(input)?.use { inputStream ->
            BitmapFactory.decodeStream(inputStream, null, options)
        }
        // JPEG has no transparency and would make it black. In the same bitmap it needs no more memory
        if (bitmap?.hasAlpha() == true) Canvas(bitmap).drawColor(Color.WHITE, PorterDuff.Mode.DST_OVER)

        return bitmap
    }

    /** The largest power of two by which both sides can be divided so that enough pixels are left. */
    internal fun calculateSampleSize(width: Int, height: Int, targetSize: Long, minPixels: Long): Int {
        var sampleSize = 1
        while (true) {
            val nextSampleSize = sampleSize * 2
            val pixels = (width / nextSampleSize).toLong() * (height / nextSampleSize)
            if (pixels <= 0 || pixels < minPixels || pixels / PIXELS_PER_TARGET_BYTE < targetSize) return sampleSize

            sampleSize = nextSampleSize
        }
    }

    private fun rotateBitmapIfNeeded(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap // orientation ok or not found
        }

        val rotatedBitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotatedBitmap != bitmap) {
            bitmap.recycle()
        }
        return rotatedBitmap
    }
}