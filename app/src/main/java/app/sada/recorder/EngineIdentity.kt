package app.sada.recorder

object EngineIdentity {
    fun matches(daemonApk: String?, appApk: String): Boolean = daemonApk == appApk
}
