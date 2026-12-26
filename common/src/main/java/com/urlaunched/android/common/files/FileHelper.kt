package com.urlaunched.android.common.files

import android.content.Context
import java.io.File
import java.io.IOException

object FileHelper {
    private const val TEMP_FILE_PREFIX = "temp_"
    private const val CAMERA_PICKER_CACHE_FOLDER = "image_pick"
    private const val VIDEO_DOWNLOAD_FOLDER = "video_download"

    // The names given by createTempFile and DownloadImageHelper begin with the prefix and a long random number
    private val tempFileName = Regex("^$TEMP_FILE_PREFIX(cached_image)?\\d{10}")

    fun deleteFileByName(context: Context, directory: String, name: String): Boolean =
        deleteFileByName(filesDir = context.filesDir, directory = directory, name = name)

    fun getFileByName(context: Context, directory: String, name: String): File? =
        getFileByName(filesDir = context.filesDir, directory = directory, name = name)

    fun clearDirectory(context: Context, directory: String): Boolean = clearDirectory(
        filesDir = context.filesDir,
        directory = directory
    )

    fun getFileByName(filesDir: File, directory: String, name: String): File? {
        val files = File(filesDir, directory).listFiles()
        if (files != null) {
            for (file in files) {
                if (file.nameWithoutExtension == name) {
                    return file
                }
            }
        }
        return null
    }

    fun clearDirectory(filesDir: File, directory: String): Boolean {
        val dir = File(filesDir, directory)
        if (dir.exists() && dir.isDirectory) {
            val files = dir.listFiles()
            if (files != null) {
                return files.count { !it.delete() } == 0
            }
        }
        return false
    }

    fun deleteFileByName(filesDir: File, directory: String, name: String): Boolean {
        val files = File(filesDir, directory).listFiles()
        if (files != null) {
            for (file in files) {
                if (file.nameWithoutExtension == name) {
                    return file.delete()
                }
            }
        }
        return false
    }

    /**
     * Deletes the files of [createTempFile] and `DownloadImageHelper` from the cache folder, their names begin with
     * `temp_`. The photos of [createTempCameraPickFile] and the `compressed_` files of `CompressImageUtil` stay.
     */
    fun deleteTempFilesFromCache(context: Context) {
        val cacheDir = context.cacheDir
        val tempFiles = cacheDir.listFiles { file -> file.isFile && file.name.contains(tempFileName) }

        if (tempFiles != null) {
            for (file in tempFiles) {
                file.delete()
            }
        }
    }

    fun createTempFile(context: Context, fileExtension: String): File =
        File.createTempFile(TEMP_FILE_PREFIX, fileExtension, context.cacheDir)

    fun createTempCameraPickFile(context: Context, fileExtension: String): File {
        val pickDir = File(context.cacheDir, CAMERA_PICKER_CACHE_FOLDER)
        if (!pickDir.exists()) {
            pickDir.mkdirs()
        }

        return File.createTempFile(TEMP_FILE_PREFIX, fileExtension, pickDir)
    }

    @Deprecated("Misspelled name", ReplaceWith("getVideoDownloadFolderPath(context)"))
    fun getVideDownloadFolderPath(context: Context): String = getVideoDownloadFolderPath(context)

    fun getVideoDownloadFolderPath(context: Context): String {
        val file = File(context.cacheDir, VIDEO_DOWNLOAD_FOLDER)
        if (!file.exists()) {
            file.mkdirs()
        }
        return file.absolutePath
    }

    fun moveFileToDirectory(
        filePrefix: String,
        path: String,
        onSuccess: () -> Unit = {},
        fileExtension: String,
        outputDir: File
    ) {
        val sourceFile = File(path)

        val timeStamp = System.currentTimeMillis()
        val destinationFile = File(outputDir, "${filePrefix}_$timeStamp$fileExtension")

        try {
            outputDir.mkdirs()
            sourceFile.inputStream().use { destinationFile.copyFrom(it) }
        } catch (e: IOException) {
            e.printStackTrace()
            return
        }

        sourceFile.delete()
        onSuccess()
    }
}