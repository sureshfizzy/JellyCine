package com.jellycine.locale

import android.content.*
import android.content.res.*
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.core.app.LocaleManagerCompat
import java.util.Locale

object AppLanguageManager {
    fun applySavedLanguage(context: Context) {
        syncDefaultLocale(getCurrentLanguageTag(context))
    }

    fun getCurrentLanguageTag(context: Context): String {
        return formatLanguageTag(LocaleManagerCompat.getApplicationLocales(context).toLanguageTags())
    }

    fun wrapContext(base: Context): Context {
        val languageTag = getCurrentLanguageTag(base)
        if (languageTag.isBlank()) {
            return base
        }

        val locale = Locale.forLanguageTag(languageTag)
        Locale.setDefault(locale)
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)
        return base.createConfigurationContext(configuration)
    }

    private fun formatLanguageTag(languageTag: String?): String {
        return languageTag?.trim().orEmpty()
    }

    private fun syncDefaultLocale(languageTag: String) {
        val locale = if (languageTag.isBlank()) {
            Resources.getSystem().configuration.locales.get(0)
        } else {
            Locale.forLanguageTag(languageTag)
        }
        Locale.setDefault(locale)
    }
}

fun openAppLanguageSettings(context: Context) {
    val appLanguageIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Intent(AndroidSettings.ACTION_APP_LOCALE_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    } else {
        Intent(AndroidSettings.ACTION_LOCALE_SETTINGS)
    }

    val fallbackIntent = Intent(AndroidSettings.ACTION_LOCALE_SETTINGS)
    val intentToLaunch = when {
        appLanguageIntent.resolveActivity(context.packageManager) != null -> appLanguageIntent
        fallbackIntent.resolveActivity(context.packageManager) != null -> fallbackIntent
        else -> return
    }

    context.startActivity(intentToLaunch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
