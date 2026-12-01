package app.sada.shell

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallStateDumpTest {
    private fun dump(
        phone0CallState: Int = 0,
        phone0RingingCallState: Int = 0,
        phone1CallState: Int = 0,
    ) = listOf(
        "  Phone Id=0",
        "    mCallState=$phone0CallState",
        "    mRingingCallState=$phone0RingingCallState",
        "    mForegroundCallState=0",
        "    mPreciseCallState=Ringing call state: 0, Foreground call state: 0, Background call state: 0",
        "  Phone Id=1",
        "    mCallState=$phone1CallState",
    ).joinToString("\n")

    @Test
    fun allSlotsIdleIsNotActive() {
        assertEquals(false, CallStateDump.anyCallActive(dump()))
    }

    @Test
    fun offhookOnSecondSlotIsActive() {
        assertEquals(true, CallStateDump.anyCallActive(dump(phone1CallState = 2)))
    }

    @Test
    fun ringingIsActive() {
        assertEquals(true, CallStateDump.anyCallActive(dump(phone0CallState = 1)))
    }

    @Test
    fun ringingCallStateAloneIsNotActive() {
        assertEquals(false, CallStateDump.anyCallActive(dump(phone0RingingCallState = 1)))
    }

    @Test
    fun emptyDumpIsUnknown() {
        assertNull(CallStateDump.anyCallActive(""))
    }
}
