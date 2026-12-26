package com.urlaunched.android.common.files

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.net.toUri
import java.io.File
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

object FilePickerHelper {
    private const val THUMBNAIL_FILE_PREFIX = "thumbnail"
    private const val THUMBNAIL_FILE_SUFFIX = ".jpg"

    fun getVideoThumbnail(context: Context, file: File, timeUs: Long = 0, outDir: File = context.cacheDir): File? =
        getVideoThumbnail(
            context = context,
            uri = file.toUri(),
            timeUs = timeUs,
            outDir = outDir
        )

    fun getVideoThumbnail(context: Context, uri: Uri, timeUs: Long = 0, outDir: File = context.cacheDir): File? {
        val retriever = MediaMetadataRetriever()

        return try {
            if (!outDir.exists()) {
                outDir.mkdirs()
            }

            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(timeUs)?.let { frame -> saveThumbnail(frame, outDir) }
        } catch (e: Exception) {
            null
        } finally {
            retriever.release()
        }
    }

    private fun saveThumbnail(frame: Bitmap, outDir: File): File? {
        val thumbnailFile = File.createTempFile(THUMBNAIL_FILE_PREFIX, THUMBNAIL_FILE_SUFFIX, outDir)
        val isSaved = try {
            thumbnailFile.outputStream().use { frame.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        } catch (e: Exception) {
            false
        }

        return if (isSaved) {
            thumbnailFile
        } else {
            thumbnailFile.delete()
            null
        }
    }

    fun getMediaDuration(file: File): Duration? {
        val retriever = MediaMetadataRetriever()

        return try {
            retriever.setDataSource(file.absolutePath)

            val durationStr =
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val durationInMillis = durationStr?.toLongOrNull()

            durationInMillis?.milliseconds
        } catch (exception: Exception) {
            null
        } finally {
            retriever.release()
        }
    }

    fun createFileFromUri(context: Context, uri: Uri): File? {
        return try {
            // The provider of another app can refuse the name too
            val extension = File(getFileName(context, uri)).extension
            context.contentResolver.openInputStream(uri)?.use { inputStream ->
                FileHelper.createTempFile(context, if (extension.isEmpty()) "" else ".$extension").apply {
                    copyFrom(inputStream)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun getFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val displayNameIndex = cursor.getColumnIndex("_display_name")
                if (displayNameIndex != -1) {
                    cursor.getString(displayNameIndex)?.let { return it }
                }
            }
        }
        return uri.lastPathSegment ?: "unknown_file"
    }
}