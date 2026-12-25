package com.urlaunched.android.common.serializer

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

/**
 * A file that can't be read is a [CorruptionException]. Without a `corruptionHandler` the data store throws it to
 * everybody who reads or updates the data, so pass `ReplaceFileCorruptionHandler { defaultValue }` to the data store.
 */
inline fun <reified T> createDataStoreSerializer(defaultValue: T) = object : Serializer<T> {
    // Data saved by a version whose model had more fields has to stay readable
    private val json = Json { ignoreUnknownKeys = true }

    override val defaultValue: T = defaultValue

    override suspend fun readFrom(input: InputStream): T = try {
        json.decodeFromString(input.readBytes().decodeToString())
    } catch (exception: IllegalArgumentException) {
        // The message of the exception has a part of the saved data, so it must not get into a crash report
        throw CorruptionException("Can't read the saved data: ${exception.javaClass.simpleName}")
    }

    override suspend fun writeTo(t: T, output: OutputStream) {
        if (t != null) {
            withContext(Dispatchers.IO) {
                output.write(json.encodeToString(t).encodeToByteArray())
            }
        }
    }
}