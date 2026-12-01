package app.sada.shell

import java.io.File
import java.security.MessageDigest
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class ServerAssetTest {
    @Test
    fun bundledServerIsTheVerifiedRelease() {
        val bytes = File("src/main/assets/scrcpy-server").readBytes()
        val sha256 = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(Locale.ROOT, it) }

        assertEquals("764eb6f79811d5211fe9df341120882ba9994c7a61b897d7bf3fb662e53bc536", sha256)
    }

    @Test
    fun commandTargetsTheBundledServerVersion() {
        assertEquals("5.0.1", ServerCommands.SERVER_VERSION)
    }
}
