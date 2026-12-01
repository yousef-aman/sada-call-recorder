package app.sada.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShellOutputTest {

    private fun collect(vararg chunks: String, cap: Int = ShellOutput.OUTPUT_CAP): ShellResult {
        val output = ShellOutput(cap)
        chunks.forEach { output.append(it.toByteArray()) }
        return output.result()
    }

    @Test
    fun `wrap appends the exit code marker on its own line`() {
        assertEquals("id\nprintf '\\nrc=%d\\n' \"\$?\"", ShellOutput.wrap("id"))
    }

    @Test
    fun `wrap keeps a backgrounded command valid`() {
        assertTrue(ShellOutput.wrap("nohup app_process / x &").startsWith("nohup app_process / x &\n"))
    }

    @Test
    fun `output and exit code are split`() {
        val result = collect("uid=2000(shell) gid=2000(shell)\n", "\nrc=0\n")

        assertEquals(0, result.exitCode)
        assertEquals("uid=2000(shell) gid=2000(shell)\n", result.output)
        assertFalse(result.truncated)
    }

    @Test
    fun `output without a trailing newline keeps its last line`() {
        val result = collect("abc\nrc=1\n")

        assertEquals(1, result.exitCode)
        assertEquals("abc", result.output)
    }

    @Test
    fun `empty output`() {
        val result = collect("\nrc=0\n")

        assertEquals(0, result.exitCode)
        assertEquals("", result.output)
    }

    @Test
    fun `non-zero exit code`() {
        assertEquals(127, collect("sh: nope: not found\n\nrc=127\n").exitCode)
    }

    @Test
    fun `marker split across chunks`() {
        val result = collect("ok\n\nr", "c=", "42", "\n")

        assertEquals(42, result.exitCode)
        assertEquals("ok\n", result.output)
    }

    @Test
    fun `missing marker leaves the exit code unknown`() {
        val result = collect("partial")

        assertNull(result.exitCode)
        assertEquals("partial", result.output)
    }

    @Test
    fun `earlier rc lines in the output are not the marker`() {
        val result = collect("rc=5\nmore\n", "\nrc=0\n")

        assertEquals(0, result.exitCode)
        assertEquals("rc=5\nmore\n", result.output)
    }

    @Test
    fun `output is capped to its last bytes`() {
        val result = collect("0123456789abcdef", "\nrc=3\n", cap = 8)

        assertEquals(3, result.exitCode)
        assertEquals("89abcdef", result.output)
        assertTrue(result.truncated)
    }

    @Test
    fun `many small chunks are capped too`() {
        val chunks = Array(1000) { (it % 10).toString() } + "\nrc=0\n"
        val result = collect(*chunks, cap = 16)

        assertEquals(0, result.exitCode)
        assertEquals("4567890123456789", result.output)
        assertTrue(result.truncated)
    }

    @Test
    fun `64 KiB cap keeps the exit code`() {
        val result = collect("a".repeat(100 * 1024), "\nrc=0\n")

        assertEquals(0, result.exitCode)
        assertEquals(64 * 1024, result.output.length)
        assertTrue(result.truncated)
    }
}
