package app.sada.adb

object AuthStrikes {
    private const val LIMIT = 2

    fun afterRejection(strikes: Int): Int = strikes.coerceAtLeast(0) + 1

    fun afterSuccess(): Int = 0

    fun unpairs(strikes: Int): Boolean = strikes >= LIMIT
}

interface StrikeStore {
    fun read(): Int

    // durable: written to disk before returning, so a process death after the rejection doesn't lose it
    fun write(strikes: Int, durable: Boolean)
}

class AuthStrikeCounter(private val store: StrikeStore) {
    fun onConnected() {
        if (store.read() != AuthStrikes.afterSuccess()) store.write(AuthStrikes.afterSuccess(), durable = false)
    }

    fun onPaired() = store.write(AuthStrikes.afterSuccess(), durable = true)

    // true: the pairing is dropped
    fun onFailure(e: Exception): Boolean = when (e) {
        is AdbKeyException -> true
        is AdbAuthException -> {
            val strikes = AuthStrikes.afterRejection(store.read())
            store.write(strikes, durable = true)
            AuthStrikes.unpairs(strikes)
        }
        else -> false
    }
}
