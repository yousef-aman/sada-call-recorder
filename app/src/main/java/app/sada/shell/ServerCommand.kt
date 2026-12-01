package app.sada.shell

data class ServerCommand(val env: Map<String, String>, val argv: List<String>, val socketName: String)

object ServerCommands {
    const val SERVER_VERSION = "5.0.1"
    val AUDIO_SOURCES = setOf("voice-call", "voice-call-uplink", "voice-call-downlink", "mic")

    fun build(jarPath: String, scid: Int, audioSource: String): ServerCommand {
        require(scid > 0) { "scid must be positive: $scid" }
        require(audioSource in AUDIO_SOURCES) { "Unsupported audio source: $audioSource" }
        // The server reads scid as hex and names the socket scrcpy_%08x
        val scidHex = scid.toString(16).padStart(8, '0')
        return ServerCommand(
            env = mapOf("CLASSPATH" to jarPath),
            argv = listOf(
                "app_process",
                "/",
                "com.genymobile.scrcpy.Server",
                SERVER_VERSION,
                "scid=$scidHex",
                "log_level=info",
                "tunnel_forward=true",
                "audio=true",
                "video=false",
                "control=false",
                "audio_source=$audioSource",
                "audio_codec=raw",
                "send_device_meta=false",
                "send_dummy_byte=false",
                "cleanup=false",
            ),
            socketName = "scrcpy_$scidHex",
        )
    }
}
