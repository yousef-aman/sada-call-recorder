package app.sada.shell

object Teardown {
    fun run(pump: Thread?, joinMs: Long, closeInput: () -> Unit, finish: () -> Boolean, release: () -> Unit): Boolean {
        closeInput()
        try {
            pump?.join(joinMs)
        } catch (e: InterruptedException) {
            // An interrupt must not cancel closing the file, so continue and keep its flag for the caller
            Thread.currentThread().interrupt()
        }
        return try {
            finish()
        } catch (e: Exception) {
            false
        } finally {
            release()
        }
    }
}
