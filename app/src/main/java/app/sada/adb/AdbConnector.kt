package app.sada.adb

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.net.SocketTimeoutException

class AdbConnector(context: Context) {
    private val context = context.applicationContext
    private val preferences = this.context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val keyStore = PreferenceAdbKeyStore(preferences)
    private val strikes = AuthStrikeCounter(object : StrikeStore {
        override fun read(): Int = preferences.getInt(KEY_AUTH_STRIKES, 0)

        override fun write(strikes: Int, durable: Boolean) = preferences.edit(commit = durable) { putInt(KEY_AUTH_STRIKES, strikes) }
    })
    private var cachedKey: AdbKey? = null

    val isPaired: Boolean
        get() = preferences.getBoolean(KEY_PAIRED, false)

    fun unpair() {
        preferences.edit { putBoolean(KEY_PAIRED, false) }
    }

    suspend fun findPairingPort(timeoutMs: Long = 60_000): Int? = findPort(AdbMdns.TLS_PAIRING, timeoutMs)

    suspend fun findConnectPort(timeoutMs: Long = 15_000): Int? = findPort(AdbMdns.TLS_CONNECT, timeoutMs)

    suspend fun pair(port: Int, code: String): Boolean {
        val digits = PairingCode.normalize(code) ?: run {
            Log.w(TAG, "Pair rejected: the code is not ${PairingCode.LENGTH} digits")
            return false
        }
        val paired = try {
            val key = withContext(Dispatchers.IO) {
                if (!nativeReady) throw AdbException("libadb or the hidden API exemption failed to load")
                pairingKey()
            }
            val client = AdbPairingClient(HOST, port, digits, key)
            withTimeoutOrNull(PAIR_DEADLINE_MS) {
                blockingIo(abort = client::abort) { client.use { it.start() } }
            } ?: throw SocketTimeoutException("Pairing took longer than $PAIR_DEADLINE_MS ms")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.w(TAG, "Pair failed", e)
            false
        }
        if (paired) {
            preferences.edit(commit = true) { putBoolean(KEY_PAIRED, true) }
            strikes.onPaired()
        }
        return paired
    }

    // Two consecutive rejections from adbd, or a corrupt key, drop the pairing; a single rejection, network errors and timeouts don't
    suspend fun shell(port: Int, command: String): ShellResult {
        try {
            val key = withContext(Dispatchers.IO) { key() }
            val client = AdbClient(HOST, port, key)
            return withTimeoutOrNull(SHELL_DEADLINE_MS) {
                blockingIo(abort = client::close) {
                    client.use {
                        it.connect()
                        strikes.onConnected()
                        val output = ShellOutput()
                        it.shellCommand(ShellOutput.wrap(command)) { bytes -> output.append(bytes) }
                        output.result()
                    }
                }
            } ?: throw SocketTimeoutException("adb shell took longer than $SHELL_DEADLINE_MS ms")
        } catch (e: AdbException) {
            if (strikes.onFailure(e)) unpair()
            throw e
        }
    }

    @Synchronized
    private fun key(): AdbKey = cachedKey ?: AdbKey(keyStore, KEY_NAME).also { cachedKey = it }

    // Pairing builds trust anew, so a corrupt saved key is replaced here and only here
    @Synchronized
    private fun pairingKey(): AdbKey = try {
        key()
    } catch (e: AdbKeyException) {
        Log.w(TAG, "Stored adb key is unreadable; pairing with a new key", e)
        keyStore.clear()
        key()
    }

    private suspend fun findPort(serviceType: String, timeoutMs: Long): Int? {
        val found = CompletableDeferred<Int>()
        val mdns = AdbMdns(context, serviceType) { port -> if (port > 0) found.complete(port) }
        mdns.start()
        return try {
            withTimeoutOrNull(timeoutMs) { found.await() }
        } finally {
            mdns.stop()
        }
    }

    // A socket read doesn't respond to cancellation, so cancelling closes the socket to unblock it instead of waiting for the worker thread
    private suspend fun <T : Any> blockingIo(abort: () -> Unit, block: () -> T): T =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { abort() }
            Dispatchers.IO.asExecutor().execute { continuation.resumeWith(runCatching(block)) }
        }

    companion object {
        private const val TAG = "AdbConnector"
        private const val HOST = "127.0.0.1"
        private const val PREFERENCES = "adb_key"
        private const val KEY_PAIRED = "paired"
        private const val KEY_AUTH_STRIKES = "auth_strikes"
        private const val KEY_NAME = "sada"
        private const val PAIR_DEADLINE_MS = 60_000L
        private const val SHELL_DEADLINE_MS = 30_000L

        // Loaded on first pairing, not at every boot, so the PHONE_STATE path doesn't pay for it
        private val nativeReady: Boolean by lazy {
            try {
                val exempted = HiddenApiBypass.setHiddenApiExemptions("")
                System.loadLibrary("adb")
                if (!exempted) Log.e(TAG, "Hidden API exemption failed")
                exempted
            } catch (e: Throwable) {
                Log.e(TAG, "libadb failed to load", e)
                false
            }
        }
    }
}
