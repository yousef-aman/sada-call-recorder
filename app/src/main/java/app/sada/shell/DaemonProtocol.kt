package app.sada.shell

import android.os.IBinder
import app.sada.BuildConfig
import java.net.InetAddress

object DaemonProtocol {
    const val AUTHORITY = BuildConfig.APPLICATION_ID + ".engine"
    const val METHOD_SEND_BINDER = "sendBinder"
    const val EXTRA_BINDER = "binder"
    const val EXTRA_PORT = "port"
    private const val PER_USER_RANGE = 100000

    // The pattern is anchored at line start so it doesn't match the sh -c that carries the whole command and kill itself
    fun startCommand(apkPath: String, appUid: Int): String {
        val daemon = Daemon::class.java.name
        val running = "pgrep -f '^app_process / $daemon' >/dev/null"
        return "pkill -f '^app_process / $daemon'; " +
            "i=0; while $running && [ \$i -lt 20 ]; do sleep 0.1; i=\$((i+1)); done; " +
            "CLASSPATH=$apkPath setsid nohup app_process / $daemon $appUid >/dev/null 2>&1 </dev/null & " +
            // Closing the adb connection as soon as sh exits can kill the child before setsid, so sh waits until it becomes app_process
            "i=0; until $running || [ \$i -ge 30 ]; do sleep 0.1; i=\$((i+1)); done"
    }

    fun userIdOf(uid: Int): Int = uid / PER_USER_RANGE

    // getLoopbackAddress may return ::1 on Android, and both ends must agree on the address
    fun knockAddress(): InetAddress = InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1))
}

object RecorderGate {
    fun allows(code: Int, callingUid: Int, appUid: Int): Boolean =
        code == IBinder.INTERFACE_TRANSACTION || callingUid == appUid
}
