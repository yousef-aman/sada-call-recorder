package app.sada.data

import android.provider.CallLog
import kotlin.math.abs

object CallLogMatcher {
    const val BEFORE_MS = 120_000L
    const val AFTER_MS = 10_000L

    fun match(startedAt: Long, entries: List<CallLogEntry>): CallLogEntry? =
        entries.filter { it.dateMs in (startedAt - BEFORE_MS)..(startedAt + AFTER_MS) }
            .minByOrNull { abs(it.dateMs - startedAt) }

    fun direction(type: Int): Direction = when (type) {
        CallLog.Calls.INCOMING_TYPE -> Direction.INCOMING
        CallLog.Calls.OUTGOING_TYPE -> Direction.OUTGOING
        else -> Direction.UNKNOWN
    }
}

fun Recording.enrichedWith(entry: CallLogEntry?, fallbackNumber: String?, lookedUpName: String?): Recording = copy(
    number = entry?.number.nonBlank() ?: fallbackNumber.nonBlank(),
    contactName = entry?.cachedName.nonBlank() ?: lookedUpName.nonBlank(),
    direction = entry?.let { CallLogMatcher.direction(it.type) } ?: Direction.UNKNOWN,
)

private fun String?.nonBlank(): String? = this?.takeIf { it.isNotBlank() }
