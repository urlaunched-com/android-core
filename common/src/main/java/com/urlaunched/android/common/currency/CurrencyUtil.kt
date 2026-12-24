package com.urlaunched.android.common.currency

import kotlinx.serialization.json.Json

object CurrencyUtil {
    private val currencyMap by lazy {
        val json = Json {
            ignoreUnknownKeys = true
        }

        json.decodeFromString<Map<String, CurrencyDomainModel>>(currencyJson)
    }

    fun getSymbolForIsoCode(isoCode: String): String = currencyMap[isoCode]?.symbol ?: isoCode
}