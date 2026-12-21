package com.example.llmstock.util

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

object LocaleHelper {

    fun localeForLanguageCode(languageCode: String): Locale {
        return if (languageCode.startsWith("pt")) {
            Locale.forLanguageTag("pt-PT")
        } else {
            Locale.ENGLISH
        }
    }

    fun createLocalizedContext(baseContext: Context, languageCode: String): Context {
        val locale = localeForLanguageCode(languageCode)
        Locale.setDefault(locale)
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return baseContext.createConfigurationContext(config)
    }
}
