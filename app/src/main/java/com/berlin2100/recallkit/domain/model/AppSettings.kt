package com.berlin2100.recallkit.domain.model

/** Languages explicitly selectable in RecallKit settings. */
enum class AppLanguage(val code: String) {
    ENGLISH("en"),
    PERSIAN("fa");

    companion object {
        fun fromCode(code: String?): AppLanguage? =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) }
    }
}

/** Theme choices persisted independently of the system setting. */
enum class AppThemeOption(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): AppThemeOption? =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) }
    }
}

/** Persisted user preferences managed by DataStore. */
data class AppSettings(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val theme: AppThemeOption = AppThemeOption.SYSTEM,
)
