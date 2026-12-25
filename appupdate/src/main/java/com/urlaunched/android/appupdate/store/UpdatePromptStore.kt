package com.urlaunched.android.appupdate.store

internal interface UpdatePromptStore {
    suspend fun getLastPromptTimeMillis(): Long?

    suspend fun saveLastPromptTimeMillis(timeMillis: Long)
}