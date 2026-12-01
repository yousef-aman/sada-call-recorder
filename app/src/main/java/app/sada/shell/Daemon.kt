package app.sada.shell

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.system.Os
import android.util.Log
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.ServerSocket
import java.nio.channels.FileLock
import kotlin.concurrent.thread
import kotlin.system.exitProcess

object Daemon {
    private const val TAG = "SadaDaemon"
    private const val LOCK_FILE = "daemon.lock"
    private const val LOCK_WAIT_MS = 2000L
    private const val LOCK_RETRY_MS = 100L
    private const val KNOCK_BACKLOG = 4
    private const val KNOCK_RETRY_MS = 1000L
    private const val PUSH_INTERVAL_MS = 1000L
    private const val EXIT_DELAY_MS = 200L
    private val PUSH_RETRY_DELAYS_MS = longArrayOf(1000, 2000, 4000)

    // Kept in a static field so the GC doesn't release the lock
    private var lock: FileLock? = null

    @JvmStatic
    fun main(args: Array<String>) {
        val appUid = args.singleOrNull()?.toIntOrNull()
        if (appUid == null) {
            System.err.println("Usage: Daemon <appUid>")
            exitProcess(2)
        }
        val acquired = try {
            acquireLock()
        } catch (e: IOException) {
            Log.e(TAG, "Lock failed", e)
            exitProcess(1)
        }
        if (acquired == null) {
            Log.i(TAG, "Another daemon holds the lock, exiting")
            exitProcess(0)
        }
        lock = acquired
        val delivery = try {
            BinderDelivery.resolve()
        } catch (e: ReflectiveOperationException) {
            Log.e(TAG, "Missing hidden API: ${e.message}")
            exitProcess(3)
        }
        // app_process has no app environment to prepare the main looper for us
        @Suppress("DEPRECATION")
        Looper.prepareMainLooper()
        val main = Handler(Looper.getMainLooper())
        // The reply to exit must reach the app before the process ends
        val binder = RecorderBinder(RecorderCore(), appUid) { main.postDelayed({ exitProcess(0) }, EXIT_DELAY_MS) }
        val knock = try {
            ServerSocket(0, KNOCK_BACKLOG, DaemonProtocol.knockAddress())
        } catch (e: IOException) {
            Log.e(TAG, "Knock listener failed", e)
            exitProcess(1)
        }
        val extras = Bundle().apply {
            putBinder(DaemonProtocol.EXTRA_BINDER, binder)
            putInt(DaemonProtocol.EXTRA_PORT, knock.localPort)
        }
        Log.i(
            TAG,
            "Running as uid ${Os.getuid()} for app uid $appUid from ${System.getenv("CLASSPATH")}, knock port ${knock.localPort}",
        )
        val requests = CoalescedSignal()
        thread(isDaemon = true, name = "SadaKnock") { acceptKnocks(knock, requests) }
        thread(isDaemon = true, name = "SadaPush") { pushLoop(delivery, extras, DaemonProtocol.userIdOf(appUid), requests) }
        Looper.loop()
    }

    private fun acquireLock(): FileLock? {
        val channel = RandomAccessFile(File(ServerLauncher.workDir(), LOCK_FILE), "rw").channel
        val deadline = SystemClock.elapsedRealtime() + LOCK_WAIT_MS
        while (true) {
            channel.tryLock()?.let { return it }
            // An old engine killed by pkill may still be exiting
            if (SystemClock.elapsedRealtime() >= deadline) {
                channel.close()
                return null
            }
            Thread.sleep(LOCK_RETRY_MS)
        }
    }

    private fun acceptKnocks(knock: ServerSocket, requests: CoalescedSignal) {
        while (true) {
            val client = try {
                knock.accept()
            } catch (e: IOException) {
                Log.w(TAG, "Knock accept failed", e)
                Thread.sleep(KNOCK_RETRY_MS)
                continue
            }
            runCatching { client.close() }
            requests.raise()
        }
    }

    private fun pushLoop(delivery: BinderDelivery, extras: Bundle, userId: Int, requests: CoalescedSignal) {
        val throttle = PushThrottle(PUSH_INTERVAL_MS)
        val push = { delivery.send(extras, userId).also { throttle.pushed(SystemClock.elapsedRealtime()) } }
        var retries = 0
        while (!push() && retries < PUSH_RETRY_DELAYS_MS.size) Thread.sleep(PUSH_RETRY_DELAYS_MS[retries++])
        while (true) {
            requests.await()
            Thread.sleep(throttle.delayBefore(SystemClock.elapsedRealtime()))
            push()
        }
    }
}
