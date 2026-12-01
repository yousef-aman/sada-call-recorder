package app.sada.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DaemonProtocolTest {
    @Test
    fun startCommandKillsTheOldDaemonThenLaunchesDetachedAndWaitsForIt() {
        assertEquals(
            "pkill -f '^app_process / app.sada.shell.Daemon'; " +
                "i=0; while pgrep -f '^app_process / app.sada.shell.Daemon' >/dev/null && [ \$i -lt 20 ]; " +
                "do sleep 0.1; i=\$((i+1)); done; " +
                "CLASSPATH=/data/app/x/base.apk setsid nohup app_process / app.sada.shell.Daemon 10490 " +
                ">/dev/null 2>&1 </dev/null & " +
                "i=0; until pgrep -f '^app_process / app.sada.shell.Daemon' >/dev/null || [ \$i -ge 30 ]; " +
                "do sleep 0.1; i=\$((i+1)); done",
            DaemonProtocol.startCommand("/data/app/x/base.apk", 10490),
        )
    }

    @Test
    fun startCommandStaysSilentForLessThanTheAdbReadTimeout() {
        // The old wait is 20x0.1 s and the new one 30x0.1 s, with a 15 s read timeout in AdbClient
        val command = DaemonProtocol.startCommand("/data/app/x/base.apk", 10490)
        val waits = Regex("""-(?:lt|ge) (\d+)""").findAll(command).sumOf { it.groupValues[1].toInt() }
        assertTrue("the command may stay silent ${waits * 0.1} s", waits * 0.1 < 15)
    }

    @Test
    fun userIdComesFromTheUidRange() {
        assertEquals(0, DaemonProtocol.userIdOf(10490))
        assertEquals(10, DaemonProtocol.userIdOf(1010490))
    }
}
