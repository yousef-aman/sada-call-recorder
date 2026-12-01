package app.sada.shell

import android.os.Binder
import android.os.Parcel
import android.os.ParcelFileDescriptor

class RecorderBinder(
    private val core: RecorderCore,
    private val appUid: Int,
    private val onExit: () -> Unit,
) : IRecorderService.Stub() {
    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        val callingUid = Binder.getCallingUid()
        if (!RecorderGate.allows(code, callingUid, appUid)) {
            throw SecurityException("uid $callingUid may not use the recorder")
        }
        return super.onTransact(code, data, reply, flags)
    }

    override fun start(output: ParcelFileDescriptor, apkPath: String, audioSource: String, bitRate: Int): Int =
        core.start(output, apkPath, audioSource, bitRate)

    override fun stop(): Long = core.stop()

    override fun isRecording(): Boolean = core.isRecording()

    override fun ping(): String? = System.getenv("CLASSPATH")

    override fun exit() {
        core.shutdown()
        onExit()
    }
}
