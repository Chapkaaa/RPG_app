package app.liferpg.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** UI languages. Ukrainian is the default; stored by the per-app locales API, not by us. */
enum class AppLanguage(val tag: String) {
    UK("uk"), EN("en");

    companion object {
        val DEFAULT = UK

        fun current(): AppLanguage {
            val tag = AppCompatDelegate.getApplicationLocales()[0]?.language
            return entries.firstOrNull { it.tag == tag } ?: DEFAULT
        }

        fun apply(language: AppLanguage) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
        }

        /** First launch: no per-app locale stored yet → switch to Ukrainian. */
        fun ensureDefault() {
            if (AppCompatDelegate.getApplicationLocales().isEmpty) apply(DEFAULT)
        }
    }
}
