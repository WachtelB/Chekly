package com.nordix.chekly.data

import java.util.Locale

internal val russianLocale: Locale = Locale.forLanguageTag("ru-RU")

internal fun String.normalizeForSearch(): String =
    trim().lowercase(russianLocale).replace('ё', 'е')
