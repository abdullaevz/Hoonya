package app.honya.browser.data

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList

enum class ThemeChoice { System, Light, Dark }

/** The languages of the app's own menus. They have nothing to do with the languages it translates. */
enum class AppLanguage(val tag: String, val label: String) {
    Azerbaijani("az", "Azərbaycanca"),
    Turkish("tr", "Türkçe"),
    English("en", "English"),
}

/**
 * Switches the menus to another language without restarting the activity, which would lose the open page.
 * Nothing is stored until the reader picks one, so until then the phone's language decides.
 */
object AppLocale {
    fun choose(activity: Activity, language: AppLanguage) {
        if (Build.VERSION.SDK_INT >= 33) {
            // Android stores it, and shows the same choice in its own settings.
            activity.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language.tag)
        } else {
            saved(activity).edit().putString(KEY, language.tag).apply()
            restore(activity)
        }
    }

    /** Before Android 13 the choice has to be put back after every change of the configuration. */
    @Suppress("DEPRECATION")
    fun restore(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 33) return
        val locales = LocaleList.forLanguageTags(saved(activity).getString(KEY, null) ?: return)
        LocaleList.setDefault(locales)
        val configuration = Configuration(activity.resources.configuration).apply { setLocales(locales) }
        activity.resources.updateConfiguration(configuration, activity.resources.displayMetrics)
        activity.window.decorView.dispatchConfigurationChanged(configuration)
    }

    private fun saved(context: Context) = context.getSharedPreferences("app_language", Context.MODE_PRIVATE)
    private const val KEY = "tag"
}
