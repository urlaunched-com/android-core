package com.urlaunched.android.appupdate.store

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class UpdatePromptStoreImplTest {
    @Test
    fun `time of the last prompt is saved`() = runBlocking {
        assertNull(createStore().getLastPromptTimeMillis())

        createStore().saveLastPromptTimeMillis(1_700_000_000_000)

        assertEquals(1_700_000_000_000, createStore().getLastPromptTimeMillis())
    }

    private fun createStore() = UpdatePromptStoreImpl(RuntimeEnvironment.getApplication())
}