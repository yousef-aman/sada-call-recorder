package app.sada.ui.settings

// An empty tag follows the phone's language
object AppLanguage {
    const val SYSTEM = ""
    val TAGS = listOf(SYSTEM, "en", "ar")

    fun selected(firstLanguage: String?): String = firstLanguage?.takeIf { it in TAGS } ?: SYSTEM

    // Each language is named in its own script so it can be found whatever the current language
    fun nativeName(tag: String): String? = when (tag) {
        "en" -> "English"
        "ar" -> "العربية"
        else -> null
    }
}
