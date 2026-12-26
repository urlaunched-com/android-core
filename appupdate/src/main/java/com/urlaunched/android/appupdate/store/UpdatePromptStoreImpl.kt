package com.urlaunched.android.appupdate.store

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class UpdatePromptStoreImpl(private val context: Context) : UpdatePromptStore {
    private val preferences by lazy { context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE) }

    // The first access to the preferences reads a file
    override suspend fun getLastPromptTimeMillis(): Long? = withContext(Dispatchers.IO) {
        if (preferences.contains(LAST_PROMPT_TIME)) preferences.getLong(LAST_PROMPT_TIME, 0) else null
    }

    override suspend fun saveLastPromptTimeMillis(timeMillis: Long) {
        preferences.edit().putLong(LAST_PROMPT_TIME, timeMillis).apply()
    }

    private companion object {
        const val FILE_NAME = "com.urlaunched.android.appupdate"
        const val LAST_PROMPT_TIME = "last_prompt_time"
    }
}