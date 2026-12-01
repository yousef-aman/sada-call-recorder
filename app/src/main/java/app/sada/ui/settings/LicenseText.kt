package app.sada.ui.settings

object LicenseText {
    private val commentMarks = Regex("""^\s*(/\*+|\*+/|\*)?\s?""")
    private val rule = Regex("""^[=\-]+$""")

    // The texts are hard-wrapped at 80 columns and some sit inside C comments, so each paragraph is joined to wrap at screen width
    fun reflow(text: String): String {
        val lines = text.replace("\r\n", "\n").lines().map { line ->
            line.replace(commentMarks, "").removeSuffix("*/").trim()
        }.filterNot { rule.matches(it) }
        val paragraphs = mutableListOf<String>()
        val current = mutableListOf<String>()
        for (line in lines + "") {
            if (line.isEmpty()) {
                if (current.isNotEmpty()) paragraphs += current.joinToString(" ")
                current.clear()
            } else {
                current += line
            }
        }
        return paragraphs.joinToString("\n\n")
    }
}
