package com.urlaunched.android.common.serializer

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class DataStoreSerializerTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val serializer = createDataStoreSerializer(Settings(name = "default"))

    @Test
    fun `written value is read back`() = runTest {
        val output = ByteArrayOutputStream()
        serializer.writeTo(Settings(name = "saved"), output)

        assertEquals(Settings(name = "saved"), read(output.toByteArray().decodeToString()))
    }

    @Test
    fun `field that the model no longer has does not reset the data`() = runTest {
        assertEquals(Settings(name = "saved"), read("""{"name":"saved","removed":true}"""))
    }

    @Test
    fun `corrupted data is an error without the data`() {
        listOf("""{"name":"saved","broken""", "", """{"name":"forbidden"}""").forEach { json ->
            val exception = assertThrows(CorruptionException::class.java) { runBlocking { read(json) } }

            assertFalse(exception.stackTraceToString().contains("name"))
        }
    }

    @Test
    fun `data store with a handler replaces a corrupted file`() = runBlocking {
        val file = folder.newFile("settings.json").apply { writeText("broken") }
        val dataStore = DataStoreFactory.create(
            serializer = serializer,
            corruptionHandler = ReplaceFileCorruptionHandler { Settings(name = "replaced") },
            produceFile = { file }
        )

        assertEquals(Settings(name = "replaced"), dataStore.data.first())
    }

    @Test
    fun `data store without a handler throws the error to the reader`() {
        val file = folder.newFile("settings.json").apply { writeText("broken") }
        val dataStore = DataStoreFactory.create(serializer = serializer, produceFile = { file })

        assertThrows(CorruptionException::class.java) { runBlocking { dataStore.data.first() } }
    }

    @Test
    fun `new data store has the default value`() = runBlocking {
        val file = File(folder.root, "new.json")
        val dataStore = DataStoreFactory.create(serializer = serializer, produceFile = { file })

        assertEquals(Settings(name = "default"), dataStore.data.first())
    }

    private suspend fun read(json: String) = serializer.readFrom(json.byteInputStream())

    @Serializable
    private data class Settings(val name: String) {
        init {
            require(name != "forbidden")
        }
    }
}