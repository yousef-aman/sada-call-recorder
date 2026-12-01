package app.sada.ui.list

import app.sada.data.Recording
import java.util.Locale

object SearchNormalizer {
    // Tatweel and dagger alef don't change the word
    private val dropped = setOf('-', '(', ')', '+', '\u0640', '\u0670')
    private val tashkeel = '\u064B'..'\u0652'
    private val alefForms = setOf('أ', 'إ', 'آ', 'ٱ')

    fun normalize(text: String): String = buildString(text.length) {
        for (char in text) {
            when {
                char in '٠'..'٩' -> append('0' + (char - '٠'))
                char in '۰'..'۹' -> append('0' + (char - '۰'))
                char.isWhitespace() || char in dropped || char in tashkeel -> Unit
                char in alefForms -> append('ا')
                char == 'ة' -> append('ه')
                char == 'ى' -> append('ي')
                else -> append(char)
            }
        }
    }.lowercase(Locale.ROOT)

    fun matches(recording: Recording, query: String): Boolean {
        val normalized = normalize(query)
        if (normalized.isEmpty()) return true
        val needles = buildList {
            add(normalized)
            // Stored numbers are usually international, so "055" matches "96655"
            if (normalized.startsWith('0') && normalized.all { it in '0'..'9' }) {
                normalized.drop(1).takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
        return listOfNotNull(recording.contactName, recording.number)
            .map(::normalize)
            .any { field -> needles.any(field::contains) }
    }
}
