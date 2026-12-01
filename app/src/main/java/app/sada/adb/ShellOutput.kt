package app.sada.adb

import java.io.ByteArrayOutputStream

data class ShellResult(val exitCode: Int?, val output: String, val truncated: Boolean)

class ShellOutput(private val cap: Int = OUTPUT_CAP) {
    private val limit = cap + MARKER_RESERVE
    private val buffer = ByteArrayOutputStream()
    private var dropped = false

    fun append(bytes: ByteArray) {
        buffer.write(bytes)
        if (buffer.size() > 2 * limit) keepLast(limit)
    }

    fun result(): ShellResult {
        if (buffer.size() > limit) keepLast(limit)
        var bytes = buffer.toByteArray()
        var truncated = dropped
        var exitCode: Int? = null
        val markerAt = lastIndexOf(bytes, MARKER)
        if (markerAt >= 0) {
            exitCode = bytes.copyOfRange(markerAt + MARKER.size, bytes.size).decodeToString().trimEnd('\n').toIntOrNull()
            if (exitCode != null) bytes = bytes.copyOfRange(0, markerAt)
        }
        if (bytes.size > cap) {
            bytes = bytes.copyOfRange(bytes.size - cap, bytes.size)
            truncated = true
        }
        return ShellResult(exitCode, bytes.decodeToString(), truncated)
    }

    private fun keepLast(count: Int) {
        val all = buffer.toByteArray()
        buffer.reset()
        buffer.write(all, all.size - count, count)
        dropped = true
    }

    private fun lastIndexOf(bytes: ByteArray, pattern: ByteArray): Int {
        for (start in bytes.size - pattern.size downTo 0) {
            if ((pattern.indices).all { bytes[start + it] == pattern[it] }) return start
        }
        return -1
    }

    companion object {
        const val OUTPUT_CAP = 64 * 1024
        private const val MARKER_RESERVE = 32
        private val MARKER = "\nrc=".toByteArray()

        // A newline, not ";", because the engine start command ends with & and "& ;" is a syntax error in sh
        fun wrap(command: String): String = "$command\nprintf '\\nrc=%d\\n' \"\$?\""
    }
}
