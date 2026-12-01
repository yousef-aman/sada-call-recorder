package app.sada.shell

object CallStateDump {
    private val CALL_STATE = Regex("""(?m)^\s*mCallState=(\d+)""")

    fun anyCallActive(dump: String): Boolean? {
        val states = CALL_STATE.findAll(dump).map { it.groupValues[1] }.toList()
        if (states.isEmpty()) return null
        return states.any { it.toIntOrNull() != 0 }
    }
}
