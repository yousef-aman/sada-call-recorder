package app.sada.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ServerCommandTest {
    @Test
    fun buildsTheVerifiedServerCommand() {
        val command = ServerCommands.build("/data/local/tmp/sada/s.jar", 0x1a2b3c4d, "voice-call")

        assertEquals(mapOf("CLASSPATH" to "/data/local/tmp/sada/s.jar"), command.env)
        assertEquals("scrcpy_1a2b3c4d", command.socketName)
        assertEquals(
            listOf(
                "app_process",
                "/",
                "com.genymobile.scrcpy.Server",
                "5.0.1",
                "scid=1a2b3c4d",
                "log_level=info",
                "tunnel_forward=true",
                "audio=true",
                "video=false",
                "control=false",
                "audio_source=voice-call",
                "audio_codec=raw",
                "send_device_meta=false",
                "send_dummy_byte=false",
                "cleanup=false",
            ),
            command.argv,
        )
    }

    @Test
    fun smallScidIsZeroPadded() {
        val command = ServerCommands.build("/data/local/tmp/sada/s.jar", 5, "mic")

        assertEquals("scid=00000005", command.argv[4])
        assertEquals("scrcpy_00000005", command.socketName)
    }

    @Test
    fun zeroScidIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ServerCommands.build("/data/local/tmp/sada/s.jar", 0, "voice-call")
        }
    }

    @Test
    fun negativeScidIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ServerCommands.build("/data/local/tmp/sada/s.jar", -1, "voice-call")
        }
    }

    @Test
    fun unknownAudioSourceIsRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            ServerCommands.build("/data/local/tmp/sada/s.jar", 5, "playback")
        }
    }
}
