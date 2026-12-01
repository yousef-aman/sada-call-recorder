package app.sada.shell

class Watchdog(private val idleReadsToStop: Int = 2) {
    private var idleReads = 0

    init {
        require(idleReadsToStop > 0) { "idleReadsToStop must be positive: $idleReadsToStop" }
    }

    fun onRead(anyCallActive: Boolean?): Boolean {
        if (anyCallActive == false) idleReads++ else idleReads = 0
        return idleReads >= idleReadsToStop
    }
}
