package app.sada.shell

import android.os.IBinder
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecorderGateTest {
    private val appUid = 10490
    private val recorderCodes = (1..5) + IBinder.DUMP_TRANSACTION

    @Test
    fun interfaceQueryIsOpenToAnyone() {
        for (uid in listOf(appUid, 10123, 2000, 0)) {
            assertTrue("$uid", RecorderGate.allows(IBinder.INTERFACE_TRANSACTION, uid, appUid))
        }
    }

    @Test
    fun theAppMayCallEveryCode() {
        for (code in recorderCodes) assertTrue("$code", RecorderGate.allows(code, appUid, appUid))
    }

    @Test
    fun otherAppsRootAndShellAreRejected() {
        for (uid in listOf(10123, 0, 2000)) for (code in recorderCodes) {
            assertFalse("$uid/$code", RecorderGate.allows(code, uid, appUid))
        }
    }
}
