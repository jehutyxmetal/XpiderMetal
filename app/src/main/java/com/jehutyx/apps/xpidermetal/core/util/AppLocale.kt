package com.jehutyx.apps.xpidermetal.core.util

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import java.util.Locale
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Language chosen in Settings. It is copied out of DataStore into SharedPreferences because an
 * activity needs it synchronously, before its resources are created.
 */
object AppLocale {
    private const val PREFS = "app_locale"
    private const val KEY_TAG = "tag"

    /** Null means "follow the system". */
    fun tag(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TAG, null)

    fun setTag(context: Context, tag: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { putString(KEY_TAG, tag) }
    }

    /** Only carries the locale, so everything else keeps following the system. */
    fun overrideConfiguration(context: Context): Configuration? = tag(context)?.let { tag ->
        Configuration().apply {
            fontScale = 0f // "not set"
            // With the region of the phone: it decides how numbers are written
            val region = Resources.getSystem().configuration.locales[0].country
            setLocales(LocaleList(Locale.Builder().setLanguageTag(tag).setRegion(region).build()))
        }
    }

    fun localized(context: Context): Context =
        overrideConfiguration(context)?.let(context::createConfigurationContext) ?: context
}

/** String resources in the chosen language, for code without an activity. */
@Singleton
class AppStrings @Inject constructor(@ApplicationContext private val context: Context) {
    fun get(@StringRes id: Int, vararg args: Any): String =
        AppLocale.localized(context).resources.run { if (args.isEmpty()) getString(id) else getString(id, *args) }

    fun plural(@PluralsRes id: Int, count: Int): String =
        AppLocale.localized(context).resources.getQuantityString(id, count, count)
}
