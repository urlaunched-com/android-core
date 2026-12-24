package com.urlaunched.android.common.serializer

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class DataStoreSerializerTest {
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
    fun `corrupted data is read as the default value`() = runTest {
        assertEquals(Settings(name = "default"), read("""{"name":"""))
        assertEquals(Settings(name = "default"), read(""))
    }

    private suspend fun read(json: String) = serializer.readFrom(json.byteInputStream())

    @Serializable
    private data class Settings(val name: String)
}