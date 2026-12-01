package app.sada.shell

import android.net.LocalSocket
import android.net.LocalSocketAddress
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import java.io.IOException
import kotlin.random.Random

object StartCodes {
    const val OK = 0
    const val ALREADY_RECORDING = 1
    const val SERVER_FAILED = 2
    const val NO_AUDIO = 3
}

class RecordingSession(
    private val apkPath: String,
    private val output: ParcelFileDescriptor,
    private val audioSource: String,
    private val bitRate: Int,
) {
    private var started = false
    @Volatile private var stopped = false
    private var durationMs = 0L
    private var process: Process? = null
    private var socket: LocalSocket? = null
    private var sink: Mp4Sink? = null
    private var encoder: AacEncoder? = null
    @Volatile private var pumpThread: Thread? = null
    @Volatile private var result: PumpResult? = null

    val isActive: Boolean
        get() = !stopped && pumpThread?.isAlive == true

    @Synchronized
    fun start(): Int {
        check(!started && !stopped) { "Session already used" }
        started = true
        val code = try {
            open(SystemClock.elapsedRealtime() + START_TIMEOUT_MS)
        } catch (e: Exception) {
            Log.e(TAG, "Engine start failed", e)
            StartCodes.SERVER_FAILED
        }
        if (code != StartCodes.OK) teardown()
        return code
    }

    @Synchronized
    fun stop(): Long {
        if (stopped) return durationMs
        val written = teardown()
        durationMs = if (written) (result?.durationUs ?: 0L) / 1000 else 0L
        return durationMs
    }

    private fun open(deadline: Long): Int {
        val jar = ServerLauncher.ensureServerJar(apkPath)
        val sink = Mp4Sink(output.fileDescriptor)
        this.sink = sink
        val encoder = AacEncoder(sink, bitRate)
        this.encoder = encoder
        val command = ServerCommands.build(jar.path, Random.nextInt(Int.MAX_VALUE) + 1, audioSource)
        val process = ServerLauncher.launch(command)
        this.process = process
        val socket = connect(command.socketName, process, deadline) ?: return StartCodes.SERVER_FAILED
        this.socket = socket
        socket.soTimeout = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1).toInt()
        val header = ScrcpyStream.readHeader(socket.inputStream)
        if (header != ScrcpyStream.Header.Raw) {
            Log.w(TAG, "No audio stream: $header")
            return StartCodes.NO_AUDIO
        }
        socket.soTimeout = 0
        pumpThread = Thread({
            result = try {
                PcmPump.pump(socket.inputStream, ChannelLeveler(), encoder)
            } catch (e: Exception) {
                Log.e(TAG, "Pump failed", e)
                null
            }
        }, "SadaPump").apply { start() }
        return StartCodes.OK
    }

    private fun connect(name: String, process: Process, deadline: Long): LocalSocket? {
        while (true) {
            val socket = LocalSocket()
            try {
                socket.connect(LocalSocketAddress(name))
                return socket
            } catch (e: IOException) {
                socket.close()
            }
            if (!process.isAlive || SystemClock.elapsedRealtime() + CONNECT_RETRY_MS > deadline) return null
            try {
                Thread.sleep(CONNECT_RETRY_MS)
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                return null
            }
        }
    }

    private fun teardown(): Boolean {
        stopped = true
        return Teardown.run(
            pump = pumpThread,
            joinMs = PUMP_JOIN_MS,
            closeInput = {
                socket?.let {
                    // Closing alone doesn't wake a read blocked in another thread, but shutdown does
                    runCatching { it.shutdownInput() }
                    runCatching { it.close() }
                }
            },
            finish = {
                val encoded = runCatching { encoder?.finish() ?: false }.getOrDefault(false)
                val muxed = runCatching { sink?.finish() ?: false }.getOrDefault(false)
                encoded && muxed
            },
            release = {
                runCatching { output.close() }
                process?.destroy()
            },
        )
    }

    private companion object {
        const val TAG = "SadaEngine"
        const val START_TIMEOUT_MS = 5000L
        const val CONNECT_RETRY_MS = 100L
        const val PUMP_JOIN_MS = 3000L
    }
}
